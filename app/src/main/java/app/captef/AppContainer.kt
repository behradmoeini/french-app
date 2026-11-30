package app.captef

import android.content.Context
import androidx.compose.runtime.staticCompositionLocalOf
import app.captef.ai.AiClient
import app.captef.ai.Tutor
import app.captef.audio.AndroidStt
import app.captef.audio.AndroidTts
import app.captef.audio.Stt
import app.captef.audio.Tts
import app.captef.audio.WavRecorder
import app.captef.data.ContentRepo
import app.captef.data.ProgressStore
import app.captef.domain.SessionBuilder
import app.captef.update.Updater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okhttp3.OkHttpClient
import java.io.File
import java.util.concurrent.TimeUnit

/** The API key lives outside the backed-up progress file. */
class SecretStore(private val file: File) {
    @Volatile private var cached: String? = null

    var apiKey: String
        get() = cached ?: (try { if (file.exists()) file.readText().trim() else "" } catch (_: Exception) { "" }).also { cached = it }
        set(value) {
            cached = value.trim()
            try { file.parentFile?.mkdirs(); file.writeText(value.trim()) } catch (_: Exception) {}
        }
}

/** Everything screens need, created once per process (and replaceable in tests). */
class AppContainer(
    val content: ContentRepo,
    val store: ProgressStore,
    val tts: Tts,
    val stt: Stt,
    val secrets: SecretStore,
    val http: OkHttpClient,
    val cacheDir: File,
    versionName: String,
    githubRepo: String,
) {
    val builder = SessionBuilder(content)
    val ai = AiClient(http, { secrets.apiKey }, { store.value.settings.model })
    val tutor = Tutor(ai)
    val updater = Updater(http, githubRepo, versionName)
    val recorder = WavRecorder()
    val version: String = versionName

    companion object {
        fun create(context: Context): AppContainer {
            val app = context.applicationContext
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val http = OkHttpClient.Builder()
                .connectTimeout(20, TimeUnit.SECONDS).readTimeout(90, TimeUnit.SECONDS).writeTimeout(60, TimeUnit.SECONDS).build()
            return AppContainer(
                content = ContentRepo { app.assets.open(it) },
                store = ProgressStore(File(app.filesDir, "progress.json"), scope),
                tts = AndroidTts(app),
                stt = AndroidStt(app),
                secrets = SecretStore(File(app.noBackupFilesDir, "openrouter.key")),
                http = http,
                cacheDir = app.cacheDir,
                versionName = BuildConfig.VERSION_NAME,
                githubRepo = BuildConfig.GITHUB_REPO,
            )
        }
    }
}

val LocalApp = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }
