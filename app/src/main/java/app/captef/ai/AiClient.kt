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
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

data class Msg(val role: String, val text: String, val wavBase64: String? = null)

data class ModelInfo(val id: String, val name: String, val audio: Boolean, val promptPrice: Double)

class AiException(message: String) : Exception(message)

/** Minimal OpenRouter chat-completions client (text, JSON mode, audio input). */
class AiClient(
    private val http: OkHttpClient,
    private val key: () -> String,
    private val model: () -> String,
    private val baseUrl: String = "https://openrouter.ai/api/v1",
) {
    val configured: Boolean get() = key().isNotBlank()

    suspend fun chat(messages: List<Msg>, json: Boolean = false, maxTokens: Int = 1500, temperature: Double = 0.4): Result<String> =
        withContext(Dispatchers.IO) {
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
                val req = Request.Builder().url("$baseUrl/chat/completions")
                    .header("Authorization", "Bearer $apiKey")
                    .header("X-Title", "Cap TEF")
                    .post(body.toString().toRequestBody(JSON))
                    .build()
                http.newCall(req).execute().use { resp ->
                    val text = resp.body?.string().orEmpty()
                    if (!resp.isSuccessful) throw AiException(errorMessage(resp.code, text))
                    val root = AppJson.parseToJsonElement(text).jsonObject
                    root["error"]?.let { throw AiException(errorMessage(resp.code, text)) }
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
                throw if (e is AiException) e else AiException("اتصال به OpenRouter برقرار نشد: ${e.message ?: e.javaClass.simpleName}")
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
    suspend fun models(): Result<List<ModelInfo>> = withContext(Dispatchers.IO) {
        runCatching {
            http.newCall(Request.Builder().url("$baseUrl/models").build()).execute().use { resp ->
                if (!resp.isSuccessful) throw AiException("فهرست مدل‌ها دریافت نشد (${resp.code}).")
                val data = AppJson.parseToJsonElement(resp.body?.string().orEmpty()).jsonObject["data"]?.jsonArray ?: JsonArray(emptyList())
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
        private val JSON = "application/json; charset=utf-8".toMediaType()

        /** Models often wrap JSON in a code fence or add a sentence around it. */
        fun extractJson(raw: String): String {
            val s = raw.trim()
            val start = s.indexOf('{')
            val end = s.lastIndexOf('}')
            return if (start >= 0 && end > start) s.substring(start, end + 1) else s
        }
    }
}
