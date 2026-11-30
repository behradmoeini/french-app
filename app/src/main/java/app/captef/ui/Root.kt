package app.captef.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.captef.LocalApp
import app.captef.ui.components.*
import app.captef.ui.screens.*
import app.captef.ui.session.SessionScreen
import app.captef.ui.theme.LocalExtra
import app.captef.update.ReleaseInfo
import app.captef.update.Updater
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** State of the in-app updater, shared by the home banner, the dialog and the settings screen. */
class UpdateState {
    var release by mutableStateOf<ReleaseInfo?>(null)
    var status by mutableStateOf("")
    var progress by mutableFloatStateOf(-1f)
    var dialog by mutableStateOf(false)
    var lastCheck = 0L
}

@Composable
fun Root() {
    val app = LocalApp.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val nav = remember { Nav() }
    val holder = rememberSaveableStateHolder()
    val p by app.store.state.collectAsStateWithLifecycle()
    var ready by remember { mutableStateOf(app.content.loaded) }
    val upd = remember { UpdateState() }

    LaunchedEffect(Unit) {
        if (!ready) { withContext(Dispatchers.IO) { runCatching { app.content.load() } }; ready = app.content.loaded }
    }
    LaunchedEffect(p.settings.ttsRate, p.settings.accent) { app.tts.configure(p.settings.ttsRate, p.settings.accent) }

    fun check(manual: Boolean) {
        val now = System.currentTimeMillis()
        if (!manual && now - upd.lastCheck < 30 * 60_000L) return
        upd.lastCheck = now
        if (manual) upd.status = "در حال بررسی…"
        scope.launch {
            app.updater.check().onSuccess { r ->
                upd.release = r
                upd.status = if (r == null) "آخرین نسخه نصب است." else "نسخه‌ی ${r.version} آماده است."
                if (r != null) upd.dialog = true
            }.onFailure { if (manual) upd.status = "بررسی ناموفق بود (اینترنت؟)." }
        }
    }
    // Every time the app comes to the foreground it looks at the repository's latest release.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { check(false) }

    fun install() {
        val r = upd.release ?: return
        if (!Updater.canInstall(ctx)) {
            upd.status = "اول اجازه‌ی «نصب برنامه از این منبع» را به Cap TEF بده، بعد دوباره «به‌روزرسانی» را بزن."
            Updater.requestInstallPermission(ctx)
            return
        }
        upd.progress = 0f; upd.status = "در حال دانلود…"
        scope.launch {
            app.updater.download(r, File(app.cacheDir, "updates/cap-tef-${r.version}.apk")) { upd.progress = it }
                .onSuccess { f -> upd.progress = -1f; upd.status = "دانلود شد؛ نصب را تأیید کن."; if (!Updater.install(ctx, f)) upd.status = "باز کردن نصب‌کننده ناموفق بود." }
                .onFailure { upd.progress = -1f; upd.status = "دانلود ناموفق بود: ${it.message}" }
        }
    }

    CompositionLocalProvider(LocalNav provides nav) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            when {
                !ready -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("🧭", fontSize = 64.sp); Text("Cap TEF", style = MaterialTheme.typography.headlineMedium); Loading() }
                }
                !p.settings.onboarded -> Onboarding(onDone = {})
                else -> {
                    BackHandler(enabled = nav.stack.size > 1 && nav.current !is Screen.Session) { nav.pop() }
                    val screen = nav.current
                    holder.SaveableStateProvider(key = screen.hashCode().toString() + screen::class.simpleName) {
                        when (screen) {
                            Screen.Main -> MainScaffold(upd, ::install)
                            is Screen.UnitDetail -> UnitScreen(screen.unitId)
                            is Screen.Session -> SessionScreen(screen.spec, onExit = nav::pop, onNext = app.builder.nextLesson(p)?.takeIf { screen.spec.lessonId != null }?.let { nl ->
                                { nav.replace(Screen.Session(lessonSpec(app, app.builder.nextLesson(app.store.value) ?: nl))) }
                            })
                            Screen.Settings -> SettingsScreen(onCheckUpdate = { check(true) }, updateStatus = upd.status)
                            Screen.Resources -> ResourcesScreen()
                            Screen.MatchGame -> MatchGameScreen()
                            Screen.AiChat -> AiChatScreen()
                            Screen.TefGuide -> TefGuideScreen()
                            Screen.TefScores -> TefScoresScreen()
                            is Screen.TefExam -> TefExamScreen(screen.listening, screen.full, screen.kind)
                            is Screen.TefWritingList -> TefWritingListScreen(screen.section)
                            is Screen.TefWriting -> TefWritingScreen(screen.prompt)
                            is Screen.TefSpeakingList -> TefSpeakingListScreen(screen.section)
                            is Screen.TefSpeaking -> TefSpeakingScreen(screen.prompt)
                        }
                    }
                }
            }
        }
        val r = upd.release
        if (upd.dialog && r != null) {
            AlertDialog(
                onDismissRequest = { if (upd.progress < 0f) upd.dialog = false },
                title = { Text("نسخه‌ی جدید ${r.version}") },
                text = {
                    Column {
                        Text("نسخه‌ی فعلی: ${app.version}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        if (r.notes.isNotBlank()) AutoText(r.notes.take(600), Modifier.fillMaxWidth().padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium)
                        if (upd.progress >= 0f) { Spacer(Modifier.height(10.dp)); Bar(upd.progress) }
                        if (upd.status.isNotBlank()) Text(upd.status, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(enabled = upd.progress < 0f, onClick = ::install) { Text("به‌روزرسانی") } },
                dismissButton = { TextButton(enabled = upd.progress < 0f, onClick = { upd.dialog = false }) { Text("بعداً") } },
            )
        }
    }
}

@Composable
private fun MainScaffold(upd: UpdateState, install: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val extra = LocalExtra.current
    val tabs = listOf("🏠" to "خانه", "🗺️" to "مسیر", "🎮" to "تمرین", "🎯" to "TEF", "📈" to "من")
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.weight(1f).statusBarsPadding()) {
            when (tab) {
                0 -> HomeTab(updateBanner = {
                    upd.release?.let { r ->
                        Banner("نسخه‌ی جدید ${r.version} آماده است.", extra.successContainer, extra.success, action = "به‌روزرسانی") { upd.dialog = true }
                        Spacer(Modifier.height(12.dp))
                    }
                })
                1 -> PathTab()
                2 -> PracticeTab()
                3 -> TefTab()
                else -> ProfileTab()
            }
        }
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEachIndexed { i, (emoji, label) ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(emoji, fontSize = 20.sp) }, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
            }
        }
    }
}
