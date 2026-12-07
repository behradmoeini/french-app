package app.captef.domain

import app.captef.data.TefBank
import app.captef.data.TefItem
import app.captef.i18n.tr
import kotlin.random.Random

/** Assembles exam-shaped question sets from the TEF bank, in the order of the real test. */
object TefExam {
    // kind → number of items in a full test (40 questions) and in a ten-question mini test
    private val CE = listOf("quotidien" to (7 to 2), "lacunaire" to (10 to 3), "rapide" to (5 to 1), "administratif" to (5 to 1), "presse" to (4 to 1))
    private val CO = listOf("conversation" to (4 to 1), "annonce" to (5 to 1), "repondeur" to (5 to 1), "micro-trottoir" to (6 to 2),
        "chronique" to (2 to 1), "interview" to (3 to 1), "reportage" to (1 to 0), "divers" to (10 to 2))

    const val CE_FULL_MINUTES = 60
    const val CO_FULL_MINUTES = 40

    fun assemble(bank: TefBank, listening: Boolean, full: Boolean, rng: Random = Random.Default): List<TefItem> {
        val plan = if (listening) CO else CE
        return plan.flatMap { (kind, n) ->
            bank.items.filter { it.kind == kind }.shuffled(rng).take(if (full) n.first else n.second).sortedBy { levelRank(it.level) }
        }
    }

    fun byKind(bank: TefBank, kind: String, rng: Random = Random.Default, max: Int = 8): List<TefItem> =
        bank.items.filter { it.kind == kind }.shuffled(rng).take(max)

    fun kinds(bank: TefBank): List<String> = bank.items.map { it.kind }.distinct()

    fun questionCount(items: List<TefItem>): Int = items.sumOf { it.questions.size }

    private fun levelRank(l: String) = when (l) { "A1" -> 0; "A2" -> 1; "B1" -> 2; "B2" -> 3; else -> 4 }

    /** Cautious reading of a result: how the learner did on B2-level items, which is what NCLC 7 needs. */
    fun readiness(byLevel: Map<String, Pair<Int, Int>>): String {
        val b2 = byLevel["B2"]
        val b1 = byLevel["B1"]
        fun pct(p: Pair<Int, Int>?) = if (p == null || p.second == 0) -1 else p.first * 100 / p.second
        val p2 = pct(b2)
        val p1 = pct(b1)
        return when {
            p2 >= 75 && (b2?.second ?: 0) >= 4 -> tr("در سؤال‌های سطح B2 قوی بودی؛ این همان محدوده‌ای است که برای NCLC 7 لازم است. (تخمین تقریبی)", "You were strong on the B2 questions, which is the range NCLC 7 needs. (Rough estimate)", "你在 B2 级题目上表现很好，这正是 NCLC 7 所需的水平。（粗略估计）")
            p2 >= 50 -> tr("در سؤال‌های B2 حدود نصف را درست زدی؛ به محدوده‌ی NCLC 5–6 نزدیکی و برای ۷ باید B2 را محکم کنی. (تخمین تقریبی)", "You got about half of the B2 questions right. You're close to NCLC 5–6; for 7, firm up your B2. (Rough estimate)", "B2 级题目你答对了约一半，接近 NCLC 5–6；要达到 7，还需巩固 B2。（粗略估计）")
            p1 >= 70 -> tr("سطح B1 را خوب جواب می‌دهی؛ قدم بعدی تمرین متن‌ها و صداهای B2 است. (تخمین تقریبی)", "You handle B1 well. Next step: practise B2 texts and recordings. (Rough estimate)", "B1 级你掌握得不错，下一步练习 B2 级的文章和音频。（粗略估计）")
            p1 >= 0 || p2 >= 0 -> tr("هنوز برای قالب آزمون زود است؛ درس‌های مسیر را ادامه بده و هر چند هفته یک بار دوباره امتحان کن.", "It's still early for the exam format. Keep going with the path lessons and try again every few weeks.", "现在做考试题型还有点早。继续学习路线课程，每隔几周再试一次。")
            else -> ""
        }
    }

    fun kindFa(kind: String): String = when (kind) {
        "quotidien" -> tr("اسناد روزمره", "Everyday documents", "日常文件")
        "lacunaire" -> tr("جای خالی", "Fill in the blank", "填空")
        "rapide" -> tr("خواندن سریع", "Speed reading", "快速阅读")
        "administratif" -> tr("اسناد اداری و کاری", "Official and work documents", "行政与工作文件")
        "presse" -> tr("مقاله‌ی مطبوعاتی", "Press article", "报刊文章")
        "conversation" -> tr("گفت‌وگوی کوتاه", "Short conversation", "简短对话")
        "annonce" -> tr("اعلان عمومی", "Public announcement", "公共广播")
        "repondeur" -> tr("پیام صوتی", "Voicemail", "语音留言")
        "micro-trottoir" -> tr("نظرسنجی خیابانی", "Street interviews", "街头采访")
        "chronique" -> tr("یادداشت رادیویی", "Radio column", "电台专栏")
        "interview" -> tr("مصاحبه‌ی رادیویی", "Radio interview", "电台访谈")
        "reportage" -> tr("گزارش رادیویی", "Radio report", "电台报道")
        "divers" -> tr("اسناد صوتی گوناگون", "Assorted audio", "各类音频")
        else -> kind
    }
}
