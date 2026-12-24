package app.captef.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.captef.LocalApp
import app.captef.PlatformBackHandler
import app.captef.domain.TextUtil
import app.captef.nowMillis
import app.captef.ui.components.*
import app.captef.ui.screens.*
import app.captef.ui.session.SessionScreen
import app.captef.ui.theme.LocalExtra
import app.captef.i18n.AppLang
import app.captef.i18n.I18n
import app.captef.i18n.tr
import app.captef.update.RELEASE_NOTES
import app.captef.update.ReleaseInfo
import app.captef.update.WhatsNew
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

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
    val scope = rememberCoroutineScope()
    val nav = remember { Nav() }
    val holder = rememberSaveableStateHolder()
    val p by app.store.state.collectAsStateWithLifecycle()
    // Learners from before the language choice existed were all on the Persian course.
    val lang = AppLang.of(p.settings.lang)?.takeIf { it.available } ?: if (p.settings.onboarded) AppLang.FA else null
    SideEffect { if (lang != null) I18n.lang = lang }
    var ready by remember { mutableStateOf(lang != null && app.content.loaded && app.content.dir == lang.contentDir) }
    val upd = remember { UpdateState() }

    LaunchedEffect(lang) {
        if (lang == null) return@LaunchedEffect
        if (!(app.content.loaded && app.content.dir == lang.contentDir)) {
            ready = false
            withContext(Dispatchers.Default) { runCatching { app.content.load(lang.contentDir) } }
        }
        ready = app.content.loaded && app.content.dir == lang.contentDir
    }
    LaunchedEffect(p.settings.ttsRate, p.settings.accent) { app.tts.configure(p.settings.ttsRate, p.settings.accent) }

    fun check(manual: Boolean) {
        if (!app.platform.selfUpdate) return
        val now = nowMillis()
        if (!manual && now - upd.lastCheck < 30 * 60_000L) return
        upd.lastCheck = now
        if (manual) upd.status = tr("در حال بررسی…", "Checking…", "正在检查…")
        scope.launch {
            app.updater.check().onSuccess { r ->
                upd.release = r
                upd.status = if (r == null) tr("آخرین نسخه نصب است.", "You have the latest version.", "已是最新版本。") else tr("نسخه‌ی ${r.version} آماده است.", "Version ${r.version} is ready.", "${r.version} 版本已就绪。")
                if (r != null) upd.dialog = true
            }.onFailure { if (manual) upd.status = tr("بررسی ناموفق بود (اینترنت؟).", "Check failed (internet?).", "检查失败（网络问题？）。") }
        }
    }
    // Every time the app comes to the foreground it looks at the repository's latest release.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { check(false) }
    // Leaving the screen: write progress now; iOS also plans its reminders here.
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
        app.store.saveNow()
        app.platform.onAppHidden(app.store.value)
    }

    fun install() {
        val r = upd.release ?: return
        if (upd.progress >= 0f) return
        upd.progress = 0f; upd.status = ""
        scope.launch {
            upd.status = app.platform.applyUpdate(r, app.updater) { upd.progress = it }
            upd.progress = -1f
        }
    }

    // Leaving a lesson, review or simulator for a menu is a natural break: the only place a
    // full-screen ad may appear (the platform rate-limits it). Never while an exercise is open.
    val lastScreen = remember { arrayOfNulls<Screen>(1) }
    LaunchedEffect(nav.current) {
        val prev = lastScreen[0]
        lastScreen[0] = nav.current
        if (prev != null && prev.isActivity() && !nav.current.isActivity()) app.platform.ads.onNaturalBreak()
    }

    CompositionLocalProvider(LocalNav provides nav) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) { ReadableWidth {
            when {
                lang == null -> LanguagePicker { chosen -> app.store.update { it.copy(settings = it.settings.copy(lang = chosen.code)) } }
                !ready -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) { Text("🧭", fontSize = 64.sp); Text("Cap TEF", style = MaterialTheme.typography.headlineMedium); Loading() }
                }
                !p.settings.onboarded -> Onboarding(onDone = {})
                else -> {
                    PlatformBackHandler(enabled = nav.stack.size > 1 && nav.current !is Screen.Session) { nav.pop() }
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
        } }
        val r = upd.release
        // Only over a menu, never over the first-run questions, a lesson or a simulator.
        if (app.whatsNew.pending && ready && p.settings.onboarded && !nav.current.isActivity()) {
            WhatsNewDialog(WhatsNew.lines(RELEASE_NOTES), onClose = app.whatsNew::close)
        } else if (upd.dialog && r != null) {
            AlertDialog(
                onDismissRequest = { if (upd.progress < 0f) upd.dialog = false },
                title = { Text(tr("نسخه‌ی جدید ${r.version}", "New version ${r.version}", "新版本 ${r.version}")) },
                text = {
                    Column(Modifier.verticalScroll(rememberScrollState())) {
                        Text(tr("نسخه‌ی فعلی: ${app.version}", "Current version: ${app.version}", "当前版本：${app.version}"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Spacer(Modifier.height(8.dp))
                        NoteLines(WhatsNew.lines(r.notes))
                        if (upd.progress >= 0f) { Spacer(Modifier.height(10.dp)); Bar(upd.progress) }
                        if (upd.status.isNotBlank()) Text(upd.status, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
                    }
                },
                confirmButton = { TextButton(enabled = upd.progress < 0f, onClick = ::install) { Text(tr("به‌روزرسانی", "Update", "更新")) } },
                dismissButton = { TextButton(enabled = upd.progress < 0f, onClick = { upd.dialog = false }) { Text(tr("بعداً", "Later", "稍后")) } },
            )
        }
    }
}

/** After an update: what changed, once, with one button. */
@Composable
fun WhatsNewDialog(lines: List<String>, onClose: () -> Unit) {
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("برنامه به‌روز شد", "The app was updated", "应用已更新")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text(tr("چه چیزی عوض شده:", "What changed:", "更新内容："), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(8.dp))
                NoteLines(lines)
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text(tr("باشه", "OK", "好的")) } },
    )
}

