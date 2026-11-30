package app.captef.domain

import java.text.Normalizer

enum class Verdict { CORRECT, ACCENT, TYPO, WRONG }

object TextUtil {
    private val arabicScript = Regex("[\\u0600-\\u06FF]")
    private val combining = Regex("\\p{InCombiningDiacriticalMarks}+")
    private val punctuation = Regex("[.,;:!?…«»\"()\\[\\]—–]")
    private val spaces = Regex("\\s+")

    /** True when the string is mostly Persian (decides text direction). */
    fun isRtl(s: String): Boolean {
        val fa = arabicScript.findAll(s).count()
        if (fa == 0) return false
        val latin = s.count { it in 'a'..'z' || it in 'A'..'Z' || it in 'À'..'ÿ' }
        return fa * 2 >= latin
    }

    fun unifyApostrophes(s: String): String =
        s.replace('’', '\'').replace('‘', '\'').replace('`', '\'').replace('´', '\'')

    /** Lower-case, no punctuation, single spaces, straight apostrophes, ligatures expanded. */
    fun normalize(s: String): String =
        unifyApostrophes(s)
            .replace(' ', ' ').replace(' ', ' ')
            .lowercase()
            .replace("œ", "oe").replace("æ", "ae")
            .replace(punctuation, " ")
            .replace("-", " ")
            .replace(spaces, " ")
            .trim()

    fun stripAccents(s: String): String =
        Normalizer.normalize(s, Normalizer.Form.NFD).replace(combining, "")

    /** Splits a sentence into tiles; stand-alone punctuation sticks to the previous word. */
    fun tiles(sentence: String): List<String> {
        val out = ArrayList<String>()
        for (raw in sentence.trim().split(spaces)) {
            if (raw.isEmpty()) continue
            if (out.isNotEmpty() && raw.all { !it.isLetterOrDigit() }) {
                out[out.size - 1] = out.last() + " " + raw
            } else out.add(raw)
        }
        return out
    }

    fun wordCount(s: String): Int =
        s.trim().split(spaces).count { w -> w.any { it.isLetterOrDigit() } }

    fun levenshtein(a: String, b: String): Int {
        if (a == b) return 0
        if (a.isEmpty()) return b.length
        if (b.isEmpty()) return a.length
        var prev = IntArray(b.length + 1) { it }
        var cur = IntArray(b.length + 1)
        for (i in 1..a.length) {
            cur[0] = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + cost)
            }
            val t = prev; prev = cur; cur = t
        }
        return prev[b.length]
    }

    /**
     * Grades a typed answer against the accepted answers.
     * ACCENT = right letters, wrong or missing accents. TYPO = one slip in a longer answer.
     */
    fun gradeTyped(input: String, accepted: List<String>): Verdict {
        val ni = normalize(input)
        if (ni.isEmpty()) return Verdict.WRONG
        val targets = accepted.map { normalize(it) }.filter { it.isNotEmpty() }
        if (targets.any { it == ni }) return Verdict.CORRECT
        val si = stripAccents(ni)
        if (targets.any { stripAccents(it) == si }) return Verdict.ACCENT
        for (t in targets) {
            val st = stripAccents(t)
            val allowed = when {
                st.length >= 12 -> 2
                st.length >= 5 -> 1
                else -> 0
            }
            if (allowed > 0 && levenshtein(si, st) <= allowed) return Verdict.TYPO
        }
        return Verdict.WRONG
    }

    /** Alternatives written as "a؛ b" / "a; b" / "a / b" become separate accepted answers. */
    fun alternatives(s: String): List<String> =
        s.split('؛', ';', '/').map { it.replace(Regex("\\(.*?\\)"), "").trim() }.filter { it.isNotEmpty() }

    /** French noun without its article, for lenient typed answers ("le prénom" → "prénom"). */
    fun withoutArticle(fr: String): String {
        val s = fr.trim()
        for (a in listOf("le ", "la ", "les ", "un ", "une ", "des ", "l'")) {
            if (s.lowercase().startsWith(a)) return s.substring(a.length)
        }
        return s
    }

    private fun speechTokens(s: String): List<String> =
        stripAccents(normalize(s)).replace("'", " ").split(' ').filter { it.isNotEmpty() }

    /**
     * How much of [target] was recognised in [spoken], 0..1 (longest common subsequence of
     * words, accent-insensitive, with one-letter tolerance for speech-recogniser spelling).
     */
    fun speechMatch(spoken: String, target: String): Float {
        val a = speechTokens(spoken)
        val b = speechTokens(target)
        if (b.isEmpty()) return 0f
        if (a.isEmpty()) return 0f
        val dp = Array(a.size + 1) { IntArray(b.size + 1) }
        for (i in 1..a.size) for (j in 1..b.size) {
            dp[i][j] = if (sameSpoken(a[i - 1], b[j - 1])) dp[i - 1][j - 1] + 1
            else maxOf(dp[i - 1][j], dp[i][j - 1])
        }
        return dp[a.size][b.size].toFloat() / b.size
    }

    /** Which words of [target] were matched, for colouring the feedback. */
    fun speechMatchedWords(spoken: String, target: String): List<Pair<String, Boolean>> {
        val heard = speechTokens(spoken).toMutableList()
        return target.split(spaces).filter { it.isNotBlank() }.map { w ->
            val parts = speechTokens(w)
            val ok = parts.isEmpty() || parts.all { p ->
                val idx = heard.indexOfFirst { sameSpoken(it, p) }
                if (idx >= 0) { heard.removeAt(idx); true } else false
            }
            w to ok
        }
    }

    private fun sameSpoken(a: String, b: String): Boolean {
        if (a == b) return true
        // French homophones the recogniser cannot tell apart: silent plural / verb endings.
        val ra = spokenRoot(a)
        val rb = spokenRoot(b)
        if (ra.length >= 2 && ra == rb) return true
        return a.length >= 5 && b.length >= 5 && levenshtein(a, b) <= 1
    }

    /** Drops the silent endings (-s, -x, -t, -e, verbal -ent) the recogniser cannot hear. */
    private fun spokenRoot(w: String): String =
        (if (w.length > 4 && w.endsWith("ent")) w.dropLast(3) else w).trimEnd('s', 'x', 't', 'e')

    fun today(nowMs: Long = System.currentTimeMillis(), zone: java.util.TimeZone = java.util.TimeZone.getDefault()): Long =
        Math.floorDiv(nowMs + zone.getOffset(nowMs), 86_400_000L)
}
