package app.captef.domain

import app.captef.data.ContentRepo
import app.captef.data.Dialogue
import app.captef.data.GrammarPoint
import app.captef.data.Drill
import app.captef.data.Progress
import app.captef.data.Question
import app.captef.data.Tri
import app.captef.data.UnitContent
import app.captef.data.Vocab
import app.captef.i18n.tr
import kotlin.random.Random

/** Turns course content and the learner's card states into concrete five-minute sessions. */
class SessionBuilder(private val repo: ContentRepo, private val rng: Random = Random.Default) {

    // ---------- lesson plan ----------

    /**
     * The sessions of a unit, in the order they unlock. The grammar lesson comes first, read in
     * full before any word, example or exercise of the unit; its practice follows the words.
     */
    fun lessonsOf(unit: UnitContent): List<LessonRef> {
        val out = ArrayList<LessonRef>()
        unit.grammar.forEachIndexed { i, g ->
            out += LessonRef("${unit.id}/l${i + 1}", unit.id, LessonKind.LEARN, i, tr("درس: ", "Lesson: ", "课程：") + g.title.fa.ifBlank { g.title.fr })
        }
        val vChunks = vocabChunks(unit)
        vChunks.forEachIndexed { i, _ ->
            out += LessonRef("${unit.id}/v${i + 1}", unit.id, LessonKind.VOCAB, i, tr("واژه‌ها ${fa(i + 1)}", "Words ${i + 1}", "单词 ${i + 1}"))
        }
        unit.grammar.forEachIndexed { i, g ->
            out += LessonRef("${unit.id}/g${i + 1}", unit.id, LessonKind.GRAMMAR, i, tr("تمرین: ", "Practice: ", "练习：") + g.title.fa.ifBlank { g.title.fr })
        }
        val pChunks = phraseChunks(unit)
        pChunks.forEachIndexed { i, _ ->
            out += LessonRef("${unit.id}/p${i + 1}", unit.id, LessonKind.PHRASES, i,
                if (pChunks.size > 1) tr("جمله‌های کاربردی ${fa(i + 1)}", "Useful phrases ${i + 1}", "常用句子 ${i + 1}") else tr("جمله‌های کاربردی", "Useful phrases", "常用句子"))
        }
        if (unit.dialogue != null) out += LessonRef("${unit.id}/co", unit.id, LessonKind.LISTENING, 0, tr("شنیداری: ${unit.dialogue.title.fa}", "Listening: ${unit.dialogue.title.fa}", "听力：${unit.dialogue.title.fa}"))
        if (unit.reading != null) out += LessonRef("${unit.id}/ce", unit.id, LessonKind.READING, 0, tr("خواندن: ${unit.reading.title.fa}", "Reading: ${unit.reading.title.fa}", "阅读：${unit.reading.title.fa}"))
        if (unit.speaking != null || unit.writing != null || unit.pron != null) {
            out += LessonRef("${unit.id}/prod", unit.id, LessonKind.PRODUCTION, 0, tr("تلفظ، گفتن و نوشتن", "Pronunciation, speaking & writing", "发音、口语与写作"))
        }
        out += LessonRef("${unit.id}/check", unit.id, LessonKind.CHECKPOINT, 0, tr("جمع‌بندی درس", "Unit review", "单元复习"))
        return out
    }

    fun allLessons(): List<LessonRef> = repo.units.flatMap { lessonsOf(it) }

    fun lesson(id: String): LessonRef? {
        val unit = repo.unit(id.substringBefore('/')) ?: return null
        return lessonsOf(unit).firstOrNull { it.id == id }
    }

    /** The first lesson not yet completed, in course order. */
    fun nextLesson(p: Progress): LessonRef? = allLessons().firstOrNull { (p.lessons[it.id]?.times ?: 0) == 0 }

