package app.captef.domain

import app.captef.data.Dialogue
import app.captef.data.DialogueLine
import app.captef.data.GrammarPoint
import app.captef.data.PronTip
import app.captef.data.Reading
import app.captef.data.SpeakingTask
import app.captef.data.Tri
import app.captef.data.Vocab
import app.captef.data.WritingTask
import app.captef.i18n.tr

enum class Skill(val key: String, private val faName: String, private val enName: String, private val zhName: String, val emoji: String) {
    VOCAB("vocab", "واژگان", "Vocabulary", "词汇", "🔤"),
    GRAMMAR("grammar", "دستور زبان", "Grammar", "语法", "🧩"),
    CO("co", "شنیداری", "Listening", "听力", "🎧"),
    CE("ce", "خواندن", "Reading", "阅读", "📖"),
    EE("ee", "نوشتن", "Writing", "写作", "✍️"),
    EO("eo", "گفتاری", "Speaking", "口语", "🗣️");

    /** Display name in the interface language. */
    val fa: String get() = tr(faName, enName, zhName)
}

/** A document a question refers to: shown (text) or playable (audio) above the question. */
sealed interface Ctx
data class AudioCtx(val title: String, val lines: List<DialogueLine>) : Ctx
data class TextCtx(val title: String, val text: String, val fa: String = "") : Ctx

sealed interface Step

/** A step with a right and a wrong answer. */
sealed interface Graded : Step {
    val cardId: String?
    val skill: Skill
    val why: String
}

data class TeachWord(val v: Vocab) : Step
data class TeachPhrase(val p: Tri) : Step
data class TeachGrammar(val g: GrammarPoint) : Step

/** One part of a grammar lesson, read before any exercise of the unit. */
sealed interface LessonPart {
    data class Section(val text: String) : LessonPart
    data object Table : LessonPart
    data class Examples(val items: List<app.captef.data.Tri>) : LessonPart
    data object Mistakes : LessonPart
}

/** A page of the grammar lesson: [part] of point [g], page [page] of [pages] within that point. */
data class LessonPage(val g: GrammarPoint, val part: LessonPart, val page: Int, val pages: Int) : Step

/** The short reminder of a grammar point that opens its practice session. */
data class LessonRecap(val g: GrammarPoint) : Step
data class TeachPron(val p: PronTip) : Step
data class TeachDialogue(val d: Dialogue, val reveal: Boolean) : Step
data class TeachReading(val r: Reading) : Step
data class InfoCard(val emoji: String, val title: String, val body: String, val bullets: List<String> = emptyList()) : Step

data class Choice(
    override val cardId: String?,
    override val skill: Skill,
    val instruction: String,
    val prompt: String,
    val options: List<String>,
    val correct: Int,
    override val why: String = "",
    /** French text spoken when the step opens (and on tap). */
    val audio: String? = null,
    /** Hide [prompt] until the learner has answered (pure listening). */
    val audioOnly: Boolean = false,
    val hint: String = "",
    val ctx: Ctx? = null,
    /** Shown after answering, e.g. the completed sentence. */
    val reveal: String = "",
) : Graded

data class Build(
    override val cardId: String?,
    override val skill: Skill,
    val instruction: String,
    val prompt: String,
    val solution: List<String>,
    val bank: List<String>,
    override val why: String = "",
    val audio: String? = null,
    val sentence: String = "",
    val fa: String = "",
) : Graded

data class TypeIn(
    override val cardId: String?,
    override val skill: Skill,
    val instruction: String,
    val prompt: String,
    val accepted: List<String>,
    override val why: String = "",
    val audio: String? = null,
    val audioOnly: Boolean = false,
    val hint: String = "",
    val fa: String = "",
) : Graded

data class Match(
    val pairs: List<Pair<String, String>>,
    override val cardId: String? = null,
    override val skill: Skill = Skill.VOCAB,
    override val why: String = "",
) : Graded

data class Say(
    override val cardId: String?,
    val target: String,
    val fa: String,
    override val skill: Skill = Skill.EO,
    override val why: String = "",
) : Graded

data class WriteTask(val task: WritingTask, val level: String) : Step
data class SpeakTask(val task: SpeakingTask, val level: String) : Step

enum class LessonKind(private val faName: String, private val enName: String, private val zhName: String, val emoji: String) {
    LEARN("درس", "Lesson", "课程", "📖"),
    VOCAB("واژه‌ها", "Words", "单词", "🔤"),
    PHRASES("جمله‌های کاربردی", "Useful phrases", "常用句子", "💬"),
    GRAMMAR("تمرین دستور", "Grammar practice", "语法练习", "🧩"),
    LISTENING("شنیداری", "Listening", "听力", "🎧"),
    READING("خواندن", "Reading", "阅读", "📖"),
    PRODUCTION("گفتن و نوشتن", "Speaking & writing", "口语与写作", "🗣️"),
    CHECKPOINT("جمع‌بندی درس", "Unit review", "单元复习", "🏁");

    /** Display name in the interface language. */
    val fa: String get() = tr(faName, enName, zhName)
}

data class LessonRef(
    val id: String,
    val unitId: String,
    val kind: LessonKind,
    /** Zero-based index among lessons of the same kind in the unit. */
    val index: Int,
    val title: String,
)

enum class SessionKind { LESSON, REVIEW, LISTENING, SPEAKING, TEF, AI }

data class Answer(val cardId: String?, val skill: Skill, val verdict: Verdict)

data class SessionResult(
    val kind: SessionKind,
    val lessonId: String?,
    val answers: List<Answer>,
    val seconds: Int,
    val completed: Boolean,
) {
    /** First attempt per graded step only. */
    val total: Int get() = answers.size
    val correct: Int get() = answers.count { it.verdict != Verdict.WRONG }
    val accuracy: Int get() = if (total == 0) 100 else correct * 100 / total
}
