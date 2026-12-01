package app.captef

import androidx.compose.runtime.Composable
import app.captef.audio.NoStt
import app.captef.audio.NoTts
import app.captef.update.ReleaseInfo
import app.captef.update.Updater

/** A platform with no sound, no microphone and every permission granted. */
class TestPlatform(dir: String) : Platform {
    override val os = "test"
    override val versionName = "1.0.0"
    override val githubRepo = "o/r"
    override val updateAsset = ".apk"
    override val dataDir = dir
    override val secretsDir = dir
    override val cacheDir = dir
    override val tts = NoTts()
    override val stt = NoStt()
    override val recorder = object : Recorder {
        override val isRecording = false
        override fun start(path: String, maxSeconds: Int) = false
        override fun stop() {}
        override fun play(path: String) {}
        override fun stopPlayback() {}
    }
    override fun openUrl(url: String) = false
    override fun installVoices() {}
    override fun setReminders(enabled: Boolean) {}
    override suspend fun applyUpdate(release: ReleaseInfo, updater: Updater, onProgress: (Float) -> Unit) = ""
    @Composable override fun rememberPermission(permission: Permission): ((Boolean) -> Unit) -> Unit = { it(true) }
    @Composable override fun rememberExport(onDone: (String) -> Unit): ((String, String) -> Unit)? = null
    @Composable override fun rememberImport(onText: (String?) -> Unit): (() -> Unit)? = null
}
