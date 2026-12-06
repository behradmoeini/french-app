package app.captef.ai

import app.captef.data.AppJson
import io.ktor.client.HttpClient
import io.ktor.client.request.get
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import io.ktor.http.ContentType
import io.ktor.http.contentType
import io.ktor.http.isSuccess
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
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

/** One chat turn. Role is "system", "user" or "assistant". [wavBase64] attaches a recording (OpenRouter audio models only). */
data class Msg(val role: String, val text: String, val wavBase64: String? = null)

data class ModelInfo(
    val id: String,
    val name: String,
    val note: String = "",
    val inPrice: Double = -1.0,
    val outPrice: Double = -1.0,
    val audio: Boolean = false,
) {
    val free: Boolean get() = id.endsWith(":free") || (inPrice == 0.0 && outPrice == 0.0)
}

class AiException(message: String) : Exception(message)

/** How much Claude thinks before answering. Low for quick replies, medium for grading. Ignored on OpenRouter. */
enum class Effort(val wire: String) { LOW("low"), MEDIUM("medium"), HIGH("high") }


/** Model choices the client needs, read from settings on every call. */
data class AiPrefs(
    val text: ProviderId = ProviderId.OPENROUTER,
    /** null = pick automatically, free services first. */
    val listener: ProviderId? = null,
    val claudeModel: String = "",
    val openRouterModel: String = "",
    val openRouterAudioModel: String = "",
    val geminiModel: String = "",
    val openAiModel: String = "",
    val openAiAudioModel: String = "",
)

/**
 * Text AI goes to the provider chosen in settings (Gemini, OpenRouter, Claude or OpenAI).
 * A recording goes to a provider that hears audio: the chosen one, or automatically Gemini, then OpenRouter, then OpenAI.
 */
