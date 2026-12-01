package app.captef.domain

import app.captef.data.Progress

/** One local notification: [inSeconds] from now, with its text. */
data class PlannedReminder(val inSeconds: Long, val text: String)

/**
 * Reminders for the next three days, for platforms that cannot check the day's progress when a
 * reminder is due (iOS): today's are skipped once the daily goal is reached.
 */
object ReminderPlan {
    /** Local times of day, in minutes after midnight. */
    private val SLOTS = listOf(13 * 60, 19 * 60 + 30)

    fun plan(p: Progress, nowMs: Long, offsetMs: Long, dueCards: Int): List<PlannedReminder> {
        if (!p.settings.reminders || !p.settings.onboarded) return emptyList()
        val today = TextUtil.today(nowMs, offsetMs)
        val midnightUtc = today * 86_400_000L - offsetMs
        val goalMet = Game.todayLog(p, today).xp >= p.settings.dailyGoalXp
        val streak = Game.currentStreak(p, today)
        val out = ArrayList<PlannedReminder>()
        for (day in 0..2) {
            if (day == 0 && goalMet) continue
            for (minute in SLOTS) {
                val at = midnightUtc + day * 86_400_000L + minute * 60_000L
                if (at <= nowMs + 60_000L) continue
                val text = when {
                    day == 0 && streak > 0 -> "زنجیره‌ی $streak روزه‌ات منتظر است؛ فقط ۵ دقیقه!"
                    day == 0 && dueCards > 0 -> "$dueCards کارت آماده‌ی مرور است. ۵ دقیقه وقت داری؟"
                    else -> "یک درس کوتاه فرانسه؟ ۵ دقیقه کافی است."
                }
                out += PlannedReminder((at - nowMs) / 1000, text)
            }
        }
        return out
    }
}

/** Percent-encodes everything except unreserved characters (RFC 3986), for URLs inside URLs. */
fun urlEncode(s: String): String = buildString {
    for (b in s.encodeToByteArray()) {
        val c = (b.toInt() and 0xff)
        val ch = c.toChar()
        if (ch.isLetterOrDigit() && c < 128 || ch in "-._~") append(ch)
        else append('%').append("0123456789ABCDEF"[c shr 4]).append("0123456789ABCDEF"[c and 15])
    }
}
