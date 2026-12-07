package app.captef

import app.captef.i18n.tr
import app.captef.audio.Stt
import app.captef.audio.Tts
import app.captef.audio.TtsState
import app.captef.data.DialogueLine
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.MainScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import okio.Path.Companion.toPath
import platform.AVFAudio.AVAudioEngine
import platform.AVFAudio.AVAudioPlayer
import platform.AVFAudio.AVAudioRecorder
import platform.AVFAudio.AVAudioSession
import platform.AVFAudio.AVAudioSessionCategoryOptionAllowBluetooth
import platform.AVFAudio.AVAudioSessionCategoryOptionDefaultToSpeaker
import platform.AVFAudio.AVAudioSessionCategoryPlayAndRecord
import platform.AVFAudio.AVFormatIDKey
import platform.AVFAudio.AVLinearPCMBitDepthKey
import platform.AVFAudio.AVLinearPCMIsBigEndianKey
import platform.AVFAudio.AVLinearPCMIsFloatKey
import platform.AVFAudio.AVNumberOfChannelsKey
import platform.AVFAudio.AVSampleRateKey
import platform.AVFAudio.AVSpeechBoundary
import platform.AVFAudio.AVSpeechSynthesisVoice
import platform.AVFAudio.AVSpeechSynthesizer
import platform.AVFAudio.AVSpeechUtterance
import platform.AVFAudio.AVSpeechUtteranceDefaultSpeechRate
import platform.AVFAudio.setActive
import platform.CoreAudioTypes.kAudioFormatLinearPCM
import platform.Foundation.NSLocale
import platform.Foundation.NSNumber
import platform.Foundation.NSURL
import platform.Speech.SFSpeechAudioBufferRecognitionRequest
import platform.Speech.SFSpeechRecognitionTask
import platform.Speech.SFSpeechRecognizer
import platform.Speech.SFTranscription
import platform.darwin.dispatch_async
import platform.darwin.dispatch_get_main_queue

/** One shared audio session for speaking, listening and recording, loud on the speaker. */
@OptIn(ExperimentalForeignApi::class)
internal object AudioSession {
    private var ready = false
    fun ensure() {
        if (ready) return
        val session = AVAudioSession.sharedInstance()
        session.setCategory(
            AVAudioSessionCategoryPlayAndRecord,
            withOptions = AVAudioSessionCategoryOptionDefaultToSpeaker or AVAudioSessionCategoryOptionAllowBluetooth,
            error = null,
        )
        ready = session.setActive(true, error = null)
    }
}

internal fun onMain(block: () -> Unit) = dispatch_async(dispatch_get_main_queue(), block)

/** Text-to-speech with the system's French voices; each dialogue speaker gets a different voice or pitch. */
class IosTts : Tts {
    override val state = MutableStateFlow(TtsState.STARTING)
    override val activeLine = MutableStateFlow(-1)
    override val speaking = MutableStateFlow(false)

    private val synth = AVSpeechSynthesizer()
    private val scope = MainScope()
    private var job: Job? = null
    private var rate = 0.9f
    private var accent = "fr-FR"
    private var voices: List<AVSpeechSynthesisVoice> = emptyList()

    init { refreshVoices() }

    private fun refreshVoices() {
        val french = AVSpeechSynthesisVoice.speechVoices().mapNotNull { it as? AVSpeechSynthesisVoice }
            .filter { it.language.startsWith("fr") }
        voices = french.sortedWith(compareBy({ if (it.language == accent) 0 else 1 }, { -it.quality }, { it.name }))
        state.value = if (voices.isEmpty()) TtsState.NO_FRENCH else TtsState.READY
    }

    override fun configure(rate: Float, accent: String) {
        this.rate = rate.coerceIn(0.5f, 1.3f)
        if (accent != this.accent) { this.accent = accent; refreshVoices() }
    }

    private fun clean(text: String) = text.replace("___", " ").replace("«", "").replace("»", "").replace("\n", ". ")

    private suspend fun say(text: String, speaker: Int, slow: Boolean) {
        AudioSession.ensure()
        val u = AVSpeechUtterance(string = clean(text))
        if (voices.size >= 2) {
            u.voice = voices[speaker % minOf(voices.size, 3)]
        } else {
            u.voice = voices.firstOrNull() ?: AVSpeechSynthesisVoice.voiceWithLanguage(accent)
            u.pitchMultiplier = PITCHES[speaker % PITCHES.size]
        }
        u.rate = AVSpeechUtteranceDefaultSpeechRate * rate * (if (slow) 0.7f else 1f)
        speaking.value = true
        synth.speakUtterance(u)
        delay(150)
        while (synth.speaking) delay(80)
    }

    override fun speak(text: String, slow: Boolean) {
        if (state.value != TtsState.READY || text.isBlank()) return
        stop()
        job = scope.launch {
            say(text, 0, slow)
            speaking.value = false
        }
    }

    override fun speakLines(lines: List<DialogueLine>, onDone: () -> Unit) {
        if (state.value != TtsState.READY || lines.isEmpty()) { onDone(); return }
        stop()
        val speakers = lines.map { it.s }.distinct()
        job = scope.launch {
            lines.forEachIndexed { i, line ->
                activeLine.value = i
                say(line.fr, speakers.indexOf(line.s), false)
                delay(350)
            }
            activeLine.value = -1
            speaking.value = false
            onDone()
        }
    }

