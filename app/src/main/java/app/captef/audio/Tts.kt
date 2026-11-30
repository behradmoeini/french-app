package app.captef.audio

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.speech.tts.TextToSpeech
import android.speech.tts.UtteranceProgressListener
import android.speech.tts.Voice
import app.captef.data.DialogueLine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.util.Locale

enum class TtsState { STARTING, READY, NO_FRENCH, UNAVAILABLE }

interface Tts {
    val state: StateFlow<TtsState>
    /** Index of the dialogue line being spoken, or -1. */
    val activeLine: StateFlow<Int>
    val speaking: StateFlow<Boolean>
    fun configure(rate: Float, accent: String)
    fun speak(text: String, slow: Boolean = false)
    fun speakLines(lines: List<DialogueLine>, onDone: () -> Unit = {})
    fun stop()
    fun shutdown() {}
    /** Opens the system screen that installs French voice data. */
    fun installVoices(context: Context) {}
}

/** Android text-to-speech with a French voice; each dialogue speaker gets a distinct voice or pitch. */
class AndroidTts(context: Context) : Tts {
    private val appContext = context.applicationContext
    override val state = MutableStateFlow(TtsState.STARTING)
    override val activeLine = MutableStateFlow(-1)
    override val speaking = MutableStateFlow(false)

    private var rate = 0.9f
    private var accent = "fr-FR"
    private var voices: List<Voice> = emptyList()
    private var onLinesDone: (() -> Unit)? = null
    private var lastLineId = ""
    private var tts: TextToSpeech? = null

    init {
        tts = try {
            TextToSpeech(appContext) { status -> onInit(status) }
        } catch (_: Exception) {
            state.value = TtsState.UNAVAILABLE
            null
        }
    }

    private fun onInit(status: Int) {
        val engine = tts
        if (status != TextToSpeech.SUCCESS || engine == null) {
            state.value = TtsState.UNAVAILABLE
            return
        }
        engine.setOnUtteranceProgressListener(object : UtteranceProgressListener() {
            override fun onStart(id: String?) {
                speaking.value = true
                activeLine.value = id?.removePrefix("line-")?.toIntOrNull() ?: -1
            }

            override fun onDone(id: String?) = finished(id)

            @Deprecated("Deprecated in Java")
            override fun onError(id: String?) = finished(id)

            override fun onError(id: String?, errorCode: Int) = finished(id)
        })
        applyLocale()
    }

    private fun finished(id: String?) {
        if (id == null || !id.startsWith("line-") || id == lastLineId) {
            speaking.value = false
            activeLine.value = -1
            if (id == lastLineId && id.isNotEmpty()) {
                lastLineId = ""
                onLinesDone?.let { cb -> onLinesDone = null; cb() }
            }
        }
    }

    private fun locale(): Locale = if (accent == "fr-CA") Locale.CANADA_FRENCH else Locale.FRANCE

    private fun applyLocale() {
        val engine = tts ?: return
        val res = try { engine.setLanguage(locale()) } catch (_: Exception) { TextToSpeech.LANG_NOT_SUPPORTED }
        val ok = if (res == TextToSpeech.LANG_MISSING_DATA || res == TextToSpeech.LANG_NOT_SUPPORTED) {
            // fall back to any French
            val r2 = try { engine.setLanguage(Locale.FRENCH) } catch (_: Exception) { TextToSpeech.LANG_NOT_SUPPORTED }
            r2 != TextToSpeech.LANG_MISSING_DATA && r2 != TextToSpeech.LANG_NOT_SUPPORTED
        } else true
        if (!ok) {
            state.value = TtsState.NO_FRENCH
            return
        }
        voices = try {
            val all = engine.voices.orEmpty().filter { it.locale.language == "fr" && !it.isNetworkConnectionRequired }
            val country = locale().country
            (all.filter { it.locale.country == country }.sortedBy { it.name } +
                all.filter { it.locale.country != country }.sortedBy { it.name })
        } catch (_: Exception) {
            emptyList()
        }
        state.value = TtsState.READY
    }

    override fun configure(rate: Float, accent: String) {
        this.rate = rate.coerceIn(0.5f, 1.3f)
        if (accent != this.accent) {
            this.accent = accent
            if (state.value != TtsState.STARTING && state.value != TtsState.UNAVAILABLE) applyLocale()
        }
    }

    private fun useVoice(index: Int) {
        val engine = tts ?: return
        try {
            if (voices.size >= 2) {
                engine.voice = voices[index % minOf(voices.size, 3)]
                engine.setPitch(1f)
            } else {
                engine.setPitch(PITCHES[index % PITCHES.size])
            }
        } catch (_: Exception) {
        }
    }

    override fun speak(text: String, slow: Boolean) {
        val engine = tts ?: return
        if (state.value != TtsState.READY || text.isBlank()) return
        onLinesDone = null
        lastLineId = ""
        useVoice(0)
        engine.setSpeechRate(if (slow) rate * 0.65f else rate)
        engine.speak(clean(text), TextToSpeech.QUEUE_FLUSH, Bundle(), "one-" + System.nanoTime())
    }

    override fun speakLines(lines: List<DialogueLine>, onDone: () -> Unit) {
        val engine = tts ?: run { onDone(); return }
        if (state.value != TtsState.READY || lines.isEmpty()) { onDone(); return }
        engine.stop()
        engine.setSpeechRate(rate)
        val speakers = lines.map { it.s }.distinct()
        onLinesDone = onDone
        lastLineId = "line-${lines.size - 1}"
        lines.forEachIndexed { i, line ->
            useVoice(speakers.indexOf(line.s))
            engine.speak(clean(line.fr), if (i == 0) TextToSpeech.QUEUE_FLUSH else TextToSpeech.QUEUE_ADD, Bundle(), "line-$i")
            engine.playSilentUtterance(350, TextToSpeech.QUEUE_ADD, "gap-$i")
        }
    }

    private fun clean(text: String) = text.replace("___", " ").replace("«", "").replace("»", "").replace("\n", ". ")

    override fun stop() {
        onLinesDone = null
        lastLineId = ""
        try { tts?.stop() } catch (_: Exception) {}
        speaking.value = false
        activeLine.value = -1
    }

    override fun shutdown() {
        try { tts?.shutdown() } catch (_: Exception) {}
        tts = null
    }

    override fun installVoices(context: Context) {
        try {
            context.startActivity(Intent(TextToSpeech.Engine.ACTION_INSTALL_TTS_DATA).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (_: Exception) {
            try {
                context.startActivity(Intent("com.android.settings.TTS_SETTINGS").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            } catch (_: Exception) {
            }
        }
    }

    private companion object {
        val PITCHES = floatArrayOf(1.0f, 0.82f, 1.18f)
    }
}

/** Silent implementation for previews and tests. */
class NoTts : Tts {
    override val state = MutableStateFlow(TtsState.READY)
    override val activeLine = MutableStateFlow(-1)
    override val speaking = MutableStateFlow(false)
    override fun configure(rate: Float, accent: String) {}
    override fun speak(text: String, slow: Boolean) {}
    override fun speakLines(lines: List<DialogueLine>, onDone: () -> Unit) = onDone()
    override fun stop() {}
}
