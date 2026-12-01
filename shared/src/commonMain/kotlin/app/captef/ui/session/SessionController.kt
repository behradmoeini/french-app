package app.captef.ui.session

import app.captef.nowMillis

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.setValue
import app.captef.domain.Answer
import app.captef.domain.Graded
import app.captef.domain.Match
import app.captef.domain.Say
import app.captef.domain.SessionKind
import app.captef.domain.SessionResult
import app.captef.domain.Step
import app.captef.domain.Verdict

data class SessionSpec(
    val kind: SessionKind,
    val title: String,
    val steps: List<Step>,
    val lessonId: String? = null,
)

/** Walks through the steps of one session; a wrong answer comes back once at the end. */
class SessionController(val spec: SessionSpec, private val now: () -> Long = ::nowMillis) {
    val steps = mutableStateListOf<Step>().apply { addAll(spec.steps) }
    var index by mutableIntStateOf(0)
        private set
    var combo by mutableIntStateOf(0)
        private set
    private val answers = ArrayList<Answer>()
    private val retries = HashSet<Int>()
    private val startMs = now()

    val current: Step? get() = steps.getOrNull(index)
    val done: Boolean get() = index >= steps.size
    val progress: Float get() = if (steps.isEmpty()) 1f else index.toFloat() / steps.size

    fun record(step: Graded, verdict: Verdict) {
        val isRetry = index in retries
        if (!isRetry) answers += Answer(step.cardId, step.skill, verdict)
        if (verdict == Verdict.WRONG) {
            combo = 0
            if (!isRetry && step !is Match && step !is Say) {
                steps.add(step)
                retries += steps.lastIndex
            }
        } else combo += 1
    }

    fun next() { index += 1 }

    /** Back is offered only towards reading cards; an exercise already answered is not reopened. */
    val canGoBack: Boolean get() = index > 0 && steps.getOrNull(index - 1).let { it != null && it !is Graded }

    fun back() { if (canGoBack) index -= 1 }

    fun result(completed: Boolean) = SessionResult(spec.kind, spec.lessonId, answers.toList(),
        ((now() - startMs) / 1000).toInt().coerceIn(0, 3600), completed)
}
