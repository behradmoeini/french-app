package app.captef.data

import app.captef.domain.Card
import kotlinx.serialization.Serializable

@Serializable
data class DayLog(
    val day: Long,
    val xp: Int = 0,
    val seconds: Int = 0,
    val sessions: Int = 0,
    val correct: Int = 0,
    val total: Int = 0,
    /** Daily quests done today: "review", "lesson", "practice". */
    val quests: Set<String> = emptySet(),
)

@Serializable
data class SkillStat(val correct: Int = 0, val total: Int = 0)

@Serializable
data class LessonState(val stars: Int = 0, val best: Int = 0, val times: Int = 0, val day: Long = 0)

@Serializable
data class TefAttempt(
    val day: Long,
    val kind: String,
    val correct: Int = 0,
    val total: Int = 0,
    /** Correct / total per CEFR level of the items, e.g. "B2" → "7/12". */
    val byLevel: Map<String, String> = emptyMap(),
    val note: String = "",
)

@Serializable
data class Settings(
    val onboarded: Boolean = false,
    /** Interface and explanation language: "fa", "en" or "zh". Empty until the learner picks one. */
    val lang: String = "",
    val name: String = "",
    val dailyGoalXp: Int = 50,
    val ttsRate: Float = 0.9f,
    /** "fr-FR" or "fr-CA". */
    val accent: String = "fr-FR",
    /** Text AI: "gemini", "openrouter", "claude" or "openai". */
    val aiProvider: String = "openrouter",
    /** Claude model id, used when aiProvider is "claude". */
    val aiModel: String = "claude-opus-5-5",
    /** OpenRouter model for text. Older versions kept a paid default under "model"; that key is now ignored. */
    val orModel: String = "google/gemma-4-31b-it:free",
    /** OpenRouter model that listens to recordings; empty picks a free audio model automatically. */
    val audioModel: String = "",
    /** Gemini model; empty uses the first free audio-capable model in AiClient.GEMINI_MODELS. */
    val geminiModel: String = "",
    /** Who listens to recordings: "" = automatic (free first), or "gemini", "openrouter", "openai". */
    val audioProvider: String = "",
    val openaiModel: String = "",
    val openaiAudioModel: String = "",
    val reminders: Boolean = true,
    val showEnglish: Boolean = true,
    val autoPlayAudio: Boolean = true,
    val examDate: Long = 0,
)

@Serializable
data class Progress(
    val cards: Map<String, Card> = emptyMap(),
    val lessons: Map<String, LessonState> = emptyMap(),
    val days: Map<Long, DayLog> = emptyMap(),
    val xp: Int = 0,
    val streak: Int = 0,
    val bestStreak: Int = 0,
    val lastActiveDay: Long = 0,
    val freezes: Int = 2,
    val skills: Map<String, SkillStat> = emptyMap(),
    val achievements: Set<String> = emptySet(),
    val tef: List<TefAttempt> = emptyList(),
    val bestMatchScore: Int = 0,
    val settings: Settings = Settings(),
)