    /**
     * A lesson opens once every lesson before it in the course is done, so that nothing is
     * practised before it was taught. Finished lessons stay open for revision.
     */
    fun unlocked(lesson: LessonRef, p: Progress): Boolean {
        if ((p.lessons[lesson.id]?.times ?: 0) > 0) return true
        return nextLesson(p)?.id == lesson.id
    }

    /** The grammar lesson(s) behind a card, for the "lesson" button inside an exercise. */
    fun lessonFor(cardId: String?): List<GrammarPoint> {
        if (cardId == null) return emptyList()
        return when {
            cardId.startsWith("d|") -> repo.drill(cardId)?.let { listOf(it.second) }.orEmpty()
            cardId.startsWith("p|") -> repo.phrase(cardId)?.first?.grammar.orEmpty()
            else -> emptyList()
        }
    }

    private fun vocabChunks(u: UnitContent): List<List<Vocab>> {
        if (u.vocab.isEmpty()) return emptyList()
        val n = kotlin.math.ceil(u.vocab.size / 8.0).toInt()
        val size = kotlin.math.ceil(u.vocab.size / n.toDouble()).toInt()
        return u.vocab.chunked(size)
    }

    private fun phraseChunks(u: UnitContent): List<List<Tri>> {
        if (u.phrases.isEmpty()) return emptyList()
        if (u.phrases.size <= 7) return listOf(u.phrases)
        val half = (u.phrases.size + 1) / 2
        return u.phrases.chunked(half)
    }

    // ---------- sessions ----------

    fun build(lesson: LessonRef, p: Progress, today: Long): List<Step> {
        val unit = repo.unit(lesson.unitId) ?: return emptyList()
        val core = when (lesson.kind) {
            LessonKind.VOCAB -> vocabLesson(unit, vocabChunks(unit).getOrElse(lesson.index) { emptyList() })
            LessonKind.PHRASES -> phraseLesson(phraseChunks(unit).getOrElse(lesson.index) { emptyList() })
            LessonKind.LEARN -> learnLesson(unit, lesson.index)
            LessonKind.GRAMMAR -> grammarLesson(unit, lesson.index)
            LessonKind.LISTENING -> listeningLesson(unit)
            LessonKind.READING -> readingLesson(unit)
            LessonKind.PRODUCTION -> productionLesson(unit)
            LessonKind.CHECKPOINT -> checkpoint(unit)
        }
        // Interleave a few due cards from earlier lessons as a warm-up.
        val own = core.filterIsInstance<Graded>().mapNotNull { it.cardId }.toSet()
        // Reading the lesson is not interrupted by exercises.
        val warm = if (lesson.kind == LessonKind.CHECKPOINT || lesson.kind == LessonKind.LEARN) emptyList() else
            dueCards(p, today).filter { it.id !in own }.take(3).mapNotNull { fromCard(it) }
        return warm + core
    }

    private fun vocabLesson(unit: UnitContent, words: List<Vocab>): List<Step> {
        val steps = ArrayList<Step>()
        val groups = words.chunked(4)
        for (g in groups) {
            g.forEach { steps += TeachWord(it) }
            g.shuffled(rng).forEachIndexed { i, v ->
                steps += if (i % 2 == 0) wordToMeaning(unit, v) else audioToMeaning(unit, v)
            }
            // Two words of a group may share their first meaning; a matching board needs unique sides.
            val pairs = g.shuffled(rng).distinctBy { shortFa(it.fa) }.distinctBy { it.fr }
            if (pairs.size >= 3) steps += Match(pairs.map { it.fr to shortFa(it.fa) })
        }
        words.shuffled(rng).take(3).forEach { steps += meaningToWord(unit, it) }
        words.filter { typable(it) }.shuffled(rng).take(2).forEach { steps += typeWord(it) }
        return steps
    }

    private fun phraseLesson(phrases: List<Tri>): List<Step> {
        val steps = ArrayList<Step>()
        for (p in phrases) {
            steps += TeachPhrase(p)
            steps += buildFromMeaning(p)
        }
        val rest = phrases.shuffled(rng)
        rest.take(2).forEach { steps += buildFromAudio(it) }
        rest.drop(2).filter { TextUtil.wordCount(it.fr) <= 7 }.take(2).forEach { steps += dictation(it) }
        rest.takeLast(2).forEach { steps += Say(ContentRepo.phraseId(it), it.fr, it.fa) }
        return steps
    }

