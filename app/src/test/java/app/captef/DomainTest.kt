package app.captef

import app.captef.ai.AiClient
import app.captef.ai.AiException
import app.captef.ai.Effort
import app.captef.ai.Msg
import app.captef.data.ContentRepo
import app.captef.data.Progress
import app.captef.data.ProgressStore
import app.captef.domain.*
import app.captef.update.Updater
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toPath
import org.junit.Assert.*
import org.junit.Test
import java.io.File
import kotlin.random.Random

class DomainTest {
    private fun repo(): ContentRepo {
        // Unit tests run with the module directory as working directory.
        val root = File("../shared/src/commonMain/composeResources/files")
        return ContentRepo { File(root, it).readText() }.also { runBlocking { it.load() } }
    }

    @Test fun normalizeAndGrade() {
        assertEquals(Verdict.CORRECT, TextUtil.gradeTyped("Je m’appelle Sara", listOf("Je m'appelle Sara.")))
        assertEquals(Verdict.CORRECT, TextUtil.gradeTyped("  comment ça va ? ", listOf("Comment ça va ?")))
        assertEquals(Verdict.ACCENT, TextUtil.gradeTyped("prenom", listOf("le prénom", "prénom")))
        assertEquals(Verdict.TYPO, TextUtil.gradeTyped("bonjur", listOf("bonjour")))
        assertEquals(Verdict.WRONG, TextUtil.gradeTyped("bonsoir", listOf("bonjour")))
        assertEquals(Verdict.WRONG, TextUtil.gradeTyped("es", listOf("est")))
        assertEquals(Verdict.WRONG, TextUtil.gradeTyped("", listOf("oui")))
        assertEquals(Verdict.CORRECT, TextUtil.gradeTyped("soeur", listOf("la sœur", "sœur")))
    }

    @Test fun tilesKeepPunctuationWithWord() {
        assertEquals(listOf("Comment", "ça", "va ?"), TextUtil.tiles("Comment ça va ?"))
        assertEquals(listOf("Je", "m'appelle", "Sara,", "et", "vous ?"), TextUtil.tiles("Je m'appelle Sara, et vous ?"))
    }

    @Test fun directionDetection() {
        assertTrue(TextUtil.isRtl("سلام خانم"))
        assertFalse(TextUtil.isRtl("Bonjour madame"))
        assertTrue(TextUtil.isRtl("با je همیشه m'appelle می‌آید."))
    }

    @Test fun speechMatching() {
        assertEquals(1f, TextUtil.speechMatch("je m'appelle sara", "Je m'appelle Sara."), 0.001f)
        assertTrue(TextUtil.speechMatch("ils parle français", "Ils parlent français.") > 0.99f)
        assertTrue(TextUtil.speechMatch("bonjour", "Bonjour madame, comment allez-vous ?") < 0.5f)
        assertEquals(0f, TextUtil.speechMatch("", "Bonjour"), 0.001f)
        val words = TextUtil.speechMatchedWords("bonjour madame", "Bonjour monsieur")
        assertEquals(listOf(true, false), words.map { it.second })
    }

    @Test fun srsIntervalsGrowAndLapseResets() {
        var c = Card("v|x")
        c = Srs.review(c, Grade.GOOD, 100); assertEquals(101L, c.due); assertEquals(1, c.stage)
        c = Srs.review(c, Grade.GOOD, 101); assertEquals(3, c.ivl)
        c = Srs.review(c, Grade.GOOD, 104); assertTrue(c.ivl >= 7)
        val before = c.ivl
        c = Srs.review(c, Grade.GOOD, 104 + before.toLong()); assertTrue(c.ivl > before)
        val lapsed = Srs.review(c, Grade.AGAIN, 200)
        assertEquals(1, lapsed.ivl); assertEquals(1, lapsed.lapses); assertEquals(0, lapsed.reps)
        assertTrue(lapsed.ease < c.ease); assertTrue(lapsed.stage < c.stage)
        assertTrue(Srs.review(Card("y", ease = 1.3f), Grade.AGAIN, 1).ease >= 1.3f)
    }

