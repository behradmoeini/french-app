package app.captef.ai

import app.captef.data.AppJson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess

data class Msg(val role: String, val text: String, val wavBase64: String? = null)

data class ModelInfo(val id: String, val name: String, val audio: Boolean, val promptPrice: Double)

class AiException(message: String) : Exception(message)

/** Minimal OpenRouter chat-completions client (text, JSON mode, audio input). */
class AiClient(
    private val http: HttpClient,
    private val key: () -> String,
    private val model: () -> String,
    private val baseUrl: String = "https://openrouter.ai/api/v1",
) {
    val configured: Boolean get() = key().isNotBlank()

    suspend fun chat(messages: List<Msg>, json: Boolean = false, maxTokens: Int = 1500, temperature: Double = 0.4): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val apiKey = key().trim()
                if (apiKey.isEmpty()) throw AiException("کلید OpenRouter در تنظیمات وارد نشده است.")
                val body = buildJsonObject {
                    put("model", model().ifBlank { DEFAULT_MODEL })
                    put("temperature", temperature)
                    put("max_tokens", maxTokens)
                    if (json) putJsonObject("response_format") { put("type", "json_object") }
                    put("messages", buildJsonArray {
                        for (m in messages) add(buildJsonObject {
                            put("role", m.role)
                            if (m.wavBase64 == null) put("content", m.text)
                            else put("content", buildJsonArray {
                                add(buildJsonObject { put("type", "text"); put("text", m.text) })
                                add(buildJsonObject {
                                    put("type", "input_audio")
                                    putJsonObject("input_audio") { put("data", m.wavBase64); put("format", "wav") }
                                })
                            })
                        })
                    })
                }
                val resp = http.post("$baseUrl/chat/completions") {
                    header("Authorization", "Bearer $apiKey")
                    header("X-Title", "Cap TEF")
                    contentType(ContentType.Application.Json)
                    setBody(body.toString())
                }
                run {
                    val code = resp.status.value
                    val text = resp.bodyAsText()
                    if (!resp.status.isSuccess()) throw AiException(errorMessage(code, text))
                    val root = AppJson.parseToJsonElement(text).jsonObject
                    root["error"]?.let { throw AiException(errorMessage(code, text)) }
                    val content = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject?.get("content")
                    val out = when (content) {
                        is JsonPrimitive -> content.content
                        is JsonArray -> content.joinToString("") { (it as? JsonObject)?.get("text")?.jsonPrimitive?.content.orEmpty() }
                        else -> ""
                    }
                    if (out.isBlank()) throw AiException("مدل پاسخی نداد. دوباره امتحان کن یا مدل دیگری انتخاب کن.")
                    out
                }
            }.recoverCatching { e ->
                throw if (e is AiException) e else AiException("اتصال به OpenRouter برقرار نشد: ${e.message ?: e::class.simpleName}")
            }
        }

    private fun errorMessage(code: Int, body: String): String {
        val detail = try {
            AppJson.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
        } catch (_: Exception) { null }
        val base = when (code) {
            401 -> "کلید OpenRouter معتبر نیست."
            402 -> "اعتبار حساب OpenRouter کافی نیست."
            404 -> "این مدل در OpenRouter پیدا نشد؛ در تنظیمات مدل دیگری انتخاب کن."
            429 -> "تعداد درخواست‌ها زیاد است؛ کمی بعد دوباره امتحان کن."
            else -> "خطای OpenRouter ($code)."
        }
        return if (detail.isNullOrBlank()) base else "$base\n$detail"
    }

    /** Public model list; no key needed. */
    suspend fun models(): Result<List<ModelInfo>> = withContext(Dispatchers.Default) {
        runCatching {
            http.get("$baseUrl/models").let { resp ->
                if (!resp.status.isSuccess()) throw AiException("فهرست مدل‌ها دریافت نشد (${resp.status.value}).")
                val data = AppJson.parseToJsonElement(resp.bodyAsText()).jsonObject["data"]?.jsonArray ?: JsonArray(emptyList())
                data.mapNotNull { el ->
                    val o = el as? JsonObject ?: return@mapNotNull null
                    val id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                    val arch = o["architecture"] as? JsonObject
                    val inputs = (arch?.get("input_modalities") as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
                    val outputs = (arch?.get("output_modalities") as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
                    if ("text" !in outputs) return@mapNotNull null
                    val price = (o["pricing"] as? JsonObject)?.get("prompt")?.jsonPrimitive?.content?.toDoubleOrNull() ?: -1.0
                    ModelInfo(id, o["name"]?.jsonPrimitive?.content ?: id, "audio" in inputs, price)
                }
            }
        }
    }

    companion object {
        const val DEFAULT_MODEL = "~google/gemini-flash-latest"

        /** Models often wrap JSON in a code fence or add a sentence around it. */
        fun extractJson(raw: String): String {
            val s = raw.trim()
            val start = s.indexOf('{')
            val end = s.lastIndexOf('}')
            return if (start >= 0 && end > start) s.substring(start, end + 1) else s
        }
    }
}