    private fun learnLesson(unit: UnitContent, index: Int): List<Step> {
        val g = unit.grammar.getOrNull(index) ?: return emptyList()
        return lessonParts(g).let { parts -> parts.mapIndexed { i, part -> LessonPage(g, part, i, parts.size) } }
    }

    private fun grammarLesson(unit: UnitContent, index: Int): List<Step> {
        val g = unit.grammar.getOrNull(index) ?: return emptyList()
        val steps = ArrayList<Step>()
        steps += LessonRecap(g)
        g.drills.forEachIndexed { di, d -> drillStep(ContentRepo.drillId(unit, index, di), d, typed = false)?.let { steps += it } }
        return steps
    }

    private fun listeningLesson(unit: UnitContent): List<Step> {
        val d = unit.dialogue ?: return emptyList()
        val steps = ArrayList<Step>()
        steps += TeachDialogue(d, reveal = false)
        val ctx = AudioCtx(d.title.fr, d.lines)
        d.questions.forEach { steps += questionStep(it, Skill.CO, ctx) }
        d.lines.filter { TextUtil.wordCount(it.fr) in 3..8 }.shuffled(rng).take(3).forEach { ln ->
            val t = TextUtil.tiles(ln.fr)
            steps += Build(null, Skill.CO, tr("بشنو و جمله را بساز", "Listen and build the sentence", "听音并组句"), "", t, bank(t, d.lines.map { it.fr }), audio = ln.fr, sentence = ln.fr, fa = ln.fa)
        }
        steps += TeachDialogue(d, reveal = true)
        return steps
    }

    private fun readingLesson(unit: UnitContent): List<Step> {
        val r = unit.reading ?: return emptyList()
        val steps = ArrayList<Step>()
        steps += TeachReading(r)
        val ctx = TextCtx(r.title.fr, r.fr, r.fa)
        r.questions.forEach { steps += questionStep(it, Skill.CE, ctx) }
        unit.tefTip?.takeIf { it.isNotBlank() }?.let { steps += InfoCard("🎯", tr("نکته‌ی TEF", "TEF tip", "TEF 提示"), it) }
        return steps
    }

    private fun productionLesson(unit: UnitContent): List<Step> {
        val steps = ArrayList<Step>()
        unit.pron?.let { steps += TeachPron(it) }
        unit.phrases.shuffled(rng).take(3).forEach { steps += Say(ContentRepo.phraseId(it), it.fr, it.fa) }
        unit.speaking?.let { steps += SpeakTask(it, unit.level) }
        unit.writing?.let { steps += WriteTask(it, unit.level) }
        return steps
    }

    private fun checkpoint(unit: UnitContent): List<Step> {
        val steps = ArrayList<Step>()
        val words = unit.vocab.shuffled(rng)
        words.take(2).forEach { steps += meaningToWord(unit, it) }
        words.drop(2).take(2).forEach { steps += audioToMeaning(unit, it) }
        words.drop(4).filter { typable(it) }.take(2).forEach { steps += typeWord(it) }
        val phrases = unit.phrases.shuffled(rng)
        phrases.take(1).forEach { steps += buildFromMeaning(it) }
        phrases.drop(1).take(1).forEach { steps += buildFromAudio(it) }
        phrases.drop(2).filter { TextUtil.wordCount(it.fr) <= 7 }.take(1).forEach { steps += dictation(it) }
        val drills = unit.grammar.flatMapIndexed { gi, g -> g.drills.mapIndexed { di, d -> ContentRepo.drillId(unit, gi, di) to d } }
        drills.shuffled(rng).take(5).forEach { (id, d) -> drillStep(id, d, typed = false)?.let { steps += it } }
        return steps.shuffled(rng)
    }