    @Test fun streakRules() {
        var p = Progress()
        p = Game.apply(p, done(), 10).first; assertEquals(1, p.streak)
        p = Game.apply(p, done(), 10).first; assertEquals(1, p.streak)
        p = Game.apply(p, done(), 11).first; assertEquals(2, p.streak)
        // one missed day is covered by a freeze
        p = Game.apply(p, done(), 13).first; assertEquals(3, p.streak); assertEquals(1, p.freezes)
        // a long gap breaks it
        p = Game.apply(p, done(), 20).first; assertEquals(1, p.streak); assertEquals(3, p.bestStreak)
        assertEquals(0, Game.currentStreak(p, 30))
        assertEquals(1, Game.currentStreak(p, 21))
    }

    private fun done() = SessionResult(SessionKind.LESSON, "a1-01/v1", List(10) { Answer("v|$it", Skill.VOCAB, Verdict.CORRECT) }, 120, true)

    @Test fun applySessionSchedulesCardsOnce() {
        val r = SessionResult(SessionKind.LESSON, "a1-01/v1", listOf(
            Answer("v|a", Skill.VOCAB, Verdict.CORRECT), Answer("v|a", Skill.VOCAB, Verdict.WRONG),
            Answer("v|b", Skill.VOCAB, Verdict.CORRECT), Answer("v|b", Skill.CO, Verdict.ACCENT), Answer(null, Skill.CE, Verdict.CORRECT)), 60, true)
        val (p, reward) = Game.apply(Progress(), r, 50)
        assertEquals(1, p.cards["v|a"]!!.ivl); assertEquals(0, p.cards["v|a"]!!.reps)
        assertEquals(1, p.cards["v|b"]!!.reps)
        assertEquals(2, p.cards.size)
        assertTrue(reward.xp > 0); assertEquals(reward.xp, p.xp)
        assertEquals(1, p.lessons["a1-01/v1"]!!.times)
        assertEquals(4, p.skills.values.sumOf { it.correct })
        assertTrue("lesson" in p.days[50]!!.quests)
        assertTrue("first" in p.achievements)
    }

    @Test fun versionComparison() {
        assertTrue(Updater.isNewer("1.0.12", "1.0.9"))
        assertTrue(Updater.isNewer("v1.0.1", "0.0.0-dev"))
        assertFalse(Updater.isNewer("1.0.9", "1.0.9"))
        assertFalse(Updater.isNewer("1.0.8", "1.0.9"))
        assertTrue(Updater.isNewer("1.1", "1.0.99"))
        val rel = Updater.parseRelease("""{"tag_name":"v1.0.7","body":"notes","assets":[{"name":"x.txt","browser_download_url":"u1"},{"name":"cap-tef-1.0.7.apk","browser_download_url":"https://e/x.apk","size":123}]}""")
        assertEquals("1.0.7", rel!!.version); assertEquals("https://e/x.apk", rel.assetUrl); assertEquals(123L, rel.size)
        assertNull(Updater.parseRelease("""{"tag_name":"v1","assets":[]}"""))
        assertNull(Updater.parseRelease("not json"))
    }

    @Test fun progressStoreRoundTrip() {
        val f = File.createTempFile("progress", ".json").also { it.delete() }
        val s = ProgressStore(f.absolutePath.toPath(), null)
        s.update { Game.apply(it, done(), 5).first }
        s.update { it.copy(freezes = 1) } // second save creates the backup copy
        val again = ProgressStore(f.absolutePath.toPath(), null)
        assertEquals(s.value.xp, again.value.xp)
        assertEquals(10, again.value.cards.size)
        f.writeText("{broken")
        assertEquals(s.value.xp, ProgressStore(f.absolutePath.toPath(), null).value.xp) // falls back to the .bak copy
        assertFalse(again.importJson("nope"))
        assertTrue(again.importJson(s.exportJson()))
    }

    @Test fun everyUnitLoadsAndEveryLessonBuilds() {
        val repo = repo()
        assertTrue(repo.units.isNotEmpty())
        val b = SessionBuilder(repo, Random(1))
        var lessons = 0
        for (u in repo.units) {
            val ls = b.lessonsOf(u)
            assertEquals(ls.size, ls.map { it.id }.toSet().size)
            for (l in ls) {
                val steps = b.build(l, Progress(), 1)
                assertTrue("${l.id} is empty", steps.isNotEmpty())
                lessons++
                for (s in steps) when (s) {
                    is Choice -> { assertTrue("${l.id}: ${s.prompt}", s.correct in s.options.indices); assertEquals(s.options.size, s.options.toSet().size); assertTrue(s.options.size >= 2) }
                    is Build -> { assertTrue(s.bank.containsAll(s.solution)); assertTrue(s.solution.isNotEmpty()) }
                    is TypeIn -> assertTrue(s.accepted.isNotEmpty() && s.accepted.all { it.isNotBlank() })
                    is Match -> assertEquals(s.pairs.size, s.pairs.map { it.second }.toSet().size)
                    else -> {}
                }
            }
        }
        assertTrue(lessons >= 9)
        assertEquals("a1-01/l1", b.nextLesson(Progress())!!.id)
    }

