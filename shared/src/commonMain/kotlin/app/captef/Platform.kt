package app.captef

import androidx.compose.runtime.Composable
import app.captef.audio.Stt
import app.captef.audio.Tts
import app.captef.data.Progress
import app.captef.update.ReleaseInfo
import app.captef.update.Updater

/** Records the learner's voice into a WAV file (16 kHz mono PCM, the format speech models accept). */
interface Recorder {
    val isRecording: Boolean
    fun start(path: String, maxSeconds: Int = 120): Boolean
    /** Stops and waits until the file is written. */
    fun stop()
    fun play(path: String)
    fun stopPlayback()
}

enum class Permission { MICROPHONE, SPEECH, NOTIFICATIONS }

/** Everything the shared app needs from Android or iOS. */
interface Platform {
    /** "android" or "ios". */
    val os: String
    val versionName: String
    /** Tells two installed builds apart, also when the version name stays the same: name and build number. */
    val buildId: String get() = versionName
    /** True if this install was updated since it was first installed, false if it is new, null if the system does not say. */
    val updatedInstall: Boolean? get() = null
    val githubRepo: String
    /** File suffix of this platform's build in a GitHub release (".apk" or ".ipa"). */
    val updateAsset: String
    /** Where progress lives (kept by backups on Android). */
    val dataDir: String
    /** Where the API key lives (never backed up). */
    val secretsDir: String
    val cacheDir: String
    val tts: Tts
    val stt: Stt
    val recorder: Recorder
    /** Ads shown by this build; none on iOS and in the sideloaded Android build. */
    val ads: Ads get() = NoAds
    /** False when the store delivers updates (Google Play): no GitHub release checks at all. */
    val selfUpdate: Boolean get() = true

    fun openUrl(url: String): Boolean
    /** Opens the system screen where French voices are installed. */
    fun installVoices()
    fun setReminders(enabled: Boolean)
    /** Called when the app leaves the screen; iOS schedules its reminders here. */
    fun onAppHidden(progress: Progress) {}

    /** Installs the update or hands it to the system; returns a Persian status line. */
    suspend fun applyUpdate(release: ReleaseInfo, updater: Updater, onProgress: (Float) -> Unit): String

    /** Returns a function that asks for [permission] (if needed) and reports whether it is granted. */
    @Composable
    fun rememberPermission(permission: Permission): ((Boolean) -> Unit) -> Unit

    /** Saves [text] as a file the user chooses or shares; null when unsupported. */
    @Composable
    fun rememberExport(onDone: (String) -> Unit): ((fileName: String, text: String) -> Unit)?

    /** Lets the user pick a file and returns its text (null on cancel); null when unsupported. */
    @Composable
    fun rememberImport(onText: (String?) -> Unit): (() -> Unit)?
}