    // ---------- review & practice ----------

    fun dueCards(p: Progress, today: Long): List<Card> =
        p.cards.values.filter { Srs.isDue(it, today) }.sortedWith(compareBy<Card> { it.due }.thenBy { it.id })

    fun dueCount(p: Progress, today: Long): Int = p.cards.values.count { Srs.isDue(it, today) }

    fun review(p: Progress, today: Long, max: Int = 15): List<Step> =
        dueCards(p, today).asSequence().mapNotNull { fromCard(it) }.take(max).toList().shuffled(rng)

    /** Listening practice on material already met: dictation, audio tiles and audio recognition. */
    fun listeningPractice(p: Progress, max: Int = 10): List<Step> {
        val phrases = p.cards.keys.filter { it.startsWith("p|") }.mapNotNull { repo.phrase(it) }.shuffled(rng)
        val words = p.cards.keys.filter { it.startsWith("v|") }.mapNotNull { repo.vocab(it) }.shuffled(rng)
        val steps = ArrayList<Step>()
        phrases.take(max / 2).forEachIndexed { i, (_, ph) ->
            steps += if (i % 2 == 0 && TextUtil.wordCount(ph.fr) <= 7) dictation(ph) else buildFromAudio(ph)
        }
        words.take(max - steps.size).forEach { (u, v) -> steps += audioToMeaning(u, v) }
        return steps.shuffled(rng)
    }

    fun speakingPractice(p: Progress, max: Int = 8): List<Step> =
        p.cards.keys.filter { it.startsWith("p|") }.mapNotNull { repo.phrase(it) }.shuffled(rng).take(max)
            .map { (_, ph) -> Say(ContentRepo.phraseId(ph), ph.fr, ph.fa) }

    /** Word pairs for the speed-match game. */
    fun matchPairs(p: Progress, n: Int): List<Pair<String, String>> {
        val seen = p.cards.keys.filter { it.startsWith("v|") }.mapNotNull { repo.vocab(it)?.second }
        val pool = if (seen.size >= n) seen else repo.units.firstOrNull()?.vocab.orEmpty()
        return pool.shuffled(rng).distinctBy { shortFa(it.fa) }.take(n).map { it.fr to shortFa(it.fa) }
    }

    /** The exercise for a card depends on its rung on the recognition → recall ladder. */
    fun fromCard(card: Card): Step? {
        val id = card.id
        return when {
            id.startsWith("v|") -> repo.vocab(id)?.let { (u, v) ->
                when {
                    card.stage <= 0 -> wordToMeaning(u, v)
                    card.stage == 1 -> audioToMeaning(u, v)
                    card.stage == 2 || !typable(v) -> meaningToWord(u, v)
                    else -> typeWord(v)
                }
            }
            id.startsWith("p|") -> repo.phrase(id)?.let { (_, ph) ->
                val short = TextUtil.wordCount(ph.fr) <= 7
                when {
                    card.stage <= 0 -> buildFromMeaning(ph)
                    card.stage == 1 -> buildFromAudio(ph)
                    card.stage == 2 -> if (short) dictation(ph) else buildFromAudio(ph)
                    card.stage == 3 -> Say(id, ph.fr, ph.fa)
                    else -> if (short && rng.nextBoolean()) dictation(ph) else Say(id, ph.fr, ph.fa)
                }
            }
            id.startsWith("d|") -> repo.drill(id)?.let { (_, _, d) -> drillStep(id, d, typed = card.stage >= 3) }
            else -> null
        }
    }

    // ---------- step factories ----------

    private fun distractors(unit: UnitContent, v: Vocab, n: Int = 3): List<Vocab> {
        val key = shortFa(v.fa)
        val pool = unit.vocab.filter { it.fr != v.fr && shortFa(it.fa) != key }
        val samePos = pool.filter { it.pos == v.pos }.shuffled(rng)
        val others = pool.filter { it.pos != v.pos }.shuffled(rng)
        return (samePos + others).distinctBy { shortFa(it.fa) }.take(n)
    }

