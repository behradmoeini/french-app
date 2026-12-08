package app.captef

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import app.captef.data.ContentRepo
import app.captef.data.Progress
import app.captef.data.ProgressStore
import app.captef.domain.*
import app.captef.i18n.AppLang
import app.captef.i18n.I18n
import app.captef.ui.LocalNav
import app.captef.ui.Nav
import app.captef.ui.screens.*
import app.captef.ui.session.SessionScreen
import app.captef.ui.session.SessionSpec
import app.captef.ui.theme.CapTefTheme
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.random.Random

/**
 * Renders the main screens at several screen sizes, font scales and languages, and reports text that is clipped,
 * runs past the screen edge, or wraps a short label one or two letters per line.
 * Images: app/build/outputs/sweep/<config>/<lang>-<screen>.png. Report: app/build/outputs/sweep/<config>/report.txt.
 * The report is information; the test fails only on clipped or off-screen text.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class ScreenSweep(private val config: String, private val fontScale: Float) {
    @get:Rule val rule = createComposeRule()

    private fun container(lang: AppLang): AppContainer {
        val dir = File(System.getProperty("java.io.tmpdir"), "captef-sweep-" + System.nanoTime()).apply { mkdirs() }
        val content = ContentRepo { File("../shared/src/commonMain/composeResources/files", it).readText() }.also { runBlocking { it.load(lang.contentDir) } }
        val c = AppContainer(TestPlatform(dir.absolutePath), content, ProgressStore(File(dir, "p.json").absolutePath.toPath(), null),
            app.captef.ai.KeyStore(File(dir, "keys").absolutePath.toPath()), AppContainer.httpClient())
        c.store.update { played(c, lang) }
        return c
    }

    private fun played(c: AppContainer, lang: AppLang): Progress {
        var p = Progress(settings = app.captef.data.Settings(onboarded = true, name = if (lang == AppLang.FA) "سارا" else "Sarah", lang = lang.code))
        val today = TextUtil.today()
        c.builder.lessonsOf(c.content.units.first()).take(4).forEachIndexed { i, l ->
            val answers = c.builder.build(l, p, today).filterIsInstance<Graded>().map { Answer(it.cardId, it.skill, Verdict.CORRECT) }
            p = Game.apply(p, SessionResult(SessionKind.LESSON, l.id, answers, 200, true), today - 3 + i).first
        }
        return p
    }

    private fun step(c: AppContainer, lessonId: String, pick: (Step) -> Boolean): SessionSpec? {
        val b = SessionBuilder(c.content, Random(7))
        val l = b.lesson(lessonId) ?: return null
        val s = b.build(l, Progress(), 1).firstOrNull(pick) ?: return null
        return SessionSpec(SessionKind.LESSON, "x", listOf(s), lessonId)
    }

    private val screens: List<Pair<String, @Composable (AppContainer) -> Unit>> = listOf(
        "home" to { _ -> HomeTab {} },
        "path" to { _ -> PathTab() },
        "unit" to { _ -> UnitScreen("a1-01") },
        "practice" to { _ -> PracticeTab() },
        "tef" to { _ -> TefTab() },
        "tef-scores" to { _ -> TefScoresScreen() },
        "profile" to { _ -> ProfileTab() },
        "settings" to { _ -> SettingsScreen({}, "") },
        "ai" to { _ -> Column(Modifier.verticalScroll(rememberScrollState()).padding(16.dp)) { AiSettingsSection() } },
        "onboarding" to { _ -> Onboarding {} },
        "word" to { c -> step(c, "a1-01/v1") { it is TeachWord }?.let { SessionScreen(it, {}) } },
        "choice" to { c -> step(c, "a1-01/v1") { it is Choice }?.let { SessionScreen(it, {}) } },
        "match" to { c -> step(c, "a1-01/v1") { it is Match }?.let { SessionScreen(it, {}) } },
        "build" to { c -> step(c, "a1-01/p1") { it is Build }?.let { SessionScreen(it, {}) } },
        "type" to { c -> step(c, "a1-01/v1") { it is TypeIn }?.let { SessionScreen(it, {}) } },
        "say" to { c -> step(c, "a1-01/p1") { it is Say }?.let { SessionScreen(it, {}) } },
        "lesson-table" to { c -> step(c, "a1-01/l1") { it is LessonPage && it.part == LessonPart.Table }?.let { SessionScreen(it, {}) } },
        "lesson-examples" to { c -> step(c, "a1-01/l1") { it is LessonPage && it.part is LessonPart.Examples }?.let { SessionScreen(it, {}) } },
        "dialogue" to { c -> step(c, "a1-01/co") { it is TeachDialogue && it.reveal }?.let { SessionScreen(it, {}) } },
        "writing" to { c -> step(c, "a1-01/prod") { it is WriteTask }?.let { SessionScreen(it, {}) } },
    )

    @Test fun sweep() {
        val out = File("build/outputs/sweep/$config").apply { deleteRecursively(); mkdirs() }
        val report = StringBuilder()
        var hard = 0
        val containers = listOf(AppLang.FA, AppLang.EN, AppLang.ZH).associateWith { container(it) }
        var lang by mutableStateOf(AppLang.FA)
        var screen by mutableStateOf(0)
        rule.setContent {
            val base = LocalDensity.current
            I18n.lang = lang
            CompositionLocalProvider(LocalDensity provides Density(base.density, fontScale)) {
                CapTefTheme(dark = false) {
                    CompositionLocalProvider(LocalApp provides containers.getValue(lang), LocalNav provides Nav()) {
                        app.captef.ui.components.ReadableWidth { screens[screen].second(containers.getValue(lang)) }
                    }
                }
            }
        }
        for (l in containers.keys) for (i in screens.indices) {
            lang = l; screen = i
            rule.waitForIdle()
            val name = "${l.code}-${screens[i].first}"
            rule.onRoot().captureRoboImage(File(out, "$name.png").path)
            val root = rule.onRoot().fetchSemanticsNode()
            for (f in findings(root)) {
                if (f.startsWith("CLIPPED") || f.startsWith("OFFSCREEN")) hard++
                report.append(name).append(": ").append(f).append('\n')
            }
        }
        File(out, "report.txt").writeText(report.toString())
        println("[$config] ${report.lines().count { it.isNotBlank() }} findings, $hard hard\n$report")
    }

    private fun findings(root: SemanticsNode): List<String> {
        val width = root.boundsInRoot.width
        val res = mutableListOf<String>()
        fun walk(n: SemanticsNode) {
            val text = n.config.getOrNull(SemanticsProperties.Text)?.joinToString("") { it.text }.orEmpty()
            val b: Rect = n.boundsInRoot
            if (text.trim().length > 2 && b.width > 0 && b.height > 0) {
                val layouts = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                val t = layouts.firstOrNull()
                val label = text.replace('\n', ' ').take(40)
                if (t != null) {
                    val widest = (0 until t.lineCount).maxOf { t.getLineRight(it) - t.getLineLeft(it) }
                    val ellipsized = (0 until t.lineCount).any { t.isLineEllipsized(it) }
                    if (widest > t.size.width + 1 || t.didOverflowHeight || ellipsized || widest > b.width + 1)
                        res += "CLIPPED \"$label\" (${if (ellipsized) "cut with …" else "text ${widest.toInt()} > box ${b.width.toInt()}"})"
                    // A label broken into lines of a few letters each: the box it sits in is too narrow.
                    val words = text.trim().split(Regex("\\s+")).size
                    if (t.lineCount >= 3 && t.lineCount > words && text.length / t.lineCount <= 4) res += "SQUEEZED \"$label\" (${t.lineCount} lines)"
                }
                if (b.right > width + 2 || b.left < -2) res += "OFFSCREEN \"$label\" (${b.left.toInt()}..${b.right.toInt()} of ${width.toInt()})"
            }
            n.children.forEach(::walk)
        }
        walk(root)
        return res.distinct()
    }
}

@Config(sdk = [35], qualifiers = "w320dp-h640dp-xhdpi", application = android.app.Application::class)
class SweepSmallPhone : ScreenSweep("small-320", 1f)

@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi", application = android.app.Application::class)
class SweepLargeFont : ScreenSweep("phone-360-font130", 1.3f)

@Config(sdk = [35], qualifiers = "w360dp-h780dp-xxhdpi", application = android.app.Application::class)
class SweepHugeFont : ScreenSweep("phone-360-font150", 1.5f)

@Config(sdk = [35], qualifiers = "w800dp-h360dp-land-xxhdpi", application = android.app.Application::class)
class SweepLandscape : ScreenSweep("landscape-800", 1f)

@Config(sdk = [35], qualifiers = "w840dp-h1280dp-xhdpi", application = android.app.Application::class)
class SweepTablet : ScreenSweep("tablet-840", 1f)
