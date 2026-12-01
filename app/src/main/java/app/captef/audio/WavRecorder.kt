package app.captef.audio

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaPlayer
import android.media.MediaRecorder
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.concurrent.thread

/** Records 16 kHz mono PCM into a WAV file (the format speech models accept) and plays it back. */
class WavRecorder : app.captef.Recorder {
    @Volatile private var recording = false
    private var worker: Thread? = null
    private var player: MediaPlayer? = null

    override val isRecording: Boolean get() = recording

    @SuppressLint("MissingPermission")
    override fun start(path: String, maxSeconds: Int): Boolean = start(File(path), maxSeconds)

    fun start(file: File, maxSeconds: Int = 120, onStopped: () -> Unit = {}): Boolean {
        if (recording) return false
        val min = AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT)
        if (min <= 0) return false
        val rec = try {
            AudioRecord(MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT, min * 2)
        } catch (_: Exception) {
            return false
        }
        if (rec.state != AudioRecord.STATE_INITIALIZED) { rec.release(); return false }
        recording = true
        worker = thread(name = "wav-recorder") {
            val pcm = ByteArrayOutputStream()
            val buf = ByteArray(min)
            try {
                rec.startRecording()
                val limit = maxSeconds.toLong() * RATE * 2
                while (recording && pcm.size() < limit) {
                    val n = rec.read(buf, 0, buf.size)
                    if (n > 0) pcm.write(buf, 0, n) else if (n < 0) break
                }
            } catch (_: Exception) {
            } finally {
                try { rec.stop() } catch (_: Exception) {}
                rec.release()
                recording = false
                try { writeWav(file, pcm.toByteArray()) } catch (_: Exception) {}
                onStopped()
            }
        }
        return true
    }

    /** Stops and waits until the file is written. */
    override fun stop() {
        recording = false
        try { worker?.join(2000) } catch (_: Exception) {}
        worker = null
    }

    override fun play(path: String) = play(File(path))

    fun play(file: File, onDone: () -> Unit = {}) {
        stopPlayback()
        if (!file.exists() || file.length() < 100) { onDone(); return }
        try {
            player = MediaPlayer().apply {
                setDataSource(file.absolutePath)
                setOnCompletionListener { onDone(); stopPlayback() }
                prepare()
                start()
            }
        } catch (_: Exception) {
            onDone()
        }
    }

    override fun stopPlayback() {
        try { player?.release() } catch (_: Exception) {}
        player = null
    }

    companion object {
        const val RATE = 16000

        fun writeWav(file: File, pcm: ByteArray) {
            file.parentFile?.mkdirs()
            RandomAccessFile(file, "rw").use { out ->
                out.setLength(0)
                val header = ByteBuffer.allocate(44).order(ByteOrder.LITTLE_ENDIAN)
                header.put("RIFF".toByteArray(Charsets.US_ASCII)).putInt(36 + pcm.size)
                    .put("WAVE".toByteArray(Charsets.US_ASCII)).put("fmt ".toByteArray(Charsets.US_ASCII))
                    .putInt(16).putShort(1).putShort(1).putInt(RATE).putInt(RATE * 2).putShort(2).putShort(16)
                    .put("data".toByteArray(Charsets.US_ASCII)).putInt(pcm.size)
                out.write(header.array())
                out.write(pcm)
            }
        }
    }
}