    private fun wordToMeaning(unit: UnitContent, v: Vocab): Choice {
        val opts = (distractors(unit, v) + v).shuffled(rng)
        return Choice(ContentRepo.vocabId(v), Skill.VOCAB, tr("معنی این کلمه چیست؟", "What does this word mean?", "这个词是什么意思？"), v.fr,
            opts.map { shortFa(it.fa) }, opts.indexOf(v), why = v.note.orEmpty(), audio = v.fr)
    }

    private fun audioToMeaning(unit: UnitContent, v: Vocab): Choice {
        val opts = (distractors(unit, v) + v).shuffled(rng)
        return Choice(ContentRepo.vocabId(v), Skill.CO, tr("چه شنیدی؟ معنی‌اش را انتخاب کن", "What did you hear? Pick its meaning", "你听到了什么？选出它的意思"), v.fr,
            opts.map { shortFa(it.fa) }, opts.indexOf(v), why = v.note.orEmpty(), audio = v.fr, audioOnly = true)
    }

    private fun meaningToWord(unit: UnitContent, v: Vocab): Choice {
        val opts = (distractors(unit, v) + v).shuffled(rng)
        return Choice(ContentRepo.vocabId(v), Skill.VOCAB, tr("به فرانسه چه می‌شود؟", "How do you say it in French?", "用法语怎么说？"), shortFa(v.fa),
            opts.map { it.fr }, opts.indexOf(v), why = v.note.orEmpty(), hint = v.en, reveal = v.fr)
    }

    private fun typeWord(v: Vocab): TypeIn = TypeIn(ContentRepo.vocabId(v), Skill.VOCAB, tr("به فرانسه بنویس", "Write it in French", "用法语写出来"),
        shortFa(v.fa), listOf(v.fr, TextUtil.withoutArticle(v.fr)).distinct(), why = v.note.orEmpty(), hint = v.en)

    private fun typable(v: Vocab): Boolean {
        val w = TextUtil.withoutArticle(v.fr)
        return w.length in 2..14 && !w.contains(' ')
    }

    private fun buildFromMeaning(p: Tri): Build {
        val t = TextUtil.tiles(p.fr)
        return Build(ContentRepo.phraseId(p), Skill.GRAMMAR, tr("این جمله را به فرانسه بساز", "Build this sentence in French", "用法语组出这个句子"), p.fa, t, bank(t, emptyList()), sentence = p.fr, fa = p.fa)
    }

    private fun buildFromAudio(p: Tri): Build {
        val t = TextUtil.tiles(p.fr)
        return Build(ContentRepo.phraseId(p), Skill.CO, tr("بشنو و جمله را بساز", "Listen and build the sentence", "听音并组句"), "", t, bank(t, emptyList()), audio = p.fr, sentence = p.fr, fa = p.fa)
    }

    private fun dictation(p: Tri): TypeIn = TypeIn(ContentRepo.phraseId(p), Skill.CO, tr("دیکته: هرچه می‌شنوی بنویس", "Dictation: write what you hear", "听写：写下你听到的内容"),
        p.fr, listOf(p.fr), audio = p.fr, audioOnly = true, fa = p.fa)

    /** Tiles of the solution plus a few distractor tiles, shuffled. */
    private fun bank(solution: List<String>, otherSentences: List<String>): List<String> {
        val extraPool = (otherSentences.flatMap { TextUtil.tiles(it) } + FILLERS)
            .filter { cand -> solution.none { it.equals(cand, ignoreCase = true) } }
            .distinctBy { it.lowercase() }
        val extra = extraPool.shuffled(rng).take(if (solution.size <= 4) 2 else 3)
        return (solution + extra).shuffled(rng)
    }

