package app.captef

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import app.captef.ai.AiClient
import app.captef.ai.AiPrefs
import app.captef.ai.KeyStore
import app.captef.ai.OpenRouterAuth
import app.captef.ai.ProviderId
import app.captef.ai.Tutor
import app.captef.data.ContentRepo
import app.captef.data.ProgressStore
import app.captef.domain.SessionBuilder
import app.captef.resources.Res
import app.captef.ui.Root
import app.captef.ui.theme.CapTefTheme
import app.captef.update.Updater
import app.captef.update.WhatsNew
import io.ktor.client.HttpClient
import io.ktor.client.plugins.HttpTimeout
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import okio.FileSystem
import okio.Path
import okio.Path.Companion.toPath
import org.jetbrains.compose.resources.ExperimentalResourceApi

/** Everything screens need, created once per process (and replaceable in tests). */
class AppContainer(
    val platform: Platform,
    val content: ContentRepo,
    val store: ProgressStore,
    val keys: KeyStore,
    val http: HttpClient,
) {
    val tts get() = platform.tts
    val stt get() = platform.stt
    val recorder get() = platform.recorder
    val cacheDir: String get() = platform.cacheDir
    val version: String get() = platform.versionName

    val builder = SessionBuilder(content)
    val ai = AiClient(http, keys) {
        val st = store.value.settings
        AiPrefs(
            text = ProviderId.of(st.aiProvider) ?: ProviderId.OPENROUTER,
            listener = ProviderId.of(st.audioProvider),
            claudeModel = st.aiModel,
            openRouterModel = st.orModel,
            openRouterAudioModel = st.audioModel,
            geminiModel = st.geminiModel,
            openAiModel = st.openaiModel,
            openAiAudioModel = st.openaiAudioModel,
        )
    }
    val openRouterAuth = OpenRouterAuth(http)
    val tutor = Tutor(ai)
    val updater = Updater(http, platform.githubRepo, platform.versionName, platform.updateAsset)

    /** Decided once, when the process starts: before the first-run questions can be answered. */
    val whatsNew = WhatsNew("${platform.secretsDir}/whats-new-seen".toPath(), platform.buildId, store.value.settings.onboarded, platform.updatedInstall)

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
            val store = ProgressStore("${platform.dataDir}/progress.json".toPath(), scope)
            // Set the interface language before the first frame, so an English learner never sees an RTL flash.
            app.captef.i18n.AppLang.of(store.value.settings.lang)?.let { app.captef.i18n.I18n.lang = it }
            return AppContainer(
                platform = platform,
                content = ContentRepo { path -> Res.readBytes("files/$path").decodeToString() },
                store = store,
                keys = KeyStore.at(platform.secretsDir),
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
