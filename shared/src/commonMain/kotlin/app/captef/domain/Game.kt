package app.captef.domain

import app.captef.data.DayLog
import app.captef.data.LessonState
import app.captef.data.Progress
import app.captef.data.SkillStat
import kotlin.math.min

data class Achievement(val id: String, val emoji: String, val title: String, val desc: String, val earned: (Progress) -> Boolean)

data class SessionReward(val xp: Int, val stars: Int, val newAchievements: List<Achievement>, val streak: Int, val streakExtended: Boolean, val goalReached: Boolean)

/** XP, streak, quests and achievements. Pure functions over [Progress]. */
object Game {
    const val MAX_FREEZES = 2

    val achievements: List<Achievement> = listOf(
        Achievement("first", "🌱", "اولین قدم", "اولین جلسه را تمام کردی") { it.lessons.isNotEmpty() || it.xp > 0 },
        Achievement("streak3", "🔥", "سه روز پیاپی", "۳ روز پشت سر هم تمرین") { it.bestStreak >= 3 },
        Achievement("streak7", "🔥", "یک هفته‌ی کامل", "۷ روز پشت سر هم تمرین") { it.bestStreak >= 7 },
        Achievement("streak30", "🏆", "یک ماه بی‌وقفه", "۳۰ روز پشت سر هم تمرین") { it.bestStreak >= 30 },
        Achievement("streak100", "💎", "صد روز", "۱۰۰ روز پشت سر هم تمرین") { it.bestStreak >= 100 },
        Achievement("words50", "📗", "۵۰ واژه", "۵۰ واژه را شروع کردی") { p -> p.cards.keys.count { it.startsWith("v|") } >= 50 },
        Achievement("words300", "📘", "۳۰۰ واژه", "۳۰۰ واژه را شروع کردی") { p -> p.cards.keys.count { it.startsWith("v|") } >= 300 },
        Achievement("words1000", "📚", "هزار واژه", "۱۰۰۰ واژه را شروع کردی") { p -> p.cards.keys.count { it.startsWith("v|") } >= 1000 },
        Achievement("mature100", "🧠", "حافظه‌ی بلندمدت", "۱۰۰ کارت به فاصله‌ی سه‌هفته‌ای رسید") { p -> p.cards.values.count { Srs.isMature(it) } >= 100 },
        Achievement("xp1000", "⭐", "هزار امتیاز", "۱۰۰۰ XP جمع کردی") { it.xp >= 1000 },
        Achievement("xp10000", "🌟", "ده هزار امتیاز", "۱۰٬۰۰۰ XP جمع کردی") { it.xp >= 10000 },
        Achievement("perfect", "🎯", "بی‌نقص", "یک درس را سه‌ستاره تمام کردی") { p -> p.lessons.values.any { it.stars >= 3 } },
        Achievement("a1", "🥉", "پایان A1", "همه‌ی جمع‌بندی‌های سطح A1") { p -> levelDone(p, "a1", 14) },
        Achievement("a2", "🥈", "پایان A2", "همه‌ی جمع‌بندی‌های سطح A2") { p -> levelDone(p, "a2", 14) },
        Achievement("b1", "🥇", "پایان B1", "همه‌ی جمع‌بندی‌های سطح B1") { p -> levelDone(p, "b1", 14) },
        Achievement("b2", "🏅", "پایان B2", "همه‌ی جمع‌بندی‌های سطح B2") { p -> levelDone(p, "b2", 12) },
        Achievement("tef1", "📝", "اولین شبیه‌ساز", "اولین تمرین آزمونی TEF") { it.tef.isNotEmpty() },
        Achievement("tef10", "🎓", "ده شبیه‌ساز", "۱۰ تمرین آزمونی TEF") { it.tef.size >= 10 },
    )

    private fun levelDone(p: Progress, prefix: String, units: Int): Boolean =
        p.lessons.count { (k, v) -> k.startsWith("$prefix-") && k.endsWith("/check") && v.times > 0 } >= units

    fun starsFor(accuracy: Int): Int = when {
        accuracy >= 95 -> 3
        accuracy >= 80 -> 2
        else -> 1
    }

    fun xpFor(r: SessionResult): Int {
        if (!r.completed) return min(10, r.correct)
        val base = 10 + min(25, r.correct)
        val bonus = if (r.total >= 5 && r.accuracy == 100) 5 else 0
        return base + bonus
    }

    /** Streak after being active on [today], spending freezes for missed days when possible. */
    fun streakAfter(p: Progress, today: Long): Triple<Int, Int, Boolean> {
        if (p.lastActiveDay == today) return Triple(p.streak, p.freezes, false)
        val missed = (today - p.lastActiveDay - 1).toInt()
        return when {
            p.lastActiveDay == 0L || p.streak == 0 -> Triple(1, p.freezes, true)
            missed <= 0 -> Triple(p.streak + 1, p.freezes, true)
            missed <= p.freezes -> Triple(p.streak + 1, p.freezes - missed, true)
            else -> Triple(1, p.freezes, true)
        }
    }