class AiClient(
    private val http: HttpClient,
    private val keys: KeyStore,
    private val prefs: () -> AiPrefs,
) {
    private fun key(p: ProviderId) = keys[p]

    val configured: Boolean get() = key(prefs().text).isNotBlank()

    /** The provider that will listen to recordings, or null when none is connected. */
    val listener: ProviderId?
        get() = prefs().listener?.takeIf { it.hearsAudio && key(it).isNotBlank() }
            ?: listOf(ProviderId.GEMINI, ProviderId.OPENROUTER, ProviderId.OPENAI).firstOrNull { key(it).isNotBlank() }

    val audioConfigured: Boolean get() = listener != null

    suspend fun chat(messages: List<Msg>, maxTokens: Int = 8000, effort: Effort = Effort.LOW): Result<String> {
        val pr = prefs()
        return when (pr.text) {
            ProviderId.CLAUDE -> claudeChat(messages, maxTokens, effort)
            ProviderId.GEMINI -> geminiWithFallback(pr.geminiModel, messages, maxTokens)
            ProviderId.OPENAI -> openAiChat(pr.openAiModel.ifBlank { OPENAI_TEXT_MODEL }, messages, maxTokens).asAiResult()
            ProviderId.OPENROUTER -> {
                val model = pr.openRouterModel.trim().ifBlank { OR_DEFAULT_MODEL }
                openRouterChat(model, messages, maxTokens).recoverCatching { e ->
                    // Free models come and go and hit rate limits; the free router picks another one.
                    if (model != OR_FREE_ROUTER && e is RetryableException) openRouterChat(OR_FREE_ROUTER, messages, maxTokens).getOrThrow()
                    else throw e
                }.asAiResult()
            }
        }
    }

    /** Callers outside this class only ever see [AiException]. */
    private fun Result<String>.asAiResult(): Result<String> =
        recoverCatching { e -> throw if (e is RetryableException) AiException(e.message ?: "خطا") else e }

    /** Sends a recording with instructions to a model that hears audio. */
    suspend fun chatAudio(messages: List<Msg>, maxTokens: Int = 6000): Result<String> {
        val pr = prefs()
        return when (listener) {
            null -> Result.failure(AiException("برای تحلیل صدا، Gemini یا OpenRouter یا OpenAI را در تنظیمات وصل کن."))
            ProviderId.GEMINI -> geminiWithFallback(pr.geminiModel, messages, maxTokens)
            ProviderId.OPENAI -> {
                val first = pr.openAiAudioModel.ifBlank { OPENAI_AUDIO_MODELS.first() }
                var r = openAiChat(first, messages, maxTokens)
                for (m in OPENAI_AUDIO_MODELS) {
                    if (r.isSuccess || r.exceptionOrNull() !is RetryableException || m == first) continue
                    r = openAiChat(m, messages, maxTokens)
                }
                r.asAiResult()
            }
            else -> {
                val chosen = pr.openRouterAudioModel.trim()
                val first = chosen.ifBlank { freeAudioModels().firstOrNull() ?: OR_AUDIO_FALLBACK }
                openRouterChat(first, messages, maxTokens).recoverCatching { e ->
                    if (e !is RetryableException) throw e
                    val other = freeAudioModels().firstOrNull { it != first } ?: throw e
                    openRouterChat(other, messages, maxTokens).getOrThrow()
                }.asAiResult()
            }
        }
    }

    private class RetryableException(message: String) : Exception(message)

    // ---------------- OpenAI ----------------

    private suspend fun openAiChat(model: String, messages: List<Msg>, maxTokens: Int): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val apiKey = key(ProviderId.OPENAI).trim()
                if (apiKey.isEmpty()) throw AiException("کلید OpenAI در تنظیمات وارد نشده است.")
                val resp = http.post("$OPENAI_BASE/chat/completions") {
                    header("Authorization", "Bearer $apiKey")
                    contentType(ContentType.Application.Json)
                    setBody(openAiBody(model, messages, maxTokens).toString())
                }
                val code = resp.status.value
                val text = resp.bodyAsText()
                // 400 too: an audio model that does not take this input; the next one may.
                if (code == 404 || code == 400 || code >= 500) throw RetryableException(openAiError(code, text))
                if (code !in 200..299) throw AiException(openAiError(code, text))
                parseOpenRouter(code, text)
            }.recoverCatching { e ->
                throw when (e) {
                    is AiException, is RetryableException -> e
                    else -> AiException("اتصال به OpenAI برقرار نشد: ${e.message ?: e::class.simpleName}")
                }
            }
        }

    // ---------------- OpenRouter ----------------

    private suspend fun openRouterChat(model: String, messages: List<Msg>, maxTokens: Int): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val apiKey = key(ProviderId.OPENROUTER).trim()
                if (apiKey.isEmpty()) throw AiException("کلید OpenRouter در تنظیمات وارد نشده است.")
                val resp = http.post("$OR_BASE/chat/completions") {
                    header("Authorization", "Bearer $apiKey")
                    header("X-Title", "Cap TEF")
                    contentType(ContentType.Application.Json)
                    setBody(openRouterBody(model, messages, maxTokens).toString())
                }
                val code = resp.status.value
                val text = resp.bodyAsText()
                if (code == 404 || code == 429 || code >= 500) throw RetryableException(openRouterError(code, text))
                parseOpenRouter(code, text)
            }.recoverCatching { e ->
                throw when (e) {
                    is AiException, is RetryableException -> e
                    else -> AiException("اتصال به OpenRouter برقرار نشد: ${e.message ?: e::class.simpleName}")
                }
            }
        }

    private var modelCache: List<ModelInfo>? = null

    /** Public model list; no key needed. */
    suspend fun models(): Result<List<ModelInfo>> = withContext(Dispatchers.Default) {
        modelCache?.let { return@withContext Result.success(it) }
        runCatching {
            val resp = http.get("$OR_BASE/models")
            if (!resp.status.isSuccess()) throw AiException("فهرست مدل‌ها دریافت نشد (${resp.status.value}).")
            parseModels(resp.bodyAsText()).also { modelCache = it }
        }.recoverCatching { e -> throw if (e is AiException) e else AiException("فهرست مدل‌ها دریافت نشد.") }
    }

    private suspend fun freeAudioModels(): List<String> =
        models().getOrNull().orEmpty().filter { it.audio && it.free && !it.id.startsWith("openrouter/") }
            .sortedByDescending { it.id in OR_AUDIO_PREFERRED }
            .map { it.id }

    // ---------------- Gemini ----------------

    /** Tries the chosen model, then other free models when it is missing, busy or out of daily quota. */
    private suspend fun geminiWithFallback(chosenModel: String, messages: List<Msg>, maxTokens: Int): Result<String> {
        val chosen = chosenModel.trim().ifBlank { GEMINI_MODELS.first() }
        var last: Result<String> = Result.failure(AiException("Gemini پاسخی نداد."))
        for (m in (listOf(chosen) + GEMINI_MODELS).distinct()) {
            last = geminiChat(m, messages, maxTokens)
            if (last.exceptionOrNull() !is RetryableException) break
        }
        return last.asAiResult()
    }

    private suspend fun geminiChat(model: String, messages: List<Msg>, maxTokens: Int): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val apiKey = key(ProviderId.GEMINI).trim()
                if (apiKey.isEmpty()) throw AiException("کلید Gemini در تنظیمات وارد نشده است.")
                val resp = http.post("$GEMINI_BASE/models/$model:generateContent") {
                    header("x-goog-api-key", apiKey)
                    contentType(ContentType.Application.Json)
                    setBody(geminiBody(messages, maxTokens).toString())
                }
                val code = resp.status.value
                val text = resp.bodyAsText()
                if (code == 404 || code == 429 || code >= 500) throw RetryableException(geminiError(code, text))
                parseGemini(code, text)
            }.recoverCatching { e ->
                throw when (e) {
                    is AiException, is RetryableException -> e
                    else -> AiException("اتصال به Gemini برقرار نشد: ${e.message ?: e::class.simpleName}")
                }
            }
        }

    // ---------------- Claude ----------------

    private suspend fun claudeChat(messages: List<Msg>, maxTokens: Int, effort: Effort): Result<String> =
        withContext(Dispatchers.Default) {
            runCatching {
                val apiKey = key(ProviderId.CLAUDE).trim()
                if (apiKey.isEmpty()) throw AiException("کلید Claude در تنظیمات وارد نشده است.")
                val modelId = resolveClaudeModel(prefs().claudeModel)
                val body = claudeBody(modelId, messages, maxTokens, effort).toString()
                suspend fun send(): Pair<Int, String> {
                    val resp = http.post("$CLAUDE_BASE/messages") {
                        header("x-api-key", apiKey)
                        header("anthropic-version", CLAUDE_API_VERSION)
                        if (claudeSupportsFallback(modelId)) header("anthropic-beta", CLAUDE_FALLBACK_BETA)
                        contentType(ContentType.Application.Json)
                        setBody(body)
                    }
                    return resp.status.value to resp.bodyAsText()
                }
                var (code, text) = send()
                // Overloaded or a transient server error: one quiet retry before telling the learner.
                if (code == 529 || code == 500 || code == 503) { delay(2500); send().let { code = it.first; text = it.second } }
                parseClaude(code, text)
            }.recoverCatching { e ->
                throw if (e is AiException) e else AiException("اتصال به Claude برقرار نشد: ${e.message ?: e::class.simpleName}")
            }
        }

    companion object {
        const val OR_BASE = "https://openrouter.ai/api/v1"
        const val OR_FREE_ROUTER = "openrouter/free"
        const val OR_DEFAULT_MODEL = "google/gemma-4-31b-it:free"
        const val OR_AUDIO_FALLBACK = "nvidia/nemotron-3-nano-omni-30b-a3b-reasoning:free"
        private val OR_AUDIO_PREFERRED = setOf(OR_AUDIO_FALLBACK)

        const val OPENAI_BASE = "https://api.openai.com/v1"
        const val OPENAI_TEXT_MODEL = "gpt-6-luna"
        /** Cheapest first. */
        val OPENAI_AUDIO_MODELS = listOf("gpt-audio-mini", "gpt-audio-1.5")

        /** OpenAI's newer models take max_completion_tokens instead of max_tokens. */
        fun openAiBody(model: String, messages: List<Msg>, maxTokens: Int): JsonObject {
            val base = openRouterBody(model, messages, maxTokens)
            return JsonObject(base.filterKeys { it != "max_tokens" } + ("max_completion_tokens" to JsonPrimitive(maxTokens)))
        }

        fun openAiError(code: Int, body: String): String {
            val detail = try {
                AppJson.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
            } catch (_: Exception) { null }
            val base = when (code) {
                401 -> "کلید OpenAI معتبر نیست."
                403 -> "این کلید OpenAI به این مدل دسترسی ندارد."
                404 -> "این مدل OpenAI پیدا نشد."
                429 -> "اعتبار یا سقف درخواست OpenAI پر شده است (platform.openai.com ← Billing)."
                else -> "خطای OpenAI ($code)."
            }
            return if (detail.isNullOrBlank()) base else "$base\n$detail"
        }

        const val GEMINI_BASE = "https://generativelanguage.googleapis.com/v1beta"
        /** Free-tier models that accept audio, best first; the first one is the default. */
        val GEMINI_MODELS = listOf("gemini-3.5-flash-lite", "gemini-3.8-flash", "gemini-3.1-flash-lite", "gemini-flash-latest")

        fun geminiBody(messages: List<Msg>, maxTokens: Int): JsonObject {
            val system = messages.filter { it.role == "system" }.joinToString("\n\n") { it.text }
            val turns = messages.filter { it.role != "system" && (it.text.isNotBlank() || it.wavBase64 != null) }.toMutableList()
            if (turns.firstOrNull()?.role != "user") turns.add(0, Msg("user", "(Début de la conversation.)"))
            return buildJsonObject {
                if (system.isNotBlank()) putJsonObject("systemInstruction") {
                    put("parts", buildJsonArray { add(buildJsonObject { put("text", system) }) })
                }
                put("contents", buildJsonArray {
                    for (m in turns) add(buildJsonObject {
                        put("role", if (m.role == "assistant") "model" else "user")
                        put("parts", buildJsonArray {
                            if (m.text.isNotBlank()) add(buildJsonObject { put("text", m.text) })
                            m.wavBase64?.let { b64 ->
                                add(buildJsonObject { putJsonObject("inlineData") { put("mimeType", "audio/wav"); put("data", b64) } })
                            }
                        })
                    })
                })
                putJsonObject("generationConfig") { put("maxOutputTokens", maxTokens) }
            }
        }

        fun parseGemini(code: Int, body: String): String {
            if (code !in 200..299) throw AiException(geminiError(code, body))
            val root = try { AppJson.parseToJsonElement(body).jsonObject } catch (_: Exception) { throw AiException("پاسخ Gemini قابل خواندن نبود.") }
            val cand = (root["candidates"] as? JsonArray)?.firstOrNull() as? JsonObject
            val parts = ((cand?.get("content") as? JsonObject)?.get("parts") as? JsonArray).orEmpty()
            // Skip thought summaries; keep the answer text.
            val out = parts.joinToString("") { p ->
                val o = p as? JsonObject
                if (o == null || (o["thought"] as? JsonPrimitive)?.content == "true") "" else (o["text"] as? JsonPrimitive)?.content.orEmpty()
            }.let(::stripThinking)
            if (out.isBlank()) {
                val reason = (cand?.get("finishReason") as? JsonPrimitive)?.content
                    ?: ((root["promptFeedback"] as? JsonObject)?.get("blockReason") as? JsonPrimitive)?.content
                throw AiException(if (reason == "MAX_TOKENS") "پاسخ Gemini نیمه‌کاره ماند. دوباره امتحان کن." else "Gemini پاسخی نداد${if (reason != null) " ($reason)" else ""}. دوباره امتحان کن.")
            }
            return out
        }

        fun geminiError(code: Int, body: String): String {
            val err = try { AppJson.parseToJsonElement(body).let { (it as? JsonArray)?.firstOrNull() ?: it }.jsonObject["error"] as? JsonObject } catch (_: Exception) { null }
            val msg = (err?.get("message") as? JsonPrimitive)?.content
            val status = (err?.get("status") as? JsonPrimitive)?.content
            val base = when {
                msg?.contains("API key", ignoreCase = true) == true || code == 401 -> "کلید Gemini معتبر نیست. کلید را دوباره از aistudio.google.com/apikey کپی کن."
                code == 403 -> "Gemini این درخواست را نپذیرفت؛ ممکن است این سرویس در کشور فعلی‌ات در دسترس نباشد."
                code == 400 && status == "FAILED_PRECONDITION" -> "Gemini در این کشور در دسترس نیست."
                code == 404 -> "این مدل Gemini پیدا نشد؛ در تنظیمات مدل دیگری بنویس."
                code == 429 -> "سهمیه‌ی رایگان Gemini فعلاً پر است؛ کمی بعد یا فردا دوباره امتحان کن."
                code >= 500 -> "سرور Gemini موقتاً جواب نداد ($code)."
                else -> "خطای Gemini ($code)."
            }
            return if (msg.isNullOrBlank() || base.contains(msg)) base else "$base\n$msg"
        }

        const val CLAUDE_BASE = "https://api.anthropic.com/v1"
        const val CLAUDE_API_VERSION = "2026-10-21"
        const val CLAUDE_FALLBACK_BETA = "server-side-fallback-2026-07-01"
        const val CLAUDE_DEFAULT_MODEL = "claude-opus-5-5"

        val CLAUDE_MODELS = listOf(
            ModelInfo("claude-opus-5-5", "Claude Opus 5.5", "دقیق‌ترین تصحیح و ارزیابی", 4.0, 20.0),
            ModelInfo("claude-sonnet-5-5", "Claude Sonnet 5.5", "سریع‌تر و ارزان‌تر، کیفیت بالا", 2.0, 10.0),
            ModelInfo("claude-haiku-5-5", "Claude Haiku 5.5", "خیلی ارزان و سریع", 0.10, 0.50),
        )

        fun resolveClaudeModel(stored: String): String = stored.trim().takeIf { it.startsWith("claude-") } ?: CLAUDE_DEFAULT_MODEL

        /** Haiku 5.5 has no server-side fallback; sending the parameter there is pointless or an error. */
        fun claudeSupportsFallback(modelId: String): Boolean = !modelId.startsWith("claude-haiku")

        fun openRouterBody(model: String, messages: List<Msg>, maxTokens: Int): JsonObject = buildJsonObject {
            put("model", model)
            put("max_tokens", maxTokens)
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

        fun parseOpenRouter(code: Int, body: String): String {
            if (code !in 200..299) throw AiException(openRouterError(code, body))
            val root = try { AppJson.parseToJsonElement(body).jsonObject } catch (_: Exception) { throw AiException("پاسخ OpenRouter قابل خواندن نبود.") }
            root["error"]?.let { throw AiException(openRouterError(code, body)) }
            val content = root["choices"]?.jsonArray?.firstOrNull()?.jsonObject?.get("message")?.jsonObject?.get("content")
            val out = when (content) {
                is JsonPrimitive -> content.content
                is JsonArray -> content.joinToString("") { (it as? JsonObject)?.get("text")?.jsonPrimitive?.content.orEmpty() }
                else -> ""
            }.let(::stripThinking)
            if (out.isBlank()) throw AiException("مدل پاسخی نداد. دوباره امتحان کن یا در تنظیمات مدل دیگری انتخاب کن.")
            return out
        }

        /** Some open reasoning models put their reasoning inline. */
        fun stripThinking(s: String): String = s.replace(Regex("(?s)<think>.*?</think>"), "").trim()

        fun openRouterError(code: Int, body: String): String {
            val detail = try {
                AppJson.parseToJsonElement(body).jsonObject["error"]?.jsonObject?.get("message")?.jsonPrimitive?.content
            } catch (_: Exception) { null }
            val base = when (code) {
                401 -> "کلید OpenRouter معتبر نیست."
                402 -> "این مدل رایگان نیست و اعتبار حساب کافی نیست؛ در تنظیمات یک مدل رایگان (:free) انتخاب کن."
                404 -> "این مدل در OpenRouter پیدا نشد؛ در تنظیمات مدل دیگری انتخاب کن."
                429 -> "سهمیه‌ی مدل‌های رایگان OpenRouter فعلاً پر است؛ کمی بعد یا فردا دوباره امتحان کن."
                else -> "خطای OpenRouter ($code)."
            }
            return if (detail.isNullOrBlank()) base else "$base\n$detail"
        }

        fun parseModels(body: String): List<ModelInfo> {
            val data = AppJson.parseToJsonElement(body).jsonObject["data"]?.jsonArray ?: JsonArray(emptyList())
            return data.mapNotNull { el ->
                val o = el as? JsonObject ?: return@mapNotNull null
                val id = o["id"]?.jsonPrimitive?.content ?: return@mapNotNull null
                val arch = o["architecture"] as? JsonObject
                val inputs = (arch?.get("input_modalities") as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
                val outputs = (arch?.get("output_modalities") as? JsonArray)?.map { it.jsonPrimitive.content }.orEmpty()
                if ("text" !in outputs) return@mapNotNull null
                val pricing = o["pricing"] as? JsonObject
                fun price(k: String) = pricing?.get(k)?.jsonPrimitive?.content?.toDoubleOrNull()?.let { if (it < 0) -1.0 else it * 1_000_000 } ?: -1.0
                ModelInfo(id, o["name"]?.jsonPrimitive?.content ?: id, "", price("prompt"), price("completion"), "audio" in inputs)
            }
        }

        fun claudeBody(modelId: String, messages: List<Msg>, maxTokens: Int, effort: Effort): JsonObject {
            val system = messages.filter { it.role == "system" }.joinToString("\n\n") { it.text }
            val turns = messages.filter { it.role != "system" && it.text.isNotBlank() }.toMutableList()
            // The conversation must open with the learner; role-plays open with the examiner's line.
            if (turns.firstOrNull()?.role != "user") turns.add(0, Msg("user", "(Début de la conversation.)"))
            return buildJsonObject {
                put("model", modelId)
                put("max_tokens", maxTokens)
                if (system.isNotBlank()) put("system", system)
                putJsonObject("output_config") { put("effort", effort.wire) }
                if (claudeSupportsFallback(modelId)) put("fallbacks", "default")
                put("messages", buildJsonArray {
                    for (m in turns) add(buildJsonObject {
                        put("role", if (m.role == "assistant") "assistant" else "user")
                        put("content", m.text)
                    })
                })
            }
        }

        /** Returns the answer text, or throws [AiException] with a Persian message. */
        fun parseClaude(code: Int, body: String): String {
            val root = try { AppJson.parseToJsonElement(body).jsonObject } catch (_: Exception) { null }
            if (code !in 200..299 || root == null || root["type"]?.jsonPrimitive?.content == "error") {
                throw AiException(claudeError(code, root))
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

        private fun claudeError(code: Int, root: JsonObject?): String {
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