    override fun stop() {
        job?.cancel()
        job = null
        synth.stopSpeakingAtBoundary(AVSpeechBoundary.AVSpeechBoundaryImmediate)
        speaking.value = false
        activeLine.value = -1
    }

    private companion object {
        val PITCHES = floatArrayOf(1.0f, 0.85f, 1.15f)
    }
}

/**
 * Speech recognition in French (Apple's recogniser). A turn ends after a short silence, after
 * six seconds without speech, or after twenty seconds.
 */
@OptIn(ExperimentalForeignApi::class)
class IosStt : Stt {
    private val scope = MainScope()
    private var engine: AVAudioEngine? = null
    private var request: SFSpeechAudioBufferRecognitionRequest? = null
    private var task: SFSpeechRecognitionTask? = null
    private var watchdog: Job? = null
    private var finished = true

    override val available: Boolean
        get() = SFSpeechRecognizer(locale = NSLocale(localeIdentifier = "fr-FR")).available

    private fun stopAudio() {
        engine?.let { e ->
            e.stop()
            e.inputNode.removeTapOnBus(0u)
        }
        engine = null
    }

    private fun finish() {
        finished = true
        watchdog?.cancel()
        watchdog = null
        stopAudio()
        request = null
        task = null
    }

    override fun listen(accent: String, onPartial: (String) -> Unit, onResult: (List<String>) -> Unit, onError: (String) -> Unit) {
        task?.cancel()
        finish()
        val recognizer = SFSpeechRecognizer(locale = NSLocale(localeIdentifier = accent))
        if (!recognizer.available) {
            onError(tr("تشخیص گفتار فرانسه الان در دسترس نیست (اینترنت؟).", "French speech recognition isn't available right now (internet?).", "法语语音识别暂时不可用（网络问题？）。"))
            return
        }
        AudioSession.ensure()
        val req = SFSpeechAudioBufferRecognitionRequest()
        req.shouldReportPartialResults = true
        val eng = AVAudioEngine()
        val input = eng.inputNode
        input.installTapOnBus(0u, bufferSize = 1024u, format = input.outputFormatForBus(0u)) { buffer, _ ->
            if (buffer != null) req.appendAudioPCMBuffer(buffer)
        }
        eng.prepare()
        if (!eng.startAndReturnError(null)) {
            input.removeTapOnBus(0u)
            onError(tr("میکروفون شروع نشد.", "The microphone didn't start.", "麦克风无法启动。"))
            return
        }
        engine = eng
        request = req
        finished = false
        var best: List<String> = emptyList()
        val started = nowMillis()
        var lastChange = started
        var heard = false

        fun deliver() {
            if (finished) return
            finish()
            onResult(best)
        }

        task = recognizer.recognitionTaskWithRequest(req) { result, error ->
            onMain {
                if (finished) return@onMain
                if (result != null) {
                    val list = result.transcriptions.mapNotNull { (it as? SFTranscription)?.formattedString }.filter { it.isNotBlank() }
                    if (list.isNotEmpty()) {
                        if (list.first() != best.firstOrNull()) { lastChange = nowMillis(); heard = true }
                        best = list
                        onPartial(list.first())
                    }
                    if (result.final) deliver()
                } else if (error != null) {
                    deliver()
                }
            }
        }
        watchdog = scope.launch {
            while (!finished) {
                delay(200)
                val now = nowMillis()
                val quiet = if (heard) now - lastChange > 1600 else now - started > 6000
                if (quiet || now - started > 20_000) {
                    req.endAudio()
                    stopAudio()
                    delay(2000) // the recogniser sends its final result shortly after the audio ends
                    deliver()
                }
            }
        }
    }

    override fun stop() {
        if (finished) return
        request?.endAudio()
        stopAudio()
    }
}

/** Records 16 kHz mono 16-bit PCM WAV (the format speech models accept) and plays it back. */
@OptIn(ExperimentalForeignApi::class)
class IosRecorder : Recorder {
    private var recorder: AVAudioRecorder? = null
    private var player: AVAudioPlayer? = null

    override val isRecording: Boolean get() = recorder?.recording == true

    override fun start(path: String, maxSeconds: Int): Boolean {
        AudioSession.ensure()
        path.toPath().parent?.let { SystemFileSystem.createDirectories(it) }
        val settings = mapOf<Any?, Any?>(
            AVFormatIDKey to NSNumber(unsignedInt = kAudioFormatLinearPCM),
            AVSampleRateKey to NSNumber(double = 16000.0),
            AVNumberOfChannelsKey to NSNumber(int = 1),
            AVLinearPCMBitDepthKey to NSNumber(int = 16),
            AVLinearPCMIsFloatKey to NSNumber(bool = false),
            AVLinearPCMIsBigEndianKey to NSNumber(bool = false),
        )
        val r = AVAudioRecorder(uRL = NSURL.fileURLWithPath(path), settings = settings, error = null)
        recorder = r
        return r.recordForDuration(maxSeconds.toDouble())
    }

    override fun stop() {
        recorder?.stop()
        recorder = null
    }

    override fun play(path: String) {
        stopPlayback()
        AudioSession.ensure()
        val p = AVAudioPlayer(contentsOfURL = NSURL.fileURLWithPath(path), error = null)
        player = p
        p.play()
    }

    override fun stopPlayback() {
        player?.stop()
        player = null
    }
}