    /** The streak to display: an unprotected gap already shows as broken before the next session. */
    fun currentStreak(p: Progress, today: Long): Int {
        if (p.lastActiveDay >= today) return p.streak
        val missed = (today - p.lastActiveDay - 1).toInt()
        return if (missed <= p.freezes) p.streak else 0
    }

    fun todayLog(p: Progress, today: Long): DayLog = p.days[today] ?: DayLog(today)

    /** Applies a finished (or abandoned) session: cards, XP, streak, lesson stars, skills, quests. */
    fun apply(p: Progress, r: SessionResult, today: Long): Pair<Progress, SessionReward> {
        // 1. cards: one review per card per session, graded by the worst attempt
        val cards = p.cards.toMutableMap()
        r.answers.filter { it.cardId != null }.groupBy { it.cardId!! }.forEach { (id, list) ->
            val grade = when {
                list.any { it.verdict == Verdict.WRONG } -> Grade.AGAIN
                list.any { it.verdict != Verdict.CORRECT } -> Grade.HARD
                else -> Grade.GOOD
            }
            val card = cards[id] ?: Card(id)
            // A card reviewed early (before it is due) keeps its schedule unless it failed.
            cards[id] = if (card.reps > 0 && card.due > today && grade != Grade.AGAIN) card else Srs.review(card, grade, today)
        }
        // 2. skills
        val skills = p.skills.toMutableMap()
        r.answers.groupBy { it.skill.key }.forEach { (k, list) ->
            val s = skills[k] ?: SkillStat()
            skills[k] = SkillStat(s.correct + list.count { it.verdict != Verdict.WRONG }, s.total + list.size)
        }
        // 3. xp, day log, quests
        val xp = xpFor(r)
        val log = todayLog(p, today)
        val quest = when (r.kind) {
            SessionKind.REVIEW -> "review"
            SessionKind.LESSON -> "lesson"
            else -> "practice"
        }
        val newLog = log.copy(xp = log.xp + xp, seconds = log.seconds + r.seconds,
            sessions = log.sessions + if (r.completed) 1 else 0,
            correct = log.correct + r.correct, total = log.total + r.total,
            quests = if (r.completed) log.quests + quest else log.quests)
        val days = (p.days + (today to newLog)).let { d -> if (d.size > 400) d.entries.sortedBy { it.key }.drop(d.size - 400).associate { it.key to it.value } else d }
        // 4. streak
        var streak = p.streak
        var freezes = p.freezes
        var extended = false
        var last = p.lastActiveDay
        if (r.completed) {
            val (s, f, e) = streakAfter(p, today)
            streak = s; freezes = f; extended = e; last = today
            if (extended && streak % 7 == 0) freezes = min(MAX_FREEZES, freezes + 1)
        }
        // 5. lesson state
        val lessons = p.lessons.toMutableMap()
        var stars = 0
        if (r.completed && r.lessonId != null) {
            stars = starsFor(r.accuracy)
            val old = lessons[r.lessonId] ?: LessonState()
            lessons[r.lessonId] = LessonState(maxOf(old.stars, stars), maxOf(old.best, r.accuracy), old.times + 1, today)
        }
        var np = p.copy(cards = cards, skills = skills, xp = p.xp + xp, days = days, streak = streak,
            bestStreak = maxOf(p.bestStreak, streak), freezes = freezes, lastActiveDay = last, lessons = lessons)
        val fresh = achievements.filter { it.id !in np.achievements && it.earned(np) }
        np = np.copy(achievements = np.achievements + fresh.map { it.id })
        val goal = p.settings.dailyGoalXp
        val reached = log.xp < goal && newLog.xp >= goal
        return np to SessionReward(xp, stars, fresh, streak, extended, reached)
    }

    // ---------- where the learner stands ----------

    data class Standing(val level: String, val nclc: String, val fraction: Float, val label: String)

    /**
     * Rough position on the road to NCLC 7, from completed lessons. Each CEFR level is one
     * quarter of the road; it is an orientation aid, not a score prediction.
     */
    fun standing(p: Progress, lessonsByLevel: Map<String, List<LessonRef>>): Standing {
        val order = listOf("A1", "A2", "B1", "B2")
        var done = 0f
        var current = "A1"
        var found = false
        for (lv in order) {
            val ls = lessonsByLevel[lv].orEmpty()
            val f = if (ls.isEmpty()) 0f else ls.count { (p.lessons[it.id]?.times ?: 0) > 0 }.toFloat() / ls.size
            done += f
            if (!found && f < 1f) { current = lv; found = true }
        }
        if (!found) current = "B2"
        val fraction = done / order.size
        val (nclc, label) = when {
            fraction < 0.05f -> "—" to "شروع مسیر"
            fraction < 0.25f -> "۱–۲" to "مبتدی (A1)"
            fraction < 0.5f -> "۳–۴" to "پایه (A2)"
            fraction < 0.75f -> "۵–۶" to "متوسط (B1)"
            fraction < 1f -> "۶–۷" to "پیشرفته (B2)"
            else -> "۷+" to "آماده‌ی آزمون"
        }
        return Standing(current, nclc, fraction, label)
    }
}
