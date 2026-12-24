package app.captef

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.captef.data.ContentRepo
import app.captef.data.ProgressStore
import app.captef.i18n.AppLang
import app.captef.i18n.I18n
import app.captef.ui.WhatsNewDialog
import app.captef.ui.Root
import app.captef.ui.theme.CapTefTheme
import app.captef.update.RELEASE_NOTES
import app.captef.update.WhatsNew
import app.captef.update.WhatsNew.Start
import com.github.takahirom.roborazzi.captureRoboImage
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import org.junit.Assert.*
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w360dp-h640dp-xhdpi", application = android.app.Application::class)
class WhatsNewTest {
    @get:Rule val rule = createComposeRule()

    private fun dir() = File(System.getProperty("java.io.tmpdir"), "captef-new-" + System.nanoTime()).apply { mkdirs() }

    @Test fun decides() {
        assertEquals("new install", Start.RECORD, WhatsNew.decide(null, "1.0.35 (35)", usedBefore = false, updatedInstall = false))
        assertEquals("updated by the store before it was ever opened", Start.RECORD, WhatsNew.decide(null, "1.0.35 (35)", usedBefore = false, updatedInstall = true))
        assertEquals("backup restored on a new phone", Start.RECORD, WhatsNew.decide(null, "1.0.35 (35)", usedBefore = true, updatedInstall = false))
        assertEquals("from a build without this feature, Android", Start.SHOW, WhatsNew.decide(null, "1.0.35 (35)", usedBefore = true, updatedInstall = true))
        assertEquals("from a build without this feature, iOS", Start.SHOW, WhatsNew.decide(null, "1.0.35 (35)", usedBefore = true, updatedInstall = null))
        assertEquals("opened again", Start.NOTHING, WhatsNew.decide("1.0.35 (35)", "1.0.35 (35)", usedBefore = true, updatedInstall = true))
        assertEquals("next update", Start.SHOW, WhatsNew.decide("1.0.35 (35)", "1.0.36 (36)", usedBefore = true, updatedInstall = true))
        assertEquals("only the build number changed", Start.SHOW, WhatsNew.decide("1.2 (102)", "1.2 (103)", usedBefore = true, updatedInstall = true))
    }

    @Test fun showsOncePerUpdate() {
        val f = File(dir(), "private/seen").absolutePath.toPath()
        assertFalse(WhatsNew(f, "1", usedBefore = false, updatedInstall = false).pending)
        assertFalse(WhatsNew(f, "1", usedBefore = true, updatedInstall = false).pending)
        val updated = WhatsNew(f, "2", usedBefore = true, updatedInstall = true)
        assertTrue(updated.pending)
        assertTrue("not closed yet: still there at the next start", WhatsNew(f, "2", usedBefore = true, updatedInstall = true).pending)
        updated.close()
        assertFalse(updated.pending)
        assertFalse(WhatsNew(f, "2", usedBefore = true, updatedInstall = true).pending)
    }

    @Test fun linesFromTheFile() {
        val file = File("../release-notes.md").readText()
        assertEquals("the built-in lines are the repository's", file.trim(), RELEASE_NOTES)
        assertEquals(file.trim().lines().map { it.removePrefix("- ") }, WhatsNew.lines(RELEASE_NOTES))
        assertEquals(listOf("One", "Two \"x\" \$5"), WhatsNew.lines("- One\r\n\r\n* Two \"x\" \$5\r\n"))
        assertEquals(1, WhatsNew.lines("").size)
        assertEquals(WhatsNew.MAX_LINES, WhatsNew.lines((1..9).joinToString("\n") { "- $it" }).size)
    }

    @Test fun dialogInEveryLanguage() {
        val lang = androidx.compose.runtime.mutableStateOf(AppLang.FA)
        rule.setContent { I18n.lang = lang.value; CapTefTheme(dark = false) { WhatsNewDialog(WhatsNew.lines(RELEASE_NOTES)) {} } }
        for (l in AppLang.entries) {
            lang.value = l
            rule.waitForIdle()
            rule.onNode(isDialog()).captureRoboImage("build/outputs/roborazzi/whats-new-${l.code}.png")
        }
        I18n.lang = AppLang.FA
    }

    /** The whole app after an update from a build without this feature: the list appears over home, and OK closes it for good. */
    @Test fun appShowsItAfterAnUpdate() {
        val dir = dir()
        val store = ProgressStore(File(dir, "p.json").absolutePath.toPath(), null)
        store.update { it.copy(settings = it.settings.copy(onboarded = true, lang = "en")) }
        fun app() = AppContainer(TestPlatform(dir.absolutePath), ContentRepo { File("../shared/src/commonMain/composeResources/files", it).readText() }
            .also { runBlocking { it.load(AppLang.EN.contentDir) } }, store, app.captef.ai.KeyStore(File(dir, "keys").absolutePath.toPath()), AppContainer.httpClient())
        val c = app()
        assertTrue(c.whatsNew.pending)
        rule.setContent { CapTefTheme(dark = false) { CompositionLocalProvider(LocalApp provides c) { Root() } } }
        rule.waitForIdle()
        rule.onNodeWithText("The app was updated").assertExists()
        rule.onNodeWithText("OK").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("The app was updated").assertDoesNotExist()
        assertFalse(app().whatsNew.pending)
        I18n.lang = AppLang.FA
    }
}
