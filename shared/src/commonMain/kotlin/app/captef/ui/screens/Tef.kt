package app.captef.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.captef.LocalApp
import app.captef.PlatformBackHandler
import app.captef.ai.Feedback
import app.captef.ai.Msg
import app.captef.data.TefAttempt
import app.captef.data.TefItem
import app.captef.data.TefSpeakingPrompt
import app.captef.data.TefWritingPrompt
import app.captef.domain.*
import app.captef.ui.LocalNav
import app.captef.ui.Screen
import app.captef.ui.components.*
import app.captef.ui.session.*
import app.captef.ui.theme.LocalExtra
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

@Composable
fun TefTab() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val p by app.store.state.collectAsStateWithLifecycle()
    val ce = app.content.tefCe
    val co = app.content.tefCo
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("TEF Canada", style = MaterialTheme.typography.headlineSmall)
        Text("قالب فعلی آزمون (از ۱۱ دسامبر ۲۰۲۳)", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PracticeCard("🧭", "راهنمای آزمون و راهبردها", "ساختار هر بخش، زمان‌بندی، تله‌ها و معیارهای نمره", app.content.tefGuide.sections.isNotEmpty()) { nav.push(Screen.TefGuide) }
        PracticeCard("📊", "جدول نمره و NCLC", "هر سطح NCLC چه نمره‌ای می‌خواهد", app.content.tefGuide.scoreTable.isNotEmpty()) { nav.push(Screen.TefScores) }

        Text("📖 درک مطلب (Compréhension écrite)", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        PracticeCard("⏱", "آزمون کوتاه · ۱۰ سؤال", "حدود ۱۵ دقیقه، با ترتیب و انواع سؤال آزمون واقعی", ce.items.isNotEmpty()) { nav.push(Screen.TefExam(false, false)) }
        PracticeCard("🏁", "شبیه‌ساز کامل · ۴۰ سؤال در ۶۰ دقیقه", "مثل روز آزمون؛ جابه‌جایی بین سؤال‌ها آزاد است", ce.items.size >= 20) { nav.push(Screen.TefExam(false, true)) }
        KindChips(TefExam.kinds(ce)) { nav.push(Screen.TefExam(false, false, it)) }

        Text("🎧 درک شنیداری (Compréhension orale)", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        PracticeCard("⏱", "آزمون کوتاه · ۱۰ سؤال", "هر صدا فقط یک بار پخش می‌شود و برگشت ندارد", co.items.isNotEmpty()) { nav.push(Screen.TefExam(true, false)) }
        PracticeCard("🏁", "شبیه‌ساز کامل · حدود ۴۰ سؤال", "یک‌بار شنیدن، بدون بازگشت؛ دقیقاً مثل آزمون", co.items.size >= 20) { nav.push(Screen.TefExam(true, true)) }
        KindChips(TefExam.kinds(co)) { nav.push(Screen.TefExam(true, false, it)) }

        Text("✍️ بیان نوشتاری (Expression écrite)", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        PracticeCard("📰", "بخش A · ادامه‌ی خبر", "۲۵ دقیقه، حداقل ۸۰ کلمه", app.content.tefEe.prompts.any { it.section == "A" }) { nav.push(Screen.TefWritingList("A")) }
        PracticeCard("✉️", "بخش B · نامه به روزنامه", "۳۵ دقیقه، حداقل ۲۰۰ کلمه، دست‌کم ۳ استدلال", app.content.tefEe.prompts.any { it.section == "B" }) { nav.push(Screen.TefWritingList("B")) }

        Text("🗣️ بیان شفاهی (Expression orale)", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        PracticeCard("📞", "بخش A · کسب اطلاعات", "۵ دقیقه، تماس رسمی (vous)، حدود ۱۰ سؤال", app.content.tefEo.prompts.any { it.section == "A" }) { nav.push(Screen.TefSpeakingList("A")) }
        PracticeCard("🤝", "بخش B · قانع کردن دوست", "۱۰ دقیقه، دوستانه (tu)، پاسخ به مخالفت‌ها", app.content.tefEo.prompts.any { it.section == "B" }) { nav.push(Screen.TefSpeakingList("B")) }

        if (p.tef.isNotEmpty()) {
            Text("آخرین تمرین‌ها", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            SectionCard {
                p.tef.takeLast(6).reversed().forEach { a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(a.kind, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(if (a.total > 0) "${faNum(a.correct)} از ${faNum(a.total)}" else a.note, style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun KindChips(kinds: List<String>, onPick: (String) -> Unit) {
    if (kinds.isEmpty()) return
    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        kinds.forEach { k -> AssistChip(onClick = { onPick(k) }, label = { Text(TefExam.kindFa(k), style = MaterialTheme.typography.labelMedium) }) }
    }
}

@Composable
fun TefGuideScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    Page("راهنمای TEF Canada", onBack = nav::pop) {
        app.content.tefGuide.sections.forEach { s ->
            SectionCard(Modifier.padding(vertical = 6.dp)) {
                Text("${s.emoji} ${s.title}", style = MaterialTheme.typography.titleMedium)
                s.facts.forEach { Bullet(it, mark = "▪") }
                if (s.body.isNotBlank()) s.body.split("\n").filter { it.isNotBlank() }.forEach {
                    AutoText(it, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                }
                if (s.tips.isNotEmpty()) {
                    Text("راهبردها", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    s.tips.forEach { Bullet(it, mark = "→") }
                }
            }
        }
    }
}

@Composable
fun TefScoresScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val extra = LocalExtra.current
    Page("نمره و NCLC", onBack = nav::pop) {
        Text("حداقل نمره (از ۶۹۹) برای هر سطح NCLC — آزمون‌های از ۱۱ دسامبر ۲۰۲۳ به بعد.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(10.dp))
        SectionCard(padding = 8.dp) {
            Ltr {
                Column {
                    Row(Modifier.fillMaxWidth().padding(8.dp)) {
                        listOf("NCLC", "CO 🎧", "CE 📖", "EE ✍️", "EO 🗣️").forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.Center) }
                    }
                    app.content.tefGuide.scoreTable.sortedByDescending { it.nclc }.forEach { r ->
                        Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.small)
                            .background(if (r.nclc == 7) extra.successContainer else androidx.compose.ui.graphics.Color.Transparent).padding(8.dp)) {
                            listOf(r.nclc, r.co, r.ce, r.ee, r.eo).forEachIndexed { i, v ->
                                Text(v.toString(), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, fontWeight = if (i == 0) FontWeight.Bold else null)
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Banner("هدف این برنامه ردیف سبز است: NCLC 7 در هر چهار مهارت.", extra.successContainer, extra.success)
        Spacer(Modifier.height(10.dp))
        app.content.tefGuide.sections.firstOrNull { it.id == "scores" }?.let { s ->
            s.facts.forEach { Bullet(it, mark = "▪") }
            s.tips.forEach { Bullet(it, mark = "→") }
        }
    }
}

// ---------- reading / listening exam ----------

@Composable
fun TefExamScreen(listening: Boolean, full: Boolean, kind: String?) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val extra = LocalExtra.current
    val bank = if (listening) app.content.tefCo else app.content.tefCe
    val items = remember { if (kind != null) TefExam.byKind(bank, kind) else TefExam.assemble(bank, listening, full) }
    val flat = remember { items.flatMapIndexed { ii, it -> it.questions.indices.map { qi -> ii to qi } } }
    val answers = remember { mutableStateListOf<Int>().apply { repeat(flat.size) { add(-1) } } }
    var index by remember { mutableIntStateOf(0) }
    var finished by remember { mutableStateOf(false) }
    var confirm by remember { mutableStateOf(false) }
    val totalSeconds = remember { if (kind == null && full && !listening) TefExam.CE_FULL_MINUTES * 60 else if (!listening) flat.size * 90 else 0 }
    var left by remember { mutableIntStateOf(totalSeconds) }
    val speaking by app.tts.speaking.collectAsStateWithLifecycle()
    val played = remember { mutableStateListOf<Int>() }
    val label = (if (listening) "شنیداری" else "درک مطلب") + " · " + (kind?.let { TefExam.kindFa(it) } ?: if (full) "کامل" else "کوتاه")

    fun finish() {
        if (finished) return
        app.tts.stop()
        finished = true
        val byLevel = HashMap<String, Pair<Int, Int>>()
        val ans = flat.mapIndexed { i, (ii, qi) ->
            val ok = answers[i] == items[ii].questions[qi].answer
            val lv = items[ii].level
            byLevel[lv] = (byLevel[lv] ?: (0 to 0)).let { (c, t) -> (c + if (ok) 1 else 0) to (t + 1) }
            Answer(null, if (listening) Skill.CO else Skill.CE, if (ok) Verdict.CORRECT else Verdict.WRONG)
        }
        val r = SessionResult(SessionKind.TEF, null, ans, (totalSeconds - left).coerceAtLeast(0), true)
        app.store.update { p ->
            Game.apply(p, r, TextUtil.today()).first.let {
                it.copy(tef = (it.tef + TefAttempt(TextUtil.today(), label, r.correct, r.total, byLevel.mapValues { e -> "${e.value.first}/${e.value.second}" })).takeLast(60))
            }
        }
    }

    DisposableEffect(Unit) { onDispose { app.tts.stop() } }
    PlatformBackHandler { if (finished) nav.pop() else confirm = true }
    if (totalSeconds > 0) LaunchedEffect(finished) { while (!finished && left > 0) { delay(1000); left -= 1 }; if (!finished && left <= 0) finish() }
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text("پایان آزمون؟") },
        text = { Text("می‌توانی همین حالا نتیجه را ببینی یا بدون ثبت خارج شوی.") },
        confirmButton = { TextButton(onClick = { confirm = false; finish() }) { Text("دیدن نتیجه") } },
        dismissButton = { TextButton(onClick = { confirm = false; nav.pop() }) { Text("خروج بدون ثبت") } })

    if (flat.isEmpty()) { Page(label, onBack = nav::pop) { Text("هنوز سؤالی برای این بخش موجود نیست.") }; return }

    if (finished) {
        val correct = flat.indices.count { answers[it] == items[flat[it].first].questions[flat[it].second].answer }
        val byLevel = flat.indices.groupBy { items[flat[it].first].level }.mapValues { (_, idx) ->
            idx.count { answers[it] == items[flat[it].first].questions[flat[it].second].answer } to idx.size
        }
        Page("نتیجه · $label", onBack = nav::pop) {
            SectionCard(color = MaterialTheme.colorScheme.primaryContainer) {
                Text("${faNum(correct)} از ${faNum(flat.size)}", Modifier.fillMaxWidth(), style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                Text("${faNum(correct * 100 / flat.size)}٪ پاسخ درست", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                byLevel.entries.sortedBy { it.key }.forEach { (lv, pr) -> Text("سطح $lv: ${faNum(pr.first)} از ${faNum(pr.second)}", Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium) }
            }
            val ready = TefExam.readiness(byLevel)
            if (ready.isNotBlank()) { Spacer(Modifier.height(8.dp)); Banner(ready, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) }
            Text("نمره‌ی واقعی آزمون با ضریب دشواری هر سؤال حساب می‌شود؛ درصد بالا فقط یک نشانه است.", Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("مرور پاسخ‌ها", style = MaterialTheme.typography.titleMedium)
            flat.forEachIndexed { i, (ii, qi) ->
                val item = items[ii]; val q = item.questions[qi]; val ok = answers[i] == q.answer
                SectionCard(Modifier.padding(vertical = 5.dp), padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${faNum(i + 1)}. ${TefExam.kindFa(item.kind)}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(if (ok) "✓" else "✗", color = if (ok) extra.success else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleLarge)
                    }
                    if (qi == 0) {
                        if (listening) {
                            LinesPlayer(item.script, Modifier.padding(vertical = 6.dp), label = "دوباره بشنو")
                            item.script.forEach { ln -> Fr(ln.fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium); if (ln.fa.isNotBlank()) AutoText(ln.fa, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        } else Fr(item.text, Modifier.fillMaxWidth().padding(vertical = 6.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                    AutoText(q.q, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.titleSmall)
                    if (!ok && answers[i] >= 0) AutoText("پاسخ تو: ${q.options[answers[i]]}", Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    AutoText("پاسخ درست: ${q.options[q.answer]}", Modifier.fillMaxWidth(), color = extra.success, style = MaterialTheme.typography.bodyMedium)
                    if (q.why.isNotBlank()) AutoText(q.why, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        return
    }

    val (ii, qi) = flat[index]
    val item = items[ii]
    val q = item.questions[qi]
    if (listening) LaunchedEffect(ii) { if (ii !in played) { played.add(ii); delay(600); app.tts.speakLines(item.script) } }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        TopBar(label, onBack = { confirm = true }) {
            if (totalSeconds > 0) Pill("${faNum(left / 60)}:${faNum(left % 60).padStart(2, '۰')}", Modifier.padding(end = 12.dp),
                color = if (left < 120) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant)
        }
        Bar((index + 1f) / flat.size, Modifier.padding(horizontal = 16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text("سؤال ${faNum(index + 1)} از ${faNum(flat.size)} · ${TefExam.kindFa(item.kind)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            if (listening) {
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.primaryContainer).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (speaking) "🔊" else "🎧", fontSize = 28.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(if (speaking) "در حال پخش… (فقط یک بار)" else "پخش تمام شد؛ پاسخ را انتخاب کن", style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
                }
            } else {
                SectionCard(padding = 12.dp) {
                    if (item.title.isNotBlank()) Fr(item.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                    Fr(item.text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(12.dp))
            AutoText(q.q, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            q.options.forEachIndexed { i, o -> OptionCard(o, if (answers[index] == i) 1 else 0) { answers[index] = i } }
        }
        Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (!listening && index > 0) SecondaryButton("قبلی", Modifier.weight(1f)) { index -= 1 }
            PrimaryButton(if (index == flat.lastIndex) "پایان و نتیجه" else "بعدی", Modifier.weight(2f), enabled = !listening || answers[index] >= 0) {
                if (index == flat.lastIndex) finish() else { if (listening && flat[index + 1].first != ii) app.tts.stop(); index += 1 }
            }
        }
    }
}

// ---------- writing ----------

@Composable
fun TefWritingListScreen(section: String) {
    val app = LocalApp.current
    val nav = LocalNav.current
    Page(if (section == "A") "بخش A · ادامه‌ی خبر" else "بخش B · نامه به روزنامه", onBack = nav::pop) {
        app.content.tefEe.prompts.filter { it.section == section }.forEachIndexed { i, pr ->
            SectionCard(Modifier.padding(vertical = 5.dp), onClick = { nav.push(Screen.TefWriting(pr)) }, padding = 14.dp) {
                Fr("${i + 1}. ${pr.title.ifBlank { pr.prompt.take(60) }}", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall)
                Fr(pr.prompt, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
fun Countdown(seconds: Int, running: Boolean, modifier: Modifier = Modifier): Int {
    var left by remember { mutableIntStateOf(seconds) }
    LaunchedEffect(running) { while (running && left > 0) { delay(1000); left -= 1 } }
    Pill("⏱ ${faNum(left / 60)}:${faNum(left % 60).padStart(2, '۰')}", modifier,
        color = if (left == 0) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant)
    return left
}

@Composable
fun TefWritingScreen(pr: TefWritingPrompt) {
    val app = LocalApp.current
    val nav = LocalNav.current
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var help by remember { mutableStateOf(false) }
    val consigne = if (pr.section == "A") "Voici le début d'un article de presse. Terminez cet article en ajoutant à la suite un texte de 80 mots minimum, en faisant plusieurs paragraphes."
    else "Vous avez lu dans un journal l'affirmation suivante. Écrivez une lettre au journal pour dire ce que vous en pensez (200 mots minimum). Développez au moins 3 arguments pour défendre votre point de vue."
    fun leave() {
        val words = TextUtil.wordCount(value.text)
        if (words >= pr.minWords / 2) app.store.update { p ->
            val r = SessionResult(SessionKind.TEF, null, listOf(Answer(null, Skill.EE, Verdict.CORRECT)), 0, true)
            Game.apply(p, r, TextUtil.today()).first.let { it.copy(tef = (it.tef + TefAttempt(TextUtil.today(), "نوشتاری ${pr.section}", note = "${faNum(words)} کلمه")).takeLast(60)) }
        }
        nav.pop()
    }
    PlatformBackHandler { leave() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding()) {
        TopBar("نوشتاری · بخش ${pr.section}", onBack = ::leave) { Countdown(pr.minutes * 60, true, Modifier.padding(end = 12.dp)) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Fr(consigne, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                if (pr.title.isNotBlank() && pr.section == "A") Fr(pr.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
                Fr(if (pr.section == "B") "« ${pr.prompt} »" else pr.prompt, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            }
            TextButton(onClick = { help = !help }) { Text(if (help) "بستن راهنما" else "راهنما: توضیح فارسی، نقشه و عبارت‌های مفید") }
            if (help) {
                AutoText(pr.fa, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium)
                pr.plan.forEach { Bullet(it, mark = "→") }
                pr.useful.forEach { ExampleRow(it.fr, it.fa) }
            }
            Spacer(Modifier.height(8.dp))
            WritingWorkspace(pr.prompt, pr.minWords, pr.model, emptyList(), "B2", pr.section, value, { value = it })
        }
    }
}

// ---------- speaking ----------

@Composable
fun TefSpeakingListScreen(section: String) {
    val app = LocalApp.current
    val nav = LocalNav.current
    Page(if (section == "A") "بخش A · کسب اطلاعات" else "بخش B · قانع کردن دوست", onBack = nav::pop) {
        app.content.tefEo.prompts.filter { it.section == section }.forEachIndexed { i, pr ->
            SectionCard(Modifier.padding(vertical = 5.dp), onClick = { nav.push(Screen.TefSpeaking(pr)) }, padding = 14.dp) {
                Fr("${i + 1}. ${pr.title}", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall)
                Fr(pr.document.lineSequence().firstOrNull().orEmpty(), Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

/** Voice (or typed) conversation with the AI playing a role; returns the transcript through [turns]. */
@Composable
fun Conversation(system: String, opening: String, turns: MutableList<Msg>, enabled: Boolean = true) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val p by app.store.state.collectAsStateWithLifecycle()
    var listening by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var typed by remember { mutableStateOf(TextFieldValue("")) }

    LaunchedEffect(Unit) { if (turns.isEmpty()) { turns.add(Msg("assistant", opening)); app.tts.speak(opening) } }

    fun send(text: String) {
        if (text.isBlank() || busy) return
        turns.add(Msg("user", text.trim())); busy = true; error = ""
        scope.launch {
            app.tutor.reply(system, turns.toList()).onSuccess { turns.add(Msg("assistant", it.trim())); app.tts.speak(it.replace("✔", "")) }
                .onFailure { error = it.message ?: "خطا" }
            busy = false
        }
    }
    val start = rememberMic(speech = true, onDenied = { error = "اجازه‌ی میکروفون و تشخیص گفتار لازم است؛ می‌توانی تایپ هم بکنی." }) {
        app.tts.stop(); error = ""; partial = ""; listening = true
        app.stt.listen(p.settings.accent, { partial = it }, { alts -> listening = false; alts.firstOrNull()?.let { send(it) } ?: run { error = "چیزی نشنیدم؛ دوباره بگو." } }, { listening = false; error = it })
    }
    Column(Modifier.fillMaxWidth()) {
        turns.forEach { m ->
            val mine = m.role == "user"
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (mine) Arrangement.Start else Arrangement.End) {
                Box(Modifier.widthIn(max = 300.dp).clip(MaterialTheme.shapes.medium)
                    .background(if (mine) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface).padding(10.dp)) {
                    Fr(m.text, style = MaterialTheme.typography.bodyLarge)
                }
            }
        }
        if (busy) Text("…", Modifier.padding(8.dp), style = MaterialTheme.typography.titleLarge)
        if (error.isNotBlank()) AutoText(error, Modifier.fillMaxWidth().padding(vertical = 4.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (enabled) {
            Spacer(Modifier.height(8.dp))
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (app.stt.available) {
                    MicButton(listening, { if (listening) app.stt.stop() else if (!busy) start() })
                    Text(if (listening) partial.ifBlank { "دارم گوش می‌کنم…" } else "بزن و به فرانسه جواب بده", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Top) {
                    FrenchField(typed, { typed = it }, Modifier.weight(1f), placeholder = "یا تایپ کن…", onDone = { send(typed.text); typed = TextFieldValue("") })
                    Spacer(Modifier.width(8.dp))
                    SecondaryButton("ارسال") { send(typed.text); typed = TextFieldValue("") }
                }
            }
        }
    }
}

@Composable
fun TefSpeakingScreen(pr: TefSpeakingPrompt) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    var stage by remember { mutableIntStateOf(0) } // 0 prepare, 1 talk, 2 debrief
    val turns = remember { mutableStateListOf<Msg>() }
    var feedback by remember { mutableStateOf<Feedback?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    val ai = app.tutor.configured
    DisposableEffect(Unit) { onDispose { app.tts.stop(); app.stt.stop() } }

    fun debrief() {
        app.tts.stop(); app.stt.stop(); stage = 2
        val said = turns.count { it.role == "user" }
        app.store.update { p ->
            val r = SessionResult(SessionKind.TEF, null, listOf(Answer(null, Skill.EO, Verdict.CORRECT)), 0, true)
            Game.apply(p, r, TextUtil.today()).first.let { it.copy(tef = (it.tef + TefAttempt(TextUtil.today(), "شفاهی ${pr.section}", note = if (ai) "${faNum(said)} نوبت" else "تمرین")).takeLast(60)) }
        }
        if (ai && said >= 2) {
            loading = true
            scope.launch {
                val transcript = turns.joinToString("\n") { (if (it.role == "user") "Candidat : " else "Examinateur : ") + it.text }
                app.tutor.evaluateSpeaking(pr.document + "\n" + pr.prompt, transcript, "B2", pr.section).onSuccess { feedback = it }.onFailure { error = it.message ?: "خطا" }
                loading = false
            }
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding()) {
        TopBar("شفاهی · بخش ${pr.section}", onBack = nav::pop) { if (stage == 1) Countdown(pr.minutes * 60, true, Modifier.padding(end = 12.dp)) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) { Fr(pr.document, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge) }
            Spacer(Modifier.height(8.dp))
            Fr(pr.prompt, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (stage == 0) {
                AutoText(pr.fa, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Banner(if (pr.section == "A") "رسمی حرف بزن (vous). حدود ده سؤال متنوع بپرس و هر جا جواب ناقص بود، توضیح بیشتر بخواه."
                else "دوستانه حرف بزن (tu). اول آگهی را معرفی کن، بعد قانعش کن؛ دوستت مدام مخالفت می‌کند.", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                Spacer(Modifier.height(12.dp))
                PrimaryButton(if (ai) "شروع مکالمه با آزمونگر هوشمند" else "شروع تمرین (بدون هوش مصنوعی)") { stage = 1 }
                if (!ai) Text("با کلید هوش مصنوعی (Gemini، OpenRouter یا Claude)، هوش مصنوعی نقش آزمونگر را بازی می‌کند و در پایان ارزیابی می‌دهد.", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (stage >= 1 && ai) {
                Spacer(Modifier.height(10.dp))
                Conversation(app.tutor.examinerSystem(pr.section, pr.document, pr.prompt), if (pr.section == "A") "Allô, bonjour ?" else "Salut ! Alors, quoi de neuf ?", turns, enabled = stage == 1)
            }
            if (stage == 1 && !ai) {
                Spacer(Modifier.height(10.dp))
                Text("بلند تمرین کن. ${if (pr.section == "B") "هر مخالفت را بزن تا پخش شود و جوابش را بده:" else "ده سؤال متنوع بپرس؛ بعد با نمونه‌ها مقایسه کن."}", style = MaterialTheme.typography.bodyMedium)
                pr.objections.forEach { ExampleRow(it, "") }
            }
            if (stage == 1) { Spacer(Modifier.height(12.dp)); PrimaryButton("پایان و جمع‌بندی", color = MaterialTheme.colorScheme.secondary) { debrief() } }
            if (stage == 2) {
                Spacer(Modifier.height(10.dp))
                if (loading) Loading("در حال ارزیابی مکالمه…")
                if (error.isNotBlank()) AutoText(error, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                feedback?.let { FeedbackView(it) }
                Spacer(Modifier.height(10.dp))
                Text(if (pr.section == "A") "نمونه‌ی سؤال‌ها" else "نمونه‌ی استدلال‌ها", style = MaterialTheme.typography.titleMedium)
                pr.model.forEach { ExampleRow(it, "") }
                if (pr.objections.isNotEmpty()) { Text("مخالفت‌های محتمل", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium); pr.objections.forEach { ExampleRow(it, "") } }
                if (pr.useful.isNotEmpty()) { Text("عبارت‌های مفید", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium); pr.useful.forEach { ExampleRow(it.fr, it.fa) } }
                Spacer(Modifier.height(12.dp))
                PrimaryButton("بازگشت") { nav.pop() }
            }
        }
    }
}
