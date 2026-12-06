package app.captef

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import app.captef.ai.AiClient
import app.captef.ai.Provider
import app.captef.ai.Tutor
import app.captef.data.ContentRepo
import app.captef.data.ProgressStore
import app.captef.domain.SessionBuilder
import app.captef.resources.Res
import app.captef.ui.Root
import app.captef.ui.theme.CapTefTheme
import app.captef.update.Updater
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.ExperimentalResourceApi

/** The API key lives outside the progress file, in a directory that is never backed up. */
class SecretStore(private val file: Path, private val fs: FileSystem = SystemFileSystem) {
    private var cached: String? = null

    var apiKey: String
        get() = cached ?: (try { if (fs.exists(file)) fs.read(file) { readUtf8() }.trim() else "" } catch (_: Exception) { "" }).also { cached = it }
        set(value) {
            cached = value.trim()
            try {
                file.parent?.let { fs.createDirectories(it) }
                fs.write(file) { writeUtf8(value.trim()) }
            } catch (_: Exception) {
            }
        }
}

/** Everything screens need, created once per process (and replaceable in tests). */
class AppContainer(
    val platform: Platform,
    val content: ContentRepo,
    val store: ProgressStore,
    val secrets: SecretStore,
    val openRouterSecrets: SecretStore,
    val geminiSecrets: SecretStore,
    val http: HttpClient,
) {
    val tts get() = platform.tts
    val stt get() = platform.stt
    val recorder get() = platform.recorder
    val cacheDir: String get() = platform.cacheDir
    val version: String get() = platform.versionName

    val builder = SessionBuilder(content)
    val ai = AiClient(
        http,
        claudeKey = { secrets.apiKey },
        openRouterKey = { openRouterSecrets.apiKey },
        geminiKey = { geminiSecrets.apiKey },
        provider = {
            when (store.value.settings.aiProvider) { "claude" -> Provider.CLAUDE; "gemini" -> Provider.GEMINI; else -> Provider.OPENROUTER }
        },
        claudeModel = { store.value.settings.aiModel },
        openRouterModel = { store.value.settings.orModel },
        audioModel = { store.value.settings.audioModel },
        geminiModel = { store.value.settings.geminiModel },
    )
    val tutor = Tutor(ai)
    val updater = Updater(http, platform.githubRepo, platform.versionName, platform.updateAsset)

    companion object {
        fun httpClient() = platformHttpClient {
            install(HttpTimeout) {
                connectTimeoutMillis = 20_000
                // Grading with Claude thinks before answering; give it room.
                requestTimeoutMillis = 300_000
                socketTimeoutMillis = 240_000
            }
            expectSuccess = false
        }

        @OptIn(ExperimentalResourceApi::class)
        fun create(platform: Platform): AppContainer {
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            return AppContainer(
                platform = platform,
                content = ContentRepo { path -> Res.readBytes("files/$path").decodeToString() },
                store = ProgressStore("${platform.dataDir}/progress.json".toPath(), scope),
                secrets = SecretStore("${platform.secretsDir}/anthropic.key".toPath()),
                openRouterSecrets = SecretStore("${platform.secretsDir}/openrouter.key".toPath()),
                geminiSecrets = SecretStore("${platform.secretsDir}/gemini.key".toPath()),
                http = httpClient(),
            )
        }
    }
}

val LocalApp = staticCompositionLocalOf<AppContainer> { error("AppContainer not provided") }

/** The whole app, the same on Android and iOS. */
@Composable
fun CapTefApp(container: AppContainer) {
    CapTefTheme {
        CompositionLocalProvider(LocalApp provides container) { Root() }
    }
}
