package app.captef.ai

import app.captef.data.AppJson
import io.ktor.client.HttpClient
import io.ktor.client.request.header
import io.ktor.client.request.post
import io.ktor.client.request.setBody
import io.ktor.client.statement.bodyAsText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import kotlin.io.encoding.Base64

data class PhonemeScore(val phoneme: String, val accuracy: Double)

data class WordScore(val word: String, val accuracy: Double, val errorType: String, val phonemes: List<PhonemeScore>)

/** What Azure measured on one recording; scores are 0–100, -1 when missing. */
data class PronAssessment(
    val recognized: String,
    val pron: Double,
    val accuracy: Double,
    val fluency: Double,
    val completeness: Double,
    val words: List<WordScore>,
)

/**
 * Azure AI Speech pronunciation assessment over the short-audio REST API.
 * It listens to the actual recording (16 kHz mono PCM WAV, up to 30 s) and scores each word and sound
 * against the reference sentence, which no chat model does reliably.
 */
class AzurePronunciation(
    private val http: HttpClient,
    private val key: () -> String,
    private val region: () -> String,
) {
    val configured: Boolean get() = key().isNotBlank() && region().isNotBlank()

    suspend fun assess(wav: ByteArray, reference: String, locale: String): Result<PronAssessment> = withContext(Dispatchers.Default) {
        runCatching {
            if (!configured) throw AiException("کلید و منطقه‌ی Azure Speech در تنظیمات وارد نشده است.")
            val resp = http.post("https://${host(region())}/speech/recognition/conversation/cognitiveservices/v1?language=$locale&format=detailed") {
                header("Ocp-Apim-Subscription-Key", key().trim())
                header("Pronunciation-Assessment", assessmentHeader(reference))
                header("Accept", "application/json")
                setBody(io.ktor.http.content.ByteArrayContent(wav, io.ktor.http.ContentType.parse("audio/wav; codecs=audio/pcm; samplerate=16000")))
            }
            parse(resp.status.value, resp.bodyAsText())
        }.recoverCatching { e ->
            throw if (e is AiException) e else AiException("اتصال به Azure Speech برقرار نشد: ${e.message ?: e::class.simpleName}")
        }
    }

    /** Checks key and region without sending audio: the token endpoint answers 200 only for a valid pair. */
    suspend fun test(): Result<Unit> = withContext(Dispatchers.Default) {
        runCatching {
            val resp = http.post("https://${region().trim().lowercase()}.api.cognitive.microsoft.com/sts/v1.0/issueToken") {
                header("Ocp-Apim-Subscription-Key", key().trim())
                setBody("")
            }
            when (resp.status.value) {
                200 -> Unit
                401, 403 -> throw AiException("کلید Azure با این منطقه جور نیست. کلید و Location/Region را از صفحه‌ی Keys and Endpoint منبع Speech کپی کن.")
                else -> throw AiException("خطای Azure (${resp.status.value}).")
            }
        }.recoverCatching { e ->
            throw if (e is AiException) e else AiException("اتصال به Azure برقرار نشد. منطقه را درست بنویس، مثل canadacentral یا eastus.")
        }
    }

    companion object {
        fun host(region: String): String = "${region.trim().lowercase().replace(" ", "")}.stt.speech.microsoft.com"

        fun assessmentHeader(reference: String): String {
            val json = buildJsonObject {
                put("ReferenceText", reference)
                put("GradingSystem", "HundredMark")
                put("Granularity", "Phoneme")
                put("Dimension", "Comprehensive")
                put("EnableMiscue", "True")
            }.toString()
            return Base64.encode(json.encodeToByteArray())
        }

        private fun JsonElement?.num(): Double = ((this as? JsonPrimitive)?.content?.toDoubleOrNull()) ?: -1.0
        private fun JsonElement?.str(): String = (this as? JsonPrimitive)?.content.orEmpty()

        /** Scores sit either directly on the object or inside "PronunciationAssessment"; accept both. */
        private fun JsonObject.score(name: String): Double =
            this[name]?.num()?.takeIf { it >= 0 } ?: (this["PronunciationAssessment"] as? JsonObject)?.get(name).num()

        private fun JsonObject.text(name: String): String =
            this[name].str().ifEmpty { (this["PronunciationAssessment"] as? JsonObject)?.get(name).str() }

        fun parse(code: Int, body: String): PronAssessment {
            when (code) {
                in 200..299 -> {}
                400 -> throw AiException("Azure فایل صدا را نپذیرفت. دوباره ضبط کن (حداکثر ۳۰ ثانیه).")
                401, 403 -> throw AiException("کلید Azure Speech معتبر نیست یا با منطقه جور نیست.")
                429 -> throw AiException("سهمیه‌ی Azure Speech پر شده؛ کمی بعد دوباره امتحان کن.")
                else -> throw AiException("خطای Azure Speech ($code).")
            }
            val root = try { AppJson.parseToJsonElement(body).jsonObject } catch (_: Exception) { throw AiException("پاسخ Azure قابل خواندن نبود.") }
            when (root["RecognitionStatus"].str()) {
                "Success", "" -> {}
                "NoMatch", "InitialSilenceTimeout", "BabbleTimeout" -> throw AiException("صدایی تشخیص داده نشد. نزدیک‌تر به گوشی و واضح‌تر بخوان.")
                else -> throw AiException("Azure صدا را تشخیص نداد (${root["RecognitionStatus"].str()}).")
            }
            val best = (root["NBest"] as? JsonArray)?.firstOrNull() as? JsonObject
                ?: throw AiException("صدایی تشخیص داده نشد. دوباره امتحان کن.")
            val words = (best["Words"] as? JsonArray).orEmpty().mapNotNull { w ->
                val o = w as? JsonObject ?: return@mapNotNull null
                WordScore(
                    word = o["Word"].str(),
                    accuracy = o.score("AccuracyScore"),
                    errorType = o.text("ErrorType").ifEmpty { "None" },
                    phonemes = (o["Phonemes"] as? JsonArray).orEmpty().mapNotNull { p ->
                        (p as? JsonObject)?.let { PhonemeScore(it["Phoneme"].str(), it.score("AccuracyScore")) }
                    },
                )
            }
            return PronAssessment(
                recognized = best["Display"].str().ifEmpty { root["DisplayText"].str() },
                pron = best.score("PronScore"),
                accuracy = best.score("AccuracyScore"),
                fluency = best.score("FluencyScore"),
                completeness = best.score("CompletenessScore"),
                words = words,
            )
        }
    }
}