    @Test fun reviewUsesTheLadder() {
        val repo = repo()
        val b = SessionBuilder(repo, Random(2))
        val u = repo.units.first()
        val v = u.vocab.first { !it.fr.contains(' ') }
        val id = ContentRepo.vocabId(v)
        assertTrue(b.fromCard(Card(id, stage = 0)) is Choice)
        assertTrue(b.fromCard(Card(id, stage = 4)) is TypeIn)
        val pid = ContentRepo.phraseId(u.phrases.first())
        assertTrue(b.fromCard(Card(pid, stage = 0)) is Build)
        assertTrue(b.fromCard(Card(pid, stage = 3)) is Say)
        assertNull(b.fromCard(Card("v|does-not-exist")))
        val p = Progress(cards = mapOf(id to Card(id, due = 5), pid to Card(pid, due = 99)))
        assertEquals(1, b.dueCount(p, 10)); assertEquals(1, b.review(p, 10).size)
    }

    @Test fun tefBankAssembles() {
        val repo = repo()
        for (bank in listOf(repo.tefCe, repo.tefCo)) for (item in bank.items) for (q in item.questions) {
            assertTrue(item.id, q.answer in q.options.indices)
        }
        if (repo.tefCe.items.size >= 40) assertEquals(40, TefExam.questionCount(TefExam.assemble(repo.tefCe, false, true, Random(3))))
        assertEquals(7, repo.tefGuide.scoreTable.size)
        assertTrue(repo.resources.groups.isNotEmpty())
    }

    @Test fun reminderPlanSkipsTodayOnceTheGoalIsMet() {
        val offset = 3_600_000L // UTC+1
        val day = 20_000L
        val now = day * 86_400_000L - offset + 10 * 3_600_000L // 10:00 local
        val base = Progress(settings = app.captef.data.Settings(onboarded = true, dailyGoalXp = 50))
        val open = ReminderPlan.plan(base, now, offset, dueCards = 4)
        assertEquals(6, open.size) // 13:00 and 19:30, today and the next two days
        assertEquals(3 * 3600L, open.first().inSeconds)
        assertTrue(open.first().text.contains("4"))
        val met = base.copy(days = mapOf(day to app.captef.data.DayLog(day, xp = 60)))
        assertEquals(4, ReminderPlan.plan(met, now, offset, 0).size)
        val evening = now + 10 * 3_600_000L // 20:00 local: today's slots are past
        assertEquals(4, ReminderPlan.plan(base, evening, offset, 0).size)
        assertTrue(ReminderPlan.plan(base.copy(settings = base.settings.copy(reminders = false)), now, offset, 0).isEmpty())
    }

    @Test fun urlEncoding() {
        assertEquals("https%3A%2F%2Fx.io%2Fa%20b.ipa", urlEncode("https://x.io/a b.ipa"))
        assertEquals("abc-._~", urlEncode("abc-._~"))
    }

    @Test fun accentStripping() {
        assertEquals("eleve a l'ecole, ca", TextUtil.stripAccents("élève à l'école, ça"))
        assertEquals("NOEL", TextUtil.stripAccents("NOËL"))
    }

    @Test fun todayUsesTheLocalOffset() {
        val utcMidnight = 20_000L * 86_400_000L
        assertEquals(19_999L, TextUtil.today(utcMidnight - 1, 0))
        assertEquals(20_000L, TextUtil.today(utcMidnight - 1, 3_600_000L)) // already 00:59 in UTC+1
        assertEquals(19_999L, TextUtil.today(utcMidnight + 1, -3_600_000L)) // still 23:00 in UTC-1
    }

