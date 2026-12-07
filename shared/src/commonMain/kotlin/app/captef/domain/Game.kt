package app.captef.domain

import app.captef.data.DayLog
import app.captef.data.LessonState
import app.captef.data.Progress
import app.captef.data.SkillStat
import app.captef.i18n.localDigits
import app.captef.i18n.tr
import kotlin.math.min

data class Achievement(val id: String, val emoji: String, val title: String, val desc: String, val earned: (Progress) -> Boolean)

data class SessionReward(val xp: Int, val stars: Int, val newAchievements: List<Achievement>, val streak: Int, val streakExtended: Boolean, val goalReached: Boolean)

/** XP, streak, quests and achievements. Pure functions over [Progress]. */
object Game {
    const val MAX_FREEZES = 2

    /** Built on each read so titles follow the interface language. */
    val achievements: List<Achievement> get() = listOf(
        Achievement("first", "🌱", tr("اولین قدم", "First step", "第一步"), tr("اولین جلسه را تمام کردی", "You finished your first session", "完成了第一次学习")) { it.lessons.isNotEmpty() || it.xp > 0 },
        Achievement("streak3", "🔥", tr("سه روز پیاپی", "Three days in a row", "连续三天"), tr("۳ روز پشت سر هم تمرین", "Practised 3 days in a row", "连续练习 3 天")) { it.bestStreak >= 3 },
        Achievement("streak7", "🔥", tr("یک هفته‌ی کامل", "A full week", "整整一周"), tr("۷ روز پشت سر هم تمرین", "Practised 7 days in a row", "连续练习 7 天")) { it.bestStreak >= 7 },
        Achievement("streak30", "🏆", tr("یک ماه بی‌وقفه", "A month non-stop", "坚持一个月"), tr("۳۰ روز پشت سر هم تمرین", "Practised 30 days in a row", "连续练习 30 天")) { it.bestStreak >= 30 },
        Achievement("streak100", "💎", tr("صد روز", "100 days", "一百天"), tr("۱۰۰ روز پشت سر هم تمرین", "Practised 100 days in a row", "连续练习 100 天")) { it.bestStreak >= 100 },
        Achievement("words50", "📗", tr("۵۰ واژه", "50 words", "50 个单词"), tr("۵۰ واژه را شروع کردی", "You started 50 words", "已开始学习 50 个单词")) { p -> p.cards.keys.count { it.startsWith("v|") } >= 50 },
        Achievement("words300", "📘", tr("۳۰۰ واژه", "300 words", "300 个单词"), tr("۳۰۰ واژه را شروع کردی", "You started 300 words", "已开始学习 300 个单词")) { p -> p.cards.keys.count { it.startsWith("v|") } >= 300 },
        Achievement("words1000", "📚", tr("هزار واژه", "1,000 words", "1000 个单词"), tr("۱۰۰۰ واژه را شروع کردی", "You started 1,000 words", "已开始学习 1000 个单词")) { p -> p.cards.keys.count { it.startsWith("v|") } >= 1000 },
        Achievement("mature100", "🧠", tr("حافظه‌ی بلندمدت", "Long-term memory", "长期记忆"), tr("۱۰۰ کارت به فاصله‌ی سه‌هفته‌ای رسید", "100 cards reached a 3-week interval", "100 张卡片达到三周间隔")) { p -> p.cards.values.count { Srs.isMature(it) } >= 100 },
        Achievement("xp1000", "⭐", tr("هزار امتیاز", "1,000 points", "一千积分"), tr("۱۰۰۰ XP جمع کردی", "You earned 1,000 XP", "累计获得 1000 XP")) { it.xp >= 1000 },
        Achievement("xp10000", "🌟", tr("ده هزار امتیاز", "10,000 points", "一万积分"), tr("۱۰٬۰۰۰ XP جمع کردی", "You earned 10,000 XP", "累计获得 10000 XP")) { it.xp >= 10000 },
        Achievement("perfect", "🎯", tr("بی‌نقص", "Flawless", "完美"), tr("یک درس را سه‌ستاره تمام کردی", "You finished a lesson with three stars", "以三星完成一节课")) { p -> p.lessons.values.any { it.stars >= 3 } },
        Achievement("a1", "🥉", tr("پایان A1", "A1 complete", "完成 A1"), tr("همه‌ی جمع‌بندی‌های سطح A1", "All A1 unit reviews", "A1 全部单元复习")) { p -> levelDone(p, "a1", 14) },
        Achievement("a2", "🥈", tr("پایان A2", "A2 complete", "完成 A2"), tr("همه‌ی جمع‌بندی‌های سطح A2", "All A2 unit reviews", "A2 全部单元复习")) { p -> levelDone(p, "a2", 14) },
        Achievement("b1", "🥇", tr("پایان B1", "B1 complete", "完成 B1"), tr("همه‌ی جمع‌بندی‌های سطح B1", "All B1 unit reviews", "B1 全部单元复习")) { p -> levelDone(p, "b1", 14) },
        Achievement("b2", "🏅", tr("پایان B2", "B2 complete", "完成 B2"), tr("همه‌ی جمع‌بندی‌های سطح B2", "All B2 unit reviews", "B2 全部单元复习")) { p -> levelDone(p, "b2", 12) },
        Achievement("tef1", "📝", tr("اولین شبیه‌ساز", "First mock exam", "第一次模拟考"), tr("اولین تمرین آزمونی TEF", "Your first TEF practice test", "第一次 TEF 模拟练习")) { it.tef.isNotEmpty() },
        Achievement("tef10", "🎓", tr("ده شبیه‌ساز", "Ten mock exams", "十次模拟考"), tr("۱۰ تمرین آزمونی TEF", "10 TEF practice tests", "10 次 TEF 模拟练习")) { it.tef.size >= 10 },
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
            fraction < 0.05f -> "—" to tr("شروع مسیر", "Just starting", "刚刚起步")
            fraction < 0.25f -> localDigits("1–2") to tr("مبتدی (A1)", "Beginner (A1)", "入门 (A1)")
            fraction < 0.5f -> localDigits("3–4") to tr("پایه (A2)", "Elementary (A2)", "初级 (A2)")
            fraction < 0.75f -> localDigits("5–6") to tr("متوسط (B1)", "Intermediate (B1)", "中级 (B1)")
            fraction < 1f -> localDigits("6–7") to tr("پیشرفته (B2)", "Upper intermediate (B2)", "中高级 (B2)")
            else -> localDigits("7+") to tr("آماده‌ی آزمون", "Ready for the exam", "可以应考")
        }
        return Standing(current, nclc, fraction, label)
    }
}
