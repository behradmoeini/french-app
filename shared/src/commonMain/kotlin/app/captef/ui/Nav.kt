package app.captef.ui

import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.staticCompositionLocalOf
import app.captef.AppContainer
import app.captef.data.TefSpeakingPrompt
import app.captef.data.TefWritingPrompt
import app.captef.domain.LessonRef
import app.captef.domain.SessionKind
import app.captef.domain.TextUtil
import app.captef.i18n.tr
import app.captef.ui.session.SessionSpec

private var stampCounter = 0L

/** A unique value per opened session, so that reopening the same lesson starts it afresh. */
fun nextStamp(): Long = ++stampCounter

sealed interface Screen {
    data object Main : Screen
    data class UnitDetail(val unitId: String) : Screen
    data class Session(val spec: SessionSpec, val stamp: Long = nextStamp()) : Screen
    data object Settings : Screen
    data object Resources : Screen
    data object MatchGame : Screen
    data object AiChat : Screen
    data object TefGuide : Screen
    data object TefScores : Screen
    data class TefExam(val listening: Boolean, val full: Boolean, val kind: String? = null) : Screen
    data class TefWritingList(val section: String) : Screen
    data class TefWriting(val prompt: TefWritingPrompt) : Screen
    data class TefSpeakingList(val section: String) : Screen
    data class TefSpeaking(val prompt: TefSpeakingPrompt) : Screen
}

@Stable
class Nav {
    val stack = mutableStateListOf<Screen>(Screen.Main)
    val current: Screen get() = stack.last()
    fun push(s: Screen) { stack.add(s) }
    fun pop() { if (stack.size > 1) stack.removeAt(stack.lastIndex) }
    fun replace(s: Screen) { if (stack.size > 1) stack.removeAt(stack.lastIndex); stack.add(s) }
}

val LocalNav = staticCompositionLocalOf<Nav> { error("Nav not provided") }

fun lessonSpec(app: AppContainer, lesson: LessonRef): SessionSpec {
    val unit = app.content.unit(lesson.unitId)
    val steps = app.builder.build(lesson, app.store.value, TextUtil.today())
    return SessionSpec(SessionKind.LESSON, "${unit?.title?.fa.orEmpty()} · ${lesson.title}", steps, lesson.id)
}

fun reviewSpec(app: AppContainer): SessionSpec =
    SessionSpec(SessionKind.REVIEW, tr("مرور", "Review", "复习"), app.builder.review(app.store.value, TextUtil.today()))
