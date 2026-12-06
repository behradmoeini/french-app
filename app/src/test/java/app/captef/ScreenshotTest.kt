package app.captef

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import app.captef.data.ContentRepo
import app.captef.data.Progress
import app.captef.data.ProgressStore
import app.captef.domain.*
import app.captef.ui.LocalNav
import app.captef.ui.Nav
import app.captef.ui.lessonSpec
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

/** Renders the main screens on the JVM; images land in app/build/outputs/roborazzi. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi", application = android.app.Application::class)
class ScreenshotTest {
    @get:Rule val rule = createComposeRule()

    private fun container(progress: (AppContainer) -> Progress = { Progress() }): AppContainer {
        val dir = File(System.getProperty("java.io.tmpdir"), "captef-test-" + System.nanoTime()).apply { mkdirs() }
        val content = ContentRepo { File("../shared/src/commonMain/composeResources/files", it).readText() }.also { runBlocking { it.load() } }
        val c = AppContainer(TestPlatform(dir.absolutePath), content, ProgressStore(File(dir, "p.json").absolutePath.toPath(), null),
            app.captef.ai.KeyStore(File(dir, "keys").absolutePath.toPath()), AppContainer.httpClient())
        c.store.update { progress(c) }
        return c
    }

    private fun shot(name: String, c: AppContainer, content: @Composable () -> Unit) {
        rule.setContent { CapTefTheme(dark = false) { CompositionLocalProvider(LocalApp provides c, LocalNav provides Nav()) { content() } } }
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    private fun played(c: AppContainer): Progress {
        var p = Progress(settings = app.captef.data.Settings(onboarded = true, name = "سارا"))
        val today = TextUtil.today()
        c.builder.lessonsOf(c.content.units.first()).take(4).forEachIndexed { i, l ->
            val answers = c.builder.build(l, p, today).filterIsInstance<Graded>().map { Answer(it.cardId, it.skill, Verdict.CORRECT) }
            p = Game.apply(p, SessionResult(SessionKind.LESSON, l.id, answers, 200, true), today - 3 + i).first
        }
        return p
    }

    private fun step(c: AppContainer, lessonId: String, pick: (Step) -> Boolean): SessionSpec {
        val l = SessionBuilder(c.content, Random(7)).let { b -> b.lesson(lessonId)!!.let { it to b.build(it, Progress(), 1) } }
        return SessionSpec(SessionKind.LESSON, "x", listOf(l.second.first(pick)), lessonId)
    }

    @Test fun home() { val c = container(); c.store.update { played(c) }; shot("home", c) { HomeTab {} } }
    @Test fun path() { val c = container(); c.store.update { played(c) }; shot("path", c) { PathTab() } }
    @Test fun unit() { val c = container(); c.store.update { played(c) }; shot("unit", c) { UnitScreen("a1-01") } }
    @Test fun practice() { val c = container(); shot("practice", c) { PracticeTab() } }
    @Test fun tef() { val c = container(); shot("tef", c) { TefTab() } }
    @Test fun tefScores() { val c = container(); shot("tef-scores", c) { TefScoresScreen() } }
    @Test fun profile() { val c = container(); c.store.update { played(c) }; shot("profile", c) { ProfileTab() } }
    @Config(qualifiers = "w411dp-h2400dp-xxhdpi")
    @Test fun aiSettings() {
        val c = container()
        c.keys[app.captef.ai.ProviderId.GEMINI] = "AIzaSyA1234567890abcdefghijklmnopqrstu"
        c.store.update { it.copy(settings = it.settings.copy(aiProvider = "gemini")) }
        shot("ai-settings", c) {
            androidx.compose.foundation.layout.Column(androidx.compose.ui.Modifier.padding(androidx.compose.ui.unit.Dp(16f))) { app.captef.ui.screens.AiSettingsSection() }
        }
    }
    @Test fun settings() { val c = container(); shot("settings", c) { SettingsScreen({}, "") } }
    @Test fun onboarding() { val c = container(); shot("onboarding", c) { Onboarding {} } }
    @Test fun teachWord() { val c = container(); shot("step-word", c) { SessionScreen(step(c, "a1-01/v1") { it is TeachWord }, {}) } }
    @Test fun choice() { val c = container(); shot("step-choice", c) { SessionScreen(step(c, "a1-01/v1") { it is Choice }, {}) } }
    @Test fun match() { val c = container(); shot("step-match", c) { SessionScreen(step(c, "a1-01/v1") { it is Match }, {}) } }
    @Test fun build() { val c = container(); shot("step-build", c) { SessionScreen(step(c, "a1-01/p1") { it is Build }, {}) } }
    @Test fun type() { val c = container(); shot("step-type", c) { SessionScreen(step(c, "a1-01/v1") { it is TypeIn }, {}) } }
    @Test fun say() { val c = container(); shot("step-say", c) { SessionScreen(step(c, "a1-01/p1") { it is Say }, {}) } }
    @Test fun grammar() { val c = container(); shot("step-grammar", c) { SessionScreen(step(c, "a1-01/g1") { it is LessonRecap }, {}) } }
    @Test fun lessonText() { val c = container(); shot("lesson-1-text", c) { SessionScreen(step(c, "a1-01/l1") { it is LessonPage && it.part is LessonPart.Section }, {}) } }
    @Test fun lessonBack() {
        val c = container()
        val pages = SessionBuilder(c.content, Random(7)).let { b -> b.build(b.lesson("a1-01/l1")!!, Progress(), 1) }
        rule.setContent { CapTefTheme(dark = false) { CompositionLocalProvider(LocalApp provides c, LocalNav provides Nav()) { SessionScreen(SessionSpec(SessionKind.LESSON, "x", pages, "a1-01/l1"), {}) } } }
        rule.onNodeWithText("ادامه").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/lesson-0-back.png")
    }

    @Test fun lessonMixedText() {
        val c = container()
        val g = c.content.unit("a1-01")!!.grammar[1]
        val page = LessonPage(g, LessonPart.Section(g.explain.split("\n\n")[2]), 2, 8)
        shot("lesson-4-mixed", c) { SessionScreen(SessionSpec(SessionKind.LESSON, "x", listOf(page), "a1-01/l2"), {}) }
    }

    @Test fun lessonTable() { val c = container(); shot("lesson-2-table", c) { SessionScreen(step(c, "a1-01/l1") { it is LessonPage && it.part == LessonPart.Table }, {}) } }
    @Test fun lessonExamples() { val c = container(); shot("lesson-3-examples", c) { SessionScreen(step(c, "a1-01/l1") { it is LessonPage && it.part is LessonPart.Examples }, {}) } }
    @Test fun unitLocked() { val c = container(); c.store.update { it.copy(settings = it.settings.copy(onboarded = true)) }; shot("unit-locked", c) { UnitScreen("a1-01") } }
    @Test fun dialogue() { val c = container(); shot("step-dialogue", c) { SessionScreen(step(c, "a1-01/co") { it is TeachDialogue && it.reveal }, {}) } }
    @Test fun reading() { val c = container(); shot("step-reading", c) { SessionScreen(step(c, "a1-01/ce") { it is Choice }, {}) } }
    @Test fun writing() { val c = container(); shot("step-writing", c) { SessionScreen(step(c, "a1-01/prod") { it is WriteTask }, {}) } }

    private fun checkedShot(name: String, wrong: Boolean) {
        val c = container()
        val spec = step(c, "a1-01/g1") { it is Choice && it.why.isNotBlank() }
        val st = spec.steps.first() as Choice
        val pick = if (wrong) (st.correct + 1) % st.options.size else st.correct
        rule.setContent { CapTefTheme(dark = false) { CompositionLocalProvider(LocalApp provides c, LocalNav provides Nav()) { SessionScreen(spec, {}) } } }
        rule.onNodeWithText(st.options[pick]).performClick()
        rule.onNodeWithText("بررسی").performClick()
        rule.waitForIdle()
        rule.onRoot().captureRoboImage("build/outputs/roborazzi/$name.png")
    }

    @Test fun feedbackWrong() = checkedShot("step-feedback-wrong", wrong = true)
    @Test fun feedbackRight() = checkedShot("step-feedback-right", wrong = false)

    @Suppress("unused") private fun unused(c: AppContainer) = lessonSpec(c, c.builder.allLessons().first())
}
