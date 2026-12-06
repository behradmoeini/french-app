package app.captef.ai

import app.captef.data.AppJson
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/** One chat turn. Role is "system", "user" or "assistant"; system turns become the request's system prompt. */
data class Msg(val role: String, val text: String)

data class ModelInfo(val id: String, val name: String, val note: String, val inPrice: Double, val outPrice: Double)

class AiException(message: String) : Exception(message)

/** How much the model thinks before answering. Low for quick replies, medium for grading. */
enum class Effort(val wire: String) { LOW("low"), MEDIUM("medium"), HIGH("high") }

/** Minimal client for the Claude Messages API (no official Kotlin Multiplatform SDK exists, so this is raw HTTP). */
class AiClient(
    private val http: HttpClient,
    private val key: () -> String,
    private val model: () -> String,
    private val baseUrl: String = "https://api.anthropic.com/v1",
) {
    val configured: Boolean get() = key().isNotBlank()

    suspend fun chat(messages: List<Msg>, maxTokens: Int = 8000, effort: Effort = Effort.LOW): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val apiKey = key().trim()
                if (apiKey.isEmpty()) throw AiException("کلید Claude در تنظیمات وارد نشده است.")
                val modelId = resolveModel(model())
                val body = requestBody(modelId, messages, maxTokens, effort).toString()
                suspend fun send(): Pair<Int, String> {
                    val resp = http.post("$baseUrl/messages") {
                        header("x-api-key", apiKey)
                        header("anthropic-version", API_VERSION)
                        if (supportsFallback(modelId)) header("anthropic-beta", FALLBACK_BETA)
                        contentType(ContentType.Application.Json)
                        setBody(body)
                    }
                    return resp.status.value to resp.bodyAsText()
                }
                var (code, text) = send()
                // Overloaded or a transient server error: one quiet retry before telling the learner.
                if (code == 529 || code == 500 || code == 503) { delay(2500); send().let { code = it.first; text = it.second } }
                parseResponse(code, text)
            }.recoverCatching { e ->
                throw if (e is AiException) e else AiException("اتصال به Claude برقرار نشد: ${e.message ?: e::class.simpleName}")
            }
        }

    companion object {
        const val API_VERSION = "2026-10-21"
        const val FALLBACK_BETA = "server-side-fallback-2026-07-01"
        const val DEFAULT_MODEL = "claude-opus-5-5"

        val MODELS = listOf(
            ModelInfo("claude-opus-5-5", "Claude Opus 5.5", "دقیق‌ترین تصحیح و ارزیابی؛ پیشنهادی", 4.0, 20.0),
            ModelInfo("claude-sonnet-5-5", "Claude Sonnet 5.5", "سریع‌تر و ارزان‌تر، کیفیت بالا", 2.0, 10.0),
            ModelInfo("claude-haiku-5-5", "Claude Haiku 5.5", "خیلی ارزان و سریع؛ برای مکالمه‌ی روزمره", 0.10, 0.50),
        )

        /** Settings from older versions may still hold a non-Claude model id. */
        fun resolveModel(stored: String): String = stored.trim().takeIf { it.startsWith("claude-") } ?: DEFAULT_MODEL

        /** Haiku 5.5 has no server-side fallback; sending the parameter there is pointless or an error. */
        fun supportsFallback(modelId: String): Boolean = !modelId.startsWith("claude-haiku")

        fun requestBody(modelId: String, messages: List<Msg>, maxTokens: Int, effort: Effort): JsonObject {
            val system = messages.filter { it.role == "system" }.joinToString("\n\n") { it.text }
            val turns = messages.filter { it.role != "system" && it.text.isNotBlank() }.toMutableList()
            // The conversation must open with the learner; role-plays open with the examiner's line.
            if (turns.firstOrNull()?.role != "user") turns.add(0, Msg("user", "(Début de la conversation.)"))
            return buildJsonObject {
                put("model", modelId)
                put("max_tokens", maxTokens)
                if (system.isNotBlank()) put("system", system)
                putJsonObject("output_config") { put("effort", effort.wire) }
                if (supportsFallback(modelId)) put("fallbacks", "default")
                put("messages", buildJsonArray {
                    for (m in turns) add(buildJsonObject {
                        put("role", if (m.role == "assistant") "assistant" else "user")
                        put("content", m.text)
                    })
                })
            }
        }

        /** Returns the answer text, or throws [AiException] with a Persian message. */
        fun parseResponse(code: Int, body: String): String {
            val root = try { AppJson.parseToJsonElement(body).jsonObject } catch (_: Exception) { null }
            if (code !in 200..299 || root == null || root["type"]?.jsonPrimitive?.content == "error") {
                throw AiException(errorMessage(code, root))
            }
            val stop = (root["stop_reason"] as? JsonPrimitive)?.content
            if (stop == "refusal") throw AiException("Claude به این درخواست پاسخ نداد. متن را کمی تغییر بده و دوباره امتحان کن.")
            // Only text blocks are the answer; thinking blocks and fallback markers are skipped.
            val text = root["content"]?.jsonArray.orEmpty().joinToString("") { el ->
                val o = el as? JsonObject
                if (o?.get("type")?.jsonPrimitive?.content == "text") o["text"]?.jsonPrimitive?.content.orEmpty() else ""
            }
            if (text.isBlank()) throw AiException(
                if (stop == "max_tokens") "پاسخ Claude نیمه‌کاره ماند. دوباره امتحان کن." else "Claude پاسخی نداد. دوباره امتحان کن."
            )
            return text
        }

        private fun errorMessage(code: Int, root: JsonObject?): String {
            val err = root?.get("error") as? JsonObject
            val type = (err?.get("type") as? JsonPrimitive)?.content
            val detail = (err?.get("message") as? JsonPrimitive)?.content
            val spendCap = (err?.get("details") as? JsonObject)?.get("error_code")?.let { (it as? JsonPrimitive)?.content } == "enforced_spend_limit_reached"
            val base = when {
                code == 401 || type == "authentication_error" -> "کلید Claude معتبر نیست. کلید را دوباره از platform.claude.com کپی کن."
                code == 402 || type == "billing_error" -> "اعتبار حساب API Claude تمام شده یا روش پرداخت ثبت نشده است (platform.claude.com ← Billing)."
                code == 403 || type == "permission_error" -> "این کلید اجازه‌ی استفاده از این مدل را ندارد."
                code == 404 || type == "not_found_error" -> "این مدل پیدا نشد؛ در تنظیمات مدل دیگری انتخاب کن."
                spendCap -> "سقف هزینه‌ی ماهانه‌ی حساب Claude پر شده است."
                code == 429 || type == "rate_limit_error" -> "تعداد درخواست‌ها زیاد است؛ کمی بعد دوباره امتحان کن."
                code == 529 || type == "overloaded_error" -> "سرور Claude الان شلوغ است؛ چند لحظه بعد دوباره امتحان کن."
                code >= 500 -> "خطای موقت سرور Claude ($code). دوباره امتحان کن."
                else -> "خطای Claude ($code)."
            }
            return if (detail.isNullOrBlank()) base else "$base\n$detail"
        }

        /** Models sometimes wrap JSON in a code fence or add a sentence around it. */
        fun extractJson(raw: String): String {
            val s = raw.trim()
            val start = s.indexOf('{')
            val end = s.lastIndexOf('}')
            return if (start >= 0 && end > start) s.substring(start, end + 1) else s
        }
    }
}