    @Test fun everyUnitTeachesBeforeItTests() {
        val repo = repo()
        val b = SessionBuilder(repo, Random(4))
        for (u in repo.units) {
            val ls = b.lessonsOf(u)
            val learn = ls.filter { it.kind == LessonKind.LEARN }
            assertEquals(u.id, u.grammar.size, learn.size)
            // The unit opens with its whole grammar lesson.
            assertTrue(u.id, ls.take(learn.size).all { it.kind == LessonKind.LEARN })
            for (l in learn) {
                val steps = b.build(l, Progress(), 1)
                assertTrue(l.id, steps.isNotEmpty() && steps.all { it is LessonPage })
            }
            // Every practice session starts by recalling the rule.
            for (l in ls.filter { it.kind == LessonKind.GRAMMAR }) assertTrue(l.id, b.build(l, Progress(), 1).first() is LessonRecap)
        }
    }

    @Test fun lessonsUnlockInOrder() {
        val b = SessionBuilder(repo(), Random(5))
        val all = b.allLessons()
        var p = Progress()
        assertTrue(b.unlocked(all[0], p))
        assertFalse(b.unlocked(all[1], p))
        p = Game.apply(p, SessionResult(SessionKind.LESSON, all[0].id, emptyList(), 30, true), 1).first
        assertTrue(b.unlocked(all[0], p)) // finished lessons stay open
        assertTrue(b.unlocked(all[1], p))
        assertFalse(b.unlocked(all[2], p))
        assertEquals(all[0].id.substringBefore('/'), all[1].id.substringBefore('/'))
    }

    @Test fun exercisesLinkBackToTheirLesson() {
        val repo = repo()
        val b = SessionBuilder(repo, Random(6))
        val u = repo.units.first()
        assertEquals(listOf(u.grammar[0]), b.lessonFor(ContentRepo.drillId(u, 0, 0)))
        assertEquals(u.grammar, b.lessonFor(ContentRepo.phraseId(u.phrases.first())))
        assertTrue(b.lessonFor(ContentRepo.vocabId(u.vocab.first())).isEmpty())
        assertTrue(b.lessonFor(null).isEmpty())
    }

    @Test fun backOnlyTowardsReadingCards() {
        val repo = repo()
        val b = SessionBuilder(repo, Random(8))
        val pages = b.build(b.lesson("a1-01/l1")!!, Progress(), 1)
        val ctl = app.captef.ui.session.SessionController(app.captef.ui.session.SessionSpec(SessionKind.LESSON, "t", pages, "a1-01/l1"), now = { 0L })
        assertFalse(ctl.canGoBack)
        ctl.next(); ctl.next()
        assertTrue(ctl.canGoBack); ctl.back(); assertEquals(1, ctl.index)
        // A practice session: the recap card can be revisited, an answered exercise cannot.
        val practice = b.build(b.lesson("a1-01/g1")!!, Progress(), 1)
        val p2 = app.captef.ui.session.SessionController(app.captef.ui.session.SessionSpec(SessionKind.LESSON, "t", practice, "a1-01/g1"), now = { 0L })
        p2.next()
        assertTrue(p2.canGoBack)
        p2.next()
        assertFalse(p2.canGoBack)
        p2.back(); assertEquals(2, p2.index)
    }

    @Test fun frenchPhrasesInsidePersianStayWhole() {
        val L = "\u2066"; val P = "\u2069"
        val out = TextUtil.isolateRuns("دوستانه: Salut، Ça va ?، Et toi ?. رسمی", rtl = true)
        val n = "\u00A0"
        assertEquals("دوستانه: ${L}Salut$P، ${L}Ça${n}va${n}?$P، ${L}Et${n}toi${n}?$P. رسمی", out)
        // a full French sentence with its own comma stays one block
        assertEquals("می‌گویند ${L}Bonjour madame, tu vas bien ?$P یا", TextUtil.isolateRuns("می‌گویند Bonjour madame, tu vas bien ? یا", true)) // long: may wrap
        // bold markers stay outside the isolate
        assertEquals("به **${L}toi$P** تبدیل", TextUtil.isolateRuns("به **toi** تبدیل", true))
        // guillemets stay Persian punctuation
        assertEquals("به «${L}Et${n}toi${n}?$P» دقت", TextUtil.isolateRuns("به «Et toi ?» دقت", true))
        // elision and verb endings keep their apostrophe and hyphen
        assertEquals("صدادار ${L}m'$P می‌شود: ${L}m'appelle.$P", TextUtil.isolateRuns("صدادار m' می‌شود: m'appelle.", true))
        assertEquals("فعل‌های ${L}-er$P صرف", TextUtil.isolateRuns("فعل‌های -er صرف", true))
        // nothing to do
        assertEquals("فقط فارسی", TextUtil.isolateRuns("فقط فارسی", true))
        assertEquals("Bonjour !", TextUtil.isolateRuns("Bonjour !", false))
        // Persian inside a French line
        assertEquals("Merci (\u2067مرسی$P) !", TextUtil.isolateRuns("Merci (مرسی) !", false))
    }