    private fun questionStep(q: Question, skill: Skill, ctx: Ctx): Choice {
        val order = q.options.indices.shuffled(rng)
        return Choice(null, skill, if (skill == Skill.CO) tr("با توجه به آنچه شنیدی", "Based on what you heard", "根据你听到的内容") else tr("با توجه به متن", "Based on the text", "根据文章内容"), q.q,
            order.map { q.options[it] }, order.indexOf(q.answer), why = q.why, ctx = ctx)
    }

    fun questionSteps(qs: List<Question>, skill: Skill, ctx: Ctx): List<Choice> = qs.map { questionStep(it, skill, ctx) }

    private fun drillStep(id: String, d: Drill, typed: Boolean): Step? = when (d.type) {
        "cloze" -> {
            val full = d.fr.replace("___", d.answerText)
            if (typed && d.answerText.length <= 14) {
                TypeIn(id, Skill.GRAMMAR, tr("جای خالی را پر کن", "Fill in the blank", "填空"), d.fr, listOf(d.answerText), why = d.why, hint = d.fa, fa = d.fa)
            } else {
                val opts = d.options.shuffled(rng)
                Choice(id, Skill.GRAMMAR, tr("جای خالی را پر کن", "Fill in the blank", "填空"), d.fr, opts, opts.indexOf(d.answerText), why = d.why, hint = d.fa, reveal = full)
            }
        }
        "choice" -> {
            val order = d.options.indices.shuffled(rng)
            if (d.answerIndex !in d.options.indices) null
            else Choice(id, Skill.GRAMMAR, tr("گزینه‌ی درست را انتخاب کن", "Choose the right answer", "选择正确答案"), d.q, order.map { d.options[it] }, order.indexOf(d.answerIndex), why = d.why)
        }
        "order" -> {
            val t = TextUtil.tiles(d.fr)
            Build(id, Skill.GRAMMAR, tr("این جمله را به فرانسه بساز", "Build this sentence in French", "用法语组出这个句子"), d.fa, t, bank(t, emptyList()), why = d.why, sentence = d.fr, fa = d.fa)
        }
        else -> null
    }

    companion object {
        /** A grammar point as a sequence of pages: each explanation section, the table, the examples, the mistakes. */
        fun lessonParts(g: GrammarPoint): List<LessonPart> {
            val parts = ArrayList<LessonPart>()
            g.explain.split(Regex("\\n\\s*\\n")).map { it.trim() }.filter { it.isNotEmpty() }.forEach { parts += LessonPart.Section(it) }
            if (g.table.isNotEmpty()) parts += LessonPart.Table
            g.examples.chunked(4).forEach { parts += LessonPart.Examples(it) }
            if (g.mistakes.isNotEmpty()) parts += LessonPart.Mistakes
            return parts
        }

        private val FILLERS = listOf("le", "la", "les", "un", "une", "de", "à", "et", "est", "pas", "je", "tu", "il", "nous", "vous", "en", "du", "que", "ne", "au")
        /** A number in the interface's digits (Persian digits only for the Persian interface). */
        fun fa(n: Int): String = app.captef.i18n.localDigits(n.toString())

        /**
         * The first meaning only, for options and matching tiles. Meanings are separated by
         * the Persian '؛' or ';'; a comma outside parentheses also separates them (English
         * glosses: "hello, good morning"), while "(formal, polite)" stays whole.
         */
        fun shortFa(fa: String): String {
            val first = fa.split('؛', ';').first()
            var depth = 0
            for ((i, c) in first.withIndex()) {
                when (c) {
                    '(' -> depth++
                    ')' -> if (depth > 0) depth--
                    ',' -> if (depth == 0 && i > 0) return first.substring(0, i).trim()
                }
            }
            return first.trim()
        }

        /** Unit progress 0..1 from completed lessons. */
        fun unitProgress(lessons: List<LessonRef>, p: Progress): Float =
            if (lessons.isEmpty()) 0f else lessons.count { (p.lessons[it.id]?.times ?: 0) > 0 }.toFloat() / lessons.size
    }
}

@Suppress("unused")
private fun Dialogue.wordCount() = lines.sumOf { TextUtil.wordCount(it.fr) }
