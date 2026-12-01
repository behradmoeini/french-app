package app.captef.data

import kotlinx.serialization.Serializable

/** A French string with its Persian (and optionally English) gloss. */
@Serializable
data class Tri(val fr: String, val fa: String = "", val en: String = "")

@Serializable
data class Title(val fr: String = "", val fa: String = "", val en: String = "")

// ---------- Course index ----------

@Serializable
data class CourseIndex(val version: Int = 1, val levels: List<LevelInfo> = emptyList())

@Serializable
data class LevelInfo(
    val id: String,
    val title: String,
    val subtitle: String = "",
    val nclc: String = "",
    val units: List<UnitRef> = emptyList(),
)

@Serializable
data class UnitRef(
    val id: String,
    val emoji: String = "📘",
    val title: Title,
)

// ---------- Unit ----------

@Serializable
data class UnitContent(
    val id: String,
    val level: String,
    val order: Int = 0,
    val emoji: String = "📘",
    val title: Title,
    val goals: List<String> = emptyList(),
    val vocab: List<Vocab> = emptyList(),
    val phrases: List<Tri> = emptyList(),
    val grammar: List<GrammarPoint> = emptyList(),
    val dialogue: Dialogue? = null,
    val reading: Reading? = null,
    val pron: PronTip? = null,
    val writing: WritingTask? = null,
    val speaking: SpeakingTask? = null,
    val tefTip: String? = null,
)

@Serializable
data class Vocab(
    val fr: String,
    val fa: String,
    val en: String = "",
    val pos: String = "",
    val g: String? = null,
    val ex: Tri? = null,
    val note: String? = null,
)

@Serializable
data class GrammarPoint(
    val title: Title,
    val explain: String,
    val table: List<List<String>> = emptyList(),
    val examples: List<Tri> = emptyList(),
    val drills: List<Drill> = emptyList(),
    val mistakes: List<Mistake> = emptyList(),
)

/** A classic error and its correction, shown at the end of a grammar lesson. */
@Serializable
data class Mistake(val wrong: String, val right: String, val why: String = "")

/**
 * type = "cloze": [fr] has one "___", [answer] fills it, [options] are the choices.
 * type = "choice": [q] is the question, [options] + numeric [answerIndex].
 * type = "order": [fr] is the sentence to rebuild, [fa] its translation.
 */
@Serializable
data class Drill(
    val type: String,
    val fr: String = "",
    val fa: String = "",
    val q: String = "",
    val options: List<String> = emptyList(),
    val answer: kotlinx.serialization.json.JsonPrimitive? = null,
    val why: String = "",
) {
    val answerText: String get() = answer?.content.orEmpty()
    val answerIndex: Int get() = answer?.content?.toIntOrNull() ?: -1
}

@Serializable
data class Question(
    val q: String,
    val options: List<String>,
    val answer: Int,
    val why: String = "",
)

@Serializable
data class DialogueLine(val s: String = "A", val name: String = "", val fr: String, val fa: String = "")

@Serializable
data class Dialogue(
    val title: Title,
    val context: String = "",
    val lines: List<DialogueLine>,
    val questions: List<Question> = emptyList(),
)

@Serializable
data class Reading(
    val title: Title,
    val kind: String = "",
    val fr: String,
    val fa: String = "",
    val questions: List<Question> = emptyList(),
)

@Serializable
data class PronTip(val title: String, val explain: String, val examples: List<Tri> = emptyList())

@Serializable
data class WritingTask(
    val prompt: String,
    val minWords: Int = 20,
    val model: String = "",
    val checklist: List<String> = emptyList(),
)

@Serializable
data class SpeakingTask(
    val prompt: String,
    val model: String = "",
    val hints: List<String> = emptyList(),
)

// ---------- TEF bank ----------

@Serializable
data class TefGuide(val sections: List<TefGuideSection> = emptyList(), val scoreTable: List<ScoreRow> = emptyList())

@Serializable
data class TefGuideSection(
    val id: String,
    val emoji: String = "",
    val title: String,
    val facts: List<String> = emptyList(),
    val body: String = "",
    val tips: List<String> = emptyList(),
)

/** One NCLC/CLB row: minimum TEF Canada score per skill for that level. */
@Serializable
data class ScoreRow(val nclc: Int, val co: Int, val ce: Int, val ee: Int, val eo: Int)

/** Reading (CE) or listening (CO) exam-style item: a document plus one or more questions. */
@Serializable
data class TefItem(
    val id: String,
    val level: String = "B1",
    val kind: String = "",
    val title: String = "",
    /** CE: the document text. CO: unused. */
    val text: String = "",
    /** CO: the script, read by TTS. */
    val script: List<DialogueLine> = emptyList(),
    val questions: List<Question> = emptyList(),
)

@Serializable
data class TefBank(val items: List<TefItem> = emptyList())

@Serializable
data class TefWritingPrompt(
    val id: String,
    val section: String,
    val title: String = "",
    val prompt: String,
    val fa: String = "",
    val minWords: Int,
    val minutes: Int,
    val model: String = "",
    val plan: List<String> = emptyList(),
    val useful: List<Tri> = emptyList(),
)

@Serializable
data class TefWritingBank(val prompts: List<TefWritingPrompt> = emptyList())

@Serializable
data class TefSpeakingPrompt(
    val id: String,
    val section: String,
    val title: String = "",
    /** The ad / document the candidate sees. */
    val document: String,
    /** The instruction (consigne). */
    val prompt: String,
    val fa: String = "",
    val minutes: Int,
    /** Section A: model questions. Section B: model arguments. */
    val model: List<String> = emptyList(),
    /** Section B: objections the "friend" is likely to raise. */
    val objections: List<String> = emptyList(),
    val useful: List<Tri> = emptyList(),
)

@Serializable
data class TefSpeakingBank(val prompts: List<TefSpeakingPrompt> = emptyList())

// ---------- External resources ----------

@Serializable
data class ResourceLink(
    val title: String,
    val url: String,
    val desc: String = "",
    val level: String = "",
    val skill: String = "",
)

@Serializable
data class ResourceGroup(val title: String, val emoji: String = "", val items: List<ResourceLink> = emptyList())

@Serializable
data class ResourceIndex(val groups: List<ResourceGroup> = emptyList())