    @Test fun claudeRequestAndResponse() {
        val body = AiClient.claudeBody("claude-opus-5-5",
            listOf(Msg("system", "persona"), Msg("assistant", "Allô, bonjour ?"), Msg("user", "Bonjour")), 4000, Effort.LOW).toString()
        assertTrue(body.contains("\"system\":\"persona\""))
        assertTrue(body.contains("\"fallbacks\":\"default\""))
        assertTrue(body.contains("\"effort\":\"low\""))
        assertFalse(body.contains("temperature"))
        // The conversation must start with a user turn.
        assertTrue(body.indexOf("\"role\":\"user\"") < body.indexOf("\"role\":\"assistant\""))
        assertFalse(AiClient.claudeBody("claude-haiku-5-5", listOf(Msg("user", "x")), 100, Effort.LOW).toString().contains("fallbacks"))
        assertEquals("claude-opus-5-5", AiClient.resolveClaudeModel("~google/gemini-flash-latest"))
        assertEquals("claude-haiku-5-5", AiClient.resolveClaudeModel("claude-haiku-5-5"))

        val ok = """{"type":"message","content":[{"type":"thinking","thinking":"","signature":"x"},{"type":"text","text":"Salut"},{"type":"text","text":" !"}],"stop_reason":"end_turn"}"""
        assertEquals("Salut !", AiClient.parseClaude(200, ok))
        val refused = """{"type":"message","content":[],"stop_reason":"refusal"}"""
        assertThrows(AiException::class.java) { AiClient.parseClaude(200, refused) }
        val bad = """{"type":"error","error":{"type":"authentication_error","message":"invalid x-api-key"}}"""
        val e = assertThrows(AiException::class.java) { AiClient.parseClaude(401, bad) }
        assertTrue(e.message!!.contains("کلید Claude"))
    }

    @Test fun openRouterRequestAndResponse() {
        val body = AiClient.openRouterBody("google/gemma-4-31b-it:free", listOf(Msg("system", "s"), Msg("user", "lis", "UklGRg==")), 3000).toString()
        assertTrue(body.contains("\"input_audio\":{\"data\":\"UklGRg==\",\"format\":\"wav\"}"))
        assertTrue(body.contains("\"max_tokens\":3000"))
        val ok = """{"choices":[{"message":{"role":"assistant","content":"<think>hmm</think>{\"score\":80}"}}]}"""
        assertEquals("{\"score\":80}", AiClient.parseOpenRouter(200, ok))
        val e = assertThrows(AiException::class.java) { AiClient.parseOpenRouter(402, """{"error":{"message":"Insufficient credits"}}""") }
        assertTrue(e.message!!.contains(":free"))
        val models = AiClient.parseModels("""{"data":[
            {"id":"nvidia/x-omni:free","name":"X","architecture":{"input_modalities":["text","audio"],"output_modalities":["text"]},"pricing":{"prompt":"0","completion":"0"}},
            {"id":"paid/y","name":"Y","architecture":{"input_modalities":["text"],"output_modalities":["text"]},"pricing":{"prompt":"0.000002","completion":"0.00001"}},
            {"id":"img/z","name":"Z","architecture":{"input_modalities":["text"],"output_modalities":["image"]},"pricing":{"prompt":"0","completion":"0"}}]}""")
        assertEquals(listOf("nvidia/x-omni:free", "paid/y"), models.map { it.id })
        assertTrue(models[0].audio && models[0].free); assertFalse(models[1].free); assertEquals(2.0, models[1].inPrice, 1e-9)
    }

