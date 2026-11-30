package app.captef.domain

import app.captef.data.TefBank
import app.captef.data.TefItem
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
            p2 >= 75 && (b2?.second ?: 0) >= 4 -> "در سؤال‌های سطح B2 قوی بودی؛ این همان محدوده‌ای است که برای NCLC 7 لازم است. (تخمین تقریبی)"
            p2 >= 50 -> "در سؤال‌های B2 حدود نصف را درست زدی؛ به محدوده‌ی NCLC 5–6 نزدیکی و برای ۷ باید B2 را محکم کنی. (تخمین تقریبی)"
            p1 >= 70 -> "سطح B1 را خوب جواب می‌دهی؛ قدم بعدی تمرین متن‌ها و صداهای B2 است. (تخمین تقریبی)"
            p1 >= 0 || p2 >= 0 -> "هنوز برای قالب آزمون زود است؛ درس‌های مسیر را ادامه بده و هر چند هفته یک بار دوباره امتحان کن."
            else -> ""
        }
    }

    fun kindFa(kind: String): String = when (kind) {
        "quotidien" -> "اسناد روزمره"
        "lacunaire" -> "جای خالی"
        "rapide" -> "خواندن سریع"
        "administratif" -> "اسناد اداری و کاری"
        "presse" -> "مقاله‌ی مطبوعاتی"
        "conversation" -> "گفت‌وگوی کوتاه"
        "annonce" -> "اعلان عمومی"
        "repondeur" -> "پیام صوتی"
        "micro-trottoir" -> "نظرسنجی خیابانی"
        "chronique" -> "یادداشت رادیویی"
        "interview" -> "مصاحبه‌ی رادیویی"
        "reportage" -> "گزارش رادیویی"
        "divers" -> "اسناد صوتی گوناگون"
        else -> kind
    }
}
