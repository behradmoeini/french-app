package app.captef.ai

import app.captef.data.AppJson
import app.captef.secureRandomBytes
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.encodeURLParameter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import okio.ByteString.Companion.encodeUtf8
import okio.ByteString.Companion.toByteString

/**
 * One-tap OpenRouter connection (OAuth PKCE): the learner signs in on openrouter.ai, approves,
 * and OpenRouter sends a one-time code back to captef://auth/openrouter, which is exchanged for a key.
 */
class OpenRouterAuth(private val http: HttpClient) {
    private var verifier: String? = null
    private var state: String? = null

    /** True while a sign-in was started and its callback has not come back yet. */
    val pending: Boolean get() = verifier != null

    fun start(): String {
        val v = base64Url(secureRandomBytes(48))
        val st = base64Url(secureRandomBytes(12))
        verifier = v; state = st
        return authUrl(challenge(v), st, CALLBACK)
    }

    fun cancel() { verifier = null; state = null }

    /** Returns the key if [url] is our callback; failure if it is ours but unusable; null if it is not ours. */
    suspend fun complete(url: String): Result<String>? {
        if (!url.startsWith(CALLBACK)) return null
        val params = url.substringAfter('?', "").split('&').mapNotNull {
            val i = it.indexOf('='); if (i <= 0) null else it.substring(0, i) to decode(it.substring(i + 1))
        }.toMap()
        val v = verifier ?: return Result.failure(AiException("درخواست اتصال پیدا نشد؛ دوباره «اتصال» را بزن."))
        if (params["state"] != null && params["state"] != state) return Result.failure(AiException("پاسخ اتصال معتبر نبود؛ دوباره امتحان کن."))
        val code = params["code"] ?: return Result.failure(AiException("اتصال لغو شد."))
        return exchange(code, v).also { if (it.isSuccess) cancel() }
    }

    suspend fun exchange(code: String, codeVerifier: String): Result<String> = withContext(Dispatchers.Default) {
        runCatching {
            val resp = http.post("https://openrouter.ai/api/v1/auth/keys") {
                contentType(ContentType.Application.Json)
                setBody(buildJsonObject {
                    put("code", code); put("code_verifier", codeVerifier); put("code_challenge_method", "S256")
                }.toString())
            }
            val text = resp.bodyAsText()
            when (resp.status.value) {
                in 200..299 -> (AppJson.parseToJsonElement(text).jsonObject["key"] as? JsonPrimitive)?.content
                    ?.takeIf { it.isNotBlank() } ?: throw AiException("OpenRouter کلیدی برنگرداند.")
                403 -> throw AiException("کد اتصال منقضی یا نامعتبر است؛ دوباره «اتصال» را بزن.")
                else -> throw AiException("اتصال OpenRouter انجام نشد (${resp.status.value}).")
            }
        }.recoverCatching { e -> throw if (e is AiException) e else AiException("اتصال به OpenRouter برقرار نشد.") }
    }

    companion object {
        const val CALLBACK = "captef://auth/openrouter"

        fun challenge(verifier: String): String = base64Url(verifier.encodeUtf8().sha256().toByteArray())

        fun authUrl(challenge: String, state: String, callback: String): String =
            "https://openrouter.ai/auth?callback_url=${callback.encodeURLParameter()}" +
                "&code_challenge=$challenge&code_challenge_method=S256&state=$state&key_label=${"Cap TEF".encodeURLParameter()}"

        fun base64Url(bytes: ByteArray): String = bytes.toByteString().base64Url().trimEnd('=')

        private fun decode(s: String): String = try {
            io.ktor.http.Url("http://x/?q=$s").parameters["q"] ?: s
        } catch (_: Exception) { s }
    }
}
