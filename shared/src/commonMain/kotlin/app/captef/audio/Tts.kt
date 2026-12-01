package app.captef.audio

import app.captef.data.DialogueLine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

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
