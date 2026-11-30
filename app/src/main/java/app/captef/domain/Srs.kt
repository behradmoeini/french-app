package app.captef.domain

import kotlinx.serialization.Serializable
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * One scheduled item (a word, a phrase or a grammar drill).
 * [due] and [last] are local epoch days. [stage] is the rung on the recognition → recall
 * ladder (0 = multiple choice … 4 = typed / spoken production).
 */
@Serializable
data class Card(
    val id: String,
    val due: Long = 0,
    val ivl: Int = 0,
    val ease: Float = 2.5f,
    val reps: Int = 0,
    val lapses: Int = 0,
    val stage: Int = 0,
    val last: Long = 0,
)

enum class Grade { AGAIN, HARD, GOOD, EASY }

/** SM-2 style scheduler with a short learning ramp (1 day, 3 days, then interval × ease). */
object Srs {
    const val MAX_STAGE = 4
    private const val MIN_EASE = 1.3f
    private const val MAX_EASE = 3.0f
    private const val MAX_INTERVAL = 365

    fun review(card: Card, grade: Grade, today: Long): Card {
        var ease = card.ease
        val ivl: Int
        var reps = card.reps
        var lapses = card.lapses
        var stage = card.stage
        when (grade) {
            Grade.AGAIN -> {
                ease = max(MIN_EASE, ease - 0.2f)
                ivl = 1
                if (card.reps > 0) lapses += 1
                reps = 0
                stage = max(0, stage - 2)
            }
            Grade.HARD -> {
                ease = max(MIN_EASE, ease - 0.15f)
                ivl = when (card.reps) {
                    0 -> 1
                    1 -> 2
                    else -> max(card.ivl + 1, (card.ivl * 1.2f).roundToInt())
                }
                reps += 1
            }
            Grade.GOOD -> {
                ivl = when (card.reps) {
                    0 -> 1
                    1 -> 3
                    else -> max(card.ivl + 1, (card.ivl * ease).roundToInt())
                }
                reps += 1
                stage = min(MAX_STAGE, stage + 1)
            }
            Grade.EASY -> {
                ease = min(MAX_EASE, ease + 0.15f)
                ivl = when (card.reps) {
                    0 -> 3
                    1 -> 6
                    else -> max(card.ivl + 2, (card.ivl * ease * 1.3f).roundToInt())
                }
                reps += 1
                stage = min(MAX_STAGE, stage + 1)
            }
        }
        val capped = min(MAX_INTERVAL, ivl)
        return card.copy(due = today + capped, ivl = capped, ease = ease, reps = reps,
            lapses = lapses, stage = stage, last = today)
    }

    fun isDue(card: Card, today: Long) = card.due <= today

    /** 0..4 strength shown to the learner. */
    fun strength(card: Card): Int = when {
        card.reps == 0 -> 0
        card.ivl < 3 -> 1
        card.ivl < 10 -> 2
        card.ivl < 30 -> 3
        else -> 4
    }

    /** A card counts as "known" once it has survived to an interval of three weeks. */
    fun isMature(card: Card) = card.ivl >= 21
}