/** Each line runs in the direction of its own language, bullet included: the notes are English in every interface language. */
@Composable
private fun NoteLines(lines: List<String>) {
    for (line in lines) {
        CompositionLocalProvider(LocalLayoutDirection provides if (TextUtil.isRtl(line)) LayoutDirection.Rtl else LayoutDirection.Ltr) { Bullet(line) }
    }
}

/** Screens where the learner is doing an exercise, a recording or a timed simulator. */
private fun Screen.isActivity(): Boolean = when (this) {
    is Screen.Session, is Screen.TefExam, is Screen.TefWriting, is Screen.TefSpeaking, Screen.MatchGame, Screen.AiChat -> true
    else -> false
}

@Composable
private fun MainScaffold(upd: UpdateState, install: () -> Unit) {
    var tab by remember { mutableIntStateOf(0) }
    val extra = LocalExtra.current
    val tabs = listOf("🏠" to tr("خانه", "Home", "首页"), "🗺️" to tr("مسیر", "Path", "路线"), "🎮" to tr("تمرین", "Practice", "练习"), "🎯" to "TEF", "📈" to tr("من", "Me", "我"))
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        Box(Modifier.weight(1f).statusBarsPadding()) {
            when (tab) {
                0 -> HomeTab(updateBanner = {
                    upd.release?.let { r ->
                        Banner(tr("نسخه‌ی جدید ${r.version} آماده است.", "Version ${r.version} is ready.", "新版本 ${r.version} 已就绪。"), extra.successContainer, extra.success, action = tr("به‌روزرسانی", "Update", "更新")) { upd.dialog = true }
                        Spacer(Modifier.height(12.dp))
                    }
                })
                1 -> PathTab()
                2 -> PracticeTab()
                3 -> TefTab()
                else -> ProfileTab()
            }
        }
        LocalApp.current.platform.ads.Banner(Modifier.fillMaxWidth())
        NavigationBar(containerColor = MaterialTheme.colorScheme.surface) {
            tabs.forEachIndexed { i, (emoji, label) ->
                NavigationBarItem(selected = tab == i, onClick = { tab = i }, icon = { Text(emoji, fontSize = 20.sp) }, label = { Text(label, style = MaterialTheme.typography.labelSmall) })
            }
        }
    }
}