    @Test fun geminiRequestAndResponse() {
        val body = AiClient.geminiBody(listOf(Msg("system", "sys"), Msg("assistant", "Allô ?"), Msg("user", "lis", "UklGRg==")), 4000).toString()
        assertTrue(body.contains("\"systemInstruction\":{\"parts\":[{\"text\":\"sys\"}]}"))
        assertTrue(body.contains("\"inlineData\":{\"mimeType\":\"audio/wav\",\"data\":\"UklGRg==\"}"))
        assertTrue(body.contains("\"role\":\"model\""))
        assertTrue(body.indexOf("\"role\":\"user\"") < body.indexOf("\"role\":\"model\""))
        val ok = """{"candidates":[{"content":{"role":"model","parts":[{"text":"thinking...","thought":true},{"text":"{\"score\":72}"}]},"finishReason":"STOP"}]}"""
        assertEquals("{\"score\":72}", AiClient.parseGemini(200, ok))
        val bad = """{"error":{"code":400,"message":"API key not valid. Please pass a valid API key.","status":"INVALID_ARGUMENT"}}"""
        val e = assertThrows(AiException::class.java) { AiClient.parseGemini(400, bad) }
        assertTrue(e.message!!.contains("کلید Gemini"))
        assertTrue(AiClient.geminiError(429, """{"error":{"code":429,"status":"RESOURCE_EXHAUSTED","message":"Quota exceeded"}}""").contains("سهمیه"))
    }

    @Test fun keyDetectionAndOpenRouterPkce() {
        assertEquals("AIzaSyA1234567890abcdefghijklmnopqrstu", app.captef.ai.ProviderId.GEMINI.findKey("key: AIzaSyA1234567890abcdefghijklmnopqrstu\n"))
        assertEquals("sk-ant-api03-abcdefghijklmnopqrstuvwxyz", app.captef.ai.ProviderId.CLAUDE.findKey(" sk-ant-api03-abcdefghijklmnopqrstuvwxyz "))
        assertNull(app.captef.ai.ProviderId.OPENAI.findKey("sk-ant-api03-abcdefghijklmnopqrstuvwxyz"))
        assertEquals("sk-proj-abcdefghijklmnopqrstuvwxyz", app.captef.ai.ProviderId.OPENAI.findKey("sk-proj-abcdefghijklmnopqrstuvwxyz"))
        assertEquals("sk-or-v1-0123456789abcdef0123456789", app.captef.ai.ProviderId.OPENROUTER.findKey("sk-or-v1-0123456789abcdef0123456789"))
        assertNull(app.captef.ai.ProviderId.GEMINI.findKey("hello"))
        // AI Studio "auth keys" (since May 2026) and unknown single-token formats.
        assertEquals("AQ.Ab8RN6Lx_fake-key.0123456789abcdefXYZ", app.captef.ai.ProviderId.GEMINI.findKey("AQ.Ab8RN6Lx_fake-key.0123456789abcdefXYZ"))
        assertEquals("AQ.Ab8RN6Lx_fake0123456789abcdef", app.captef.ai.ProviderId.GEMINI.findKey("Your key: AQ.Ab8RN6Lx_fake0123456789abcdef"))
        assertEquals("Zz0123456789abcdefghijklmnopqrstuv", app.captef.ai.ProviderId.GEMINI.findKey(" Zz0123456789abcdefghijklmnopqrstuv\n"))
        assertNull(app.captef.ai.ProviderId.GEMINI.findKey("sk-ant-api03-abcdefghijklmnopqrstuvwxyz0123"))
        assertNull(app.captef.ai.ProviderId.GEMINI.findKey("https://aistudio.google.com/apikey?x=0123456789abcdefghijklmnop"))

        assertEquals("PyN0f1fd-lbU6kr2XWla1rLW-iu2Ty0w-q_zQM2pLxE", app.captef.ai.OpenRouterAuth.challenge("dBjftJeZ4CVP-mJ92K-ITnHyKtSqbhnbcYEEXBAI"))
        val auth = app.captef.ai.OpenRouterAuth(AppContainer.httpClient())
        val url = auth.start()
        assertTrue(url.startsWith("https://openrouter.ai/auth?callback_url=captef%3A%2F%2Fauth%2Fopenrouter&code_challenge="))
        assertTrue(url.contains("code_challenge_method=S256") && auth.pending)
        runBlocking {
            assertNull(auth.complete("https://example.com/?code=x"))
            assertTrue(auth.complete("captef://auth/openrouter?code=abc&state=wrong")!!.isFailure)
            assertTrue(auth.complete("captef://auth/openrouter?error=access_denied")!!.isFailure)
        }
        val body = AiClient.openAiBody("gpt-audio-mini", listOf(Msg("user", "x")), 500).toString()
        assertTrue(body.contains("\"max_completion_tokens\":500") && !body.contains("\"max_tokens\""))
    }
}
