package app.captef.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.speech.RecognitionListener
import android.speech.RecognizerIntent
import android.speech.SpeechRecognizer

interface Stt {
    val available: Boolean
    /**
     * Starts one listening turn. [onResult] receives the alternatives (best first), or an empty
     * list when nothing was understood. [onError] receives a Persian message.
     */
    fun listen(accent: String, onPartial: (String) -> Unit, onResult: (List<String>) -> Unit, onError: (String) -> Unit)
    fun stop()
    fun destroy() {}
}

/** On-device / Google speech recognition in French. All calls must come from the main thread. */
class AndroidStt(context: Context) : Stt {
    private val appContext = context.applicationContext
    private val main = Handler(Looper.getMainLooper())
    private var recognizer: SpeechRecognizer? = null

    override val available: Boolean
        get() = try { SpeechRecognizer.isRecognitionAvailable(appContext) } catch (_: Exception) { false }

    override fun listen(accent: String, onPartial: (String) -> Unit, onResult: (List<String>) -> Unit, onError: (String) -> Unit) {
        main.post {
            try {
                recognizer?.destroy()
                val r = SpeechRecognizer.createSpeechRecognizer(appContext)
                recognizer = r
                var delivered = false
                r.setRecognitionListener(object : RecognitionListener {
                    override fun onReadyForSpeech(params: Bundle?) {}
                    override fun onBeginningOfSpeech() {}
                    override fun onRmsChanged(rmsdB: Float) {}
                    override fun onBufferReceived(buffer: ByteArray?) {}
                    override fun onEndOfSpeech() {}
                    override fun onEvent(eventType: Int, params: Bundle?) {}

                    override fun onPartialResults(partialResults: Bundle?) {
                        partialResults?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION)?.firstOrNull()
                            ?.takeIf { it.isNotBlank() }?.let(onPartial)
                    }

                    override fun onResults(results: Bundle?) {
                        if (delivered) return
                        delivered = true
                        onResult(results?.getStringArrayList(SpeechRecognizer.RESULTS_RECOGNITION).orEmpty().filter { it.isNotBlank() })
                    }

                    override fun onError(error: Int) {
                        if (delivered) return
                        delivered = true
                        when (error) {
                            SpeechRecognizer.ERROR_NO_MATCH, SpeechRecognizer.ERROR_SPEECH_TIMEOUT -> onResult(emptyList())
                            SpeechRecognizer.ERROR_INSUFFICIENT_PERMISSIONS -> onError("اجازه‌ی میکروفون داده نشده است.")
                            SpeechRecognizer.ERROR_NETWORK, SpeechRecognizer.ERROR_NETWORK_TIMEOUT, SpeechRecognizer.ERROR_SERVER ->
                                onError("تشخیص گفتار به اینترنت نیاز دارد یا بسته‌ی آفلاین فرانسه نصب نیست.")
                            SpeechRecognizer.ERROR_LANGUAGE_NOT_SUPPORTED, SpeechRecognizer.ERROR_LANGUAGE_UNAVAILABLE ->
                                onError("زبان فرانسه برای تشخیص گفتار روی این دستگاه نصب نیست.")
                            else -> onError("تشخیص گفتار ناموفق بود. دوباره امتحان کن.")
                        }
                    }
                })
                val intent = Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL, RecognizerIntent.LANGUAGE_MODEL_FREE_FORM)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE, accent)
                    .putExtra(RecognizerIntent.EXTRA_LANGUAGE_PREFERENCE, accent)
                    .putExtra(RecognizerIntent.EXTRA_PARTIAL_RESULTS, true)
                    .putExtra(RecognizerIntent.EXTRA_MAX_RESULTS, 4)
                    .putExtra(RecognizerIntent.EXTRA_CALLING_PACKAGE, appContext.packageName)
                r.startListening(intent)
            } catch (_: Exception) {
                onError("تشخیص گفتار روی این دستگاه در دسترس نیست.")
            }
        }
    }

    override fun stop() {
        main.post { try { recognizer?.stopListening() } catch (_: Exception) {} }
    }

    override fun destroy() {
        main.post {
            try { recognizer?.destroy() } catch (_: Exception) {}
            recognizer = null
        }
    }
}

class NoStt : Stt {
    override val available = false
    override fun listen(accent: String, onPartial: (String) -> Unit, onResult: (List<String>) -> Unit, onError: (String) -> Unit) =
        onError("تشخیص گفتار در دسترس نیست.")
    override fun stop() {}
}
