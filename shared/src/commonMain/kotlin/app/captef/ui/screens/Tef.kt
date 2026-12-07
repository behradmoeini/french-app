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
import app.captef.i18n.tr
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
        Text(tr("قالب فعلی آزمون (از ۱۱ دسامبر ۲۰۲۳)", "Current exam format (since 11 December 2023)", "现行考试形式（自 2023 年 12 月 11 日起）"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PracticeCard("🧭", tr("راهنمای آزمون و راهبردها", "Exam guide and strategies", "考试指南与策略"), tr("ساختار هر بخش، زمان‌بندی، تله‌ها و معیارهای نمره", "Each section's format, timing, traps and scoring criteria", "各部分结构、时间安排、陷阱和评分标准"), app.content.tefGuide.sections.isNotEmpty()) { nav.push(Screen.TefGuide) }
        PracticeCard("📊", tr("جدول نمره و NCLC", "Scores and NCLC", "分数与 NCLC 对照表"), tr("هر سطح NCLC چه نمره‌ای می‌خواهد", "The score each NCLC level needs", "每个 NCLC 等级所需的分数"), app.content.tefGuide.scoreTable.isNotEmpty()) { nav.push(Screen.TefScores) }

        Text(tr("📖 درک مطلب (Compréhension écrite)", "📖 Reading (Compréhension écrite)", "📖 阅读理解（Compréhension écrite）"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        PracticeCard("⏱", tr("آزمون کوتاه · ۱۰ سؤال", "Short test · 10 questions", "小测验 · 10 题"), tr("حدود ۱۵ دقیقه، با ترتیب و انواع سؤال آزمون واقعی", "About 15 minutes, with the real exam's question order and types", "约 15 分钟，题目顺序和题型与真实考试一致"), ce.items.isNotEmpty()) { nav.push(Screen.TefExam(false, false)) }
        PracticeCard("🏁", tr("شبیه‌ساز کامل · ۴۰ سؤال در ۶۰ دقیقه", "Full simulator · 40 questions in 60 minutes", "完整模拟 · 60 分钟 40 题"), tr("مثل روز آزمون؛ جابه‌جایی بین سؤال‌ها آزاد است", "Like exam day. You can move freely between questions", "与考试当天一样，可在题目之间自由切换"), ce.items.size >= 20) { nav.push(Screen.TefExam(false, true)) }
        KindChips(TefExam.kinds(ce)) { nav.push(Screen.TefExam(false, false, it)) }

        Text(tr("🎧 درک شنیداری (Compréhension orale)", "🎧 Listening (Compréhension orale)", "🎧 听力理解（Compréhension orale）"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        PracticeCard("⏱", tr("آزمون کوتاه · ۱۰ سؤال", "Short test · 10 questions", "小测验 · 10 题"), tr("هر صدا فقط یک بار پخش می‌شود و برگشت ندارد", "Each recording plays only once, with no going back", "每段音频只播放一次，不能返回"), co.items.isNotEmpty()) { nav.push(Screen.TefExam(true, false)) }
        PracticeCard("🏁", tr("شبیه‌ساز کامل · حدود ۴۰ سؤال", "Full simulator · about 40 questions", "完整模拟 · 约 40 题"), tr("یک‌بار شنیدن، بدون بازگشت؛ دقیقاً مثل آزمون", "One listen, no going back, just like the exam", "只听一遍，不能返回，和考试完全一样"), co.items.size >= 20) { nav.push(Screen.TefExam(true, true)) }
        KindChips(TefExam.kinds(co)) { nav.push(Screen.TefExam(true, false, it)) }

        Text(tr("✍️ بیان نوشتاری (Expression écrite)", "✍️ Writing (Expression écrite)", "✍️ 书面表达（Expression écrite）"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        PracticeCard("📰", tr("بخش A · ادامه‌ی خبر", "Section A · Continue a news story", "A 部分 · 续写新闻"), tr("۲۵ دقیقه، حداقل ۸۰ کلمه", "25 minutes, at least 80 words", "25 分钟，至少 80 词"), app.content.tefEe.prompts.any { it.section == "A" }) { nav.push(Screen.TefWritingList("A")) }
        PracticeCard("✉️", tr("بخش B · نامه به روزنامه", "Section B · Letter to a newspaper", "B 部分 · 给报社写信"), tr("۳۵ دقیقه، حداقل ۲۰۰ کلمه، دست‌کم ۳ استدلال", "35 minutes, at least 200 words and 3 arguments", "35 分钟，至少 200 词、3 个论点"), app.content.tefEe.prompts.any { it.section == "B" }) { nav.push(Screen.TefWritingList("B")) }

        Text(tr("🗣️ بیان شفاهی (Expression orale)", "🗣️ Speaking (Expression orale)", "🗣️ 口语表达（Expression orale）"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        PracticeCard("📞", tr("بخش A · کسب اطلاعات", "Section A · Getting information", "A 部分 · 获取信息"), tr("۵ دقیقه، تماس رسمی (vous)، حدود ۱۰ سؤال", "5 minutes, formal call (vous), about 10 questions", "5 分钟，正式通话（vous），约 10 个问题"), app.content.tefEo.prompts.any { it.section == "A" }) { nav.push(Screen.TefSpeakingList("A")) }
        PracticeCard("🤝", tr("بخش B · قانع کردن دوست", "Section B · Convincing a friend", "B 部分 · 说服朋友"), tr("۱۰ دقیقه، دوستانه (tu)، پاسخ به مخالفت‌ها", "10 minutes, informal (tu), answering objections", "10 分钟，非正式（tu），回应反对意见"), app.content.tefEo.prompts.any { it.section == "B" }) { nav.push(Screen.TefSpeakingList("B")) }

        if (p.tef.isNotEmpty()) {
            Text(tr("آخرین تمرین‌ها", "Recent practice", "最近练习"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
            SectionCard {
                p.tef.takeLast(6).reversed().forEach { a ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                        Text(a.kind, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                        Text(if (a.total > 0) tr("${faNum(a.correct)} از ${faNum(a.total)}", "${a.correct} of ${a.total}", "${a.correct}/${a.total}") else a.note, style = MaterialTheme.typography.labelLarge)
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
    Page(tr("راهنمای TEF Canada", "TEF Canada guide", "TEF Canada 指南"), onBack = nav::pop) {
        app.content.tefGuide.sections.forEach { s ->
            SectionCard(Modifier.padding(vertical = 6.dp)) {
                Text("${s.emoji} ${s.title}", style = MaterialTheme.typography.titleMedium)
                s.facts.forEach { Bullet(it, mark = "▪") }
                if (s.body.isNotBlank()) s.body.split("\n").filter { it.isNotBlank() }.forEach {
                    AutoText(it, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium)
                }
                if (s.tips.isNotEmpty()) {
                    Text(tr("راهبردها", "Strategies", "策略"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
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
    Page(tr("نمره و NCLC", "Scores and NCLC", "分数与 NCLC"), onBack = nav::pop) {
        Text(tr("حداقل نمره (از ۶۹۹) برای هر سطح NCLC — آزمون‌های از ۱۱ دسامبر ۲۰۲۳ به بعد.", "Minimum score (out of 699) for each NCLC level, for tests taken from 11 December 2023.", "每个 NCLC 等级的最低分数（满分 699），适用于 2023 年 12 月 11 日及以后的考试。"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
        Banner(tr("هدف این برنامه ردیف سبز است: NCLC 7 در هر چهار مهارت.", "This app aims for the green row: NCLC 7 in all four skills.", "本应用的目标是绿色那一行：四项技能均达到 NCLC 7。"), extra.successContainer, extra.success)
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
    val label = (if (listening) tr("شنیداری", "Listening", "听力") else tr("درک مطلب", "Reading", "阅读")) + " · " + (kind?.let { TefExam.kindFa(it) } ?: if (full) tr("کامل", "Full", "完整") else tr("کوتاه", "Short", "简短"))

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
    if (confirm) AlertDialog(onDismissRequest = { confirm = false }, title = { Text(tr("پایان آزمون؟", "End the test?", "结束测验？")) },
        text = { Text(tr("می‌توانی همین حالا نتیجه را ببینی یا بدون ثبت خارج شوی.", "You can see your result now, or leave without saving.", "你可以现在查看结果，或不保存直接退出。")) },
        confirmButton = { TextButton(onClick = { confirm = false; finish() }) { Text(tr("دیدن نتیجه", "See result", "查看结果")) } },
        dismissButton = { TextButton(onClick = { confirm = false; nav.pop() }) { Text(tr("خروج بدون ثبت", "Leave without saving", "不保存退出")) } })

    if (flat.isEmpty()) { Page(label, onBack = nav::pop) { Text(tr("هنوز سؤالی برای این بخش موجود نیست.", "No questions for this section yet.", "此部分暂时还没有题目。")) }; return }

    if (finished) {
        val correct = flat.indices.count { answers[it] == items[flat[it].first].questions[flat[it].second].answer }
        val byLevel = flat.indices.groupBy { items[flat[it].first].level }.mapValues { (_, idx) ->
            idx.count { answers[it] == items[flat[it].first].questions[flat[it].second].answer } to idx.size
        }
        Page(tr("نتیجه · $label", "Result · $label", "结果 · $label"), onBack = nav::pop) {
            SectionCard(color = MaterialTheme.colorScheme.primaryContainer) {
                Text(tr("${faNum(correct)} از ${faNum(flat.size)}", "$correct / ${flat.size}", "$correct / ${flat.size}"), Modifier.fillMaxWidth(), style = MaterialTheme.typography.displaySmall, textAlign = TextAlign.Center)
                Text(tr("${faNum(correct * 100 / flat.size)}٪ پاسخ درست", "${correct * 100 / flat.size}% correct", "正确率 ${correct * 100 / flat.size}%"), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleMedium)
                byLevel.entries.sortedBy { it.key }.forEach { (lv, pr) -> Text(tr("سطح $lv: ${faNum(pr.first)} از ${faNum(pr.second)}", "Level $lv: ${pr.first} of ${pr.second}", "$lv 级：${pr.first}/${pr.second}"), Modifier.fillMaxWidth(), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium) }
            }
            val ready = TefExam.readiness(byLevel)
            if (ready.isNotBlank()) { Spacer(Modifier.height(8.dp)); Banner(ready, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer) }
            Text(tr("نمره‌ی واقعی آزمون با ضریب دشواری هر سؤال حساب می‌شود؛ درصد بالا فقط یک نشانه است.", "The real exam weights each question by difficulty, so a high percentage is only a sign.", "真实考试会按每题难度加权计分，高正确率只是一个参考。"), Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(tr("مرور پاسخ‌ها", "Review answers", "答案回顾"), style = MaterialTheme.typography.titleMedium)
            flat.forEachIndexed { i, (ii, qi) ->
                val item = items[ii]; val q = item.questions[qi]; val ok = answers[i] == q.answer
                SectionCard(Modifier.padding(vertical = 5.dp), padding = 12.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("${faNum(i + 1)}. ${TefExam.kindFa(item.kind)}", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
                        Text(if (ok) "✓" else "✗", color = if (ok) extra.success else MaterialTheme.colorScheme.error, style = MaterialTheme.typography.titleLarge)
                    }
                    if (qi == 0) {
                        if (listening) {
                            LinesPlayer(item.script, Modifier.padding(vertical = 6.dp), label = tr("دوباره بشنو", "Listen again", "再听一遍"))
                            item.script.forEach { ln -> Fr(ln.fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium); if (ln.fa.isNotBlank()) AutoText(ln.fa, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        } else Fr(item.text, Modifier.fillMaxWidth().padding(vertical = 6.dp), style = MaterialTheme.typography.bodyMedium)
                    }
                    AutoText(q.q, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.titleSmall)
                    if (!ok && answers[i] >= 0) AutoText(tr("پاسخ تو: ${q.options[answers[i]]}", "Your answer: ${q.options[answers[i]]}", "你的答案：${q.options[answers[i]]}"), Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
                    AutoText(tr("پاسخ درست: ${q.options[q.answer]}", "Correct answer: ${q.options[q.answer]}", "正确答案：${q.options[q.answer]}"), Modifier.fillMaxWidth(), color = extra.success, style = MaterialTheme.typography.bodyMedium)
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
            if (totalSeconds > 0) Pill("${faNum(left / 60)}:${faNum2(left % 60)}", Modifier.padding(end = 12.dp),
                color = if (left < 120) MaterialTheme.colorScheme.errorContainer else MaterialTheme.colorScheme.surfaceVariant)
        }
        Bar((index + 1f) / flat.size, Modifier.padding(horizontal = 16.dp))
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(16.dp)) {
            Text(tr("سؤال ${faNum(index + 1)} از ${faNum(flat.size)} · ${TefExam.kindFa(item.kind)}", "Question ${index + 1} of ${flat.size} · ${TefExam.kindFa(item.kind)}", "第 ${index + 1} 题，共 ${flat.size} 题 · ${TefExam.kindFa(item.kind)}"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.height(8.dp))
            if (listening) {
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.primaryContainer).padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(if (speaking) "🔊" else "🎧", fontSize = 28.sp)
                    Spacer(Modifier.width(10.dp))
                    Text(if (speaking) tr("در حال پخش… (فقط یک بار)", "Playing… (only once)", "正在播放…（仅一次）") else tr("پخش تمام شد؛ پاسخ را انتخاب کن", "Playback finished. Choose your answer", "播放结束，请选择答案"), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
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
            if (!listening && index > 0) SecondaryButton(tr("قبلی", "Previous", "上一题"), Modifier.weight(1f)) { index -= 1 }
            PrimaryButton(if (index == flat.lastIndex) tr("پایان و نتیجه", "Finish and see result", "完成并查看结果") else tr("بعدی", "Next", "下一题"), Modifier.weight(2f), enabled = !listening || answers[index] >= 0) {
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
    Page(if (section == "A") tr("بخش A · ادامه‌ی خبر", "Section A · Continue a news story", "A 部分 · 续写新闻") else tr("بخش B · نامه به روزنامه", "Section B · Letter to a newspaper", "B 部分 · 给报社写信"), onBack = nav::pop) {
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
    Pill("⏱ ${faNum(left / 60)}:${faNum2(left % 60)}", modifier,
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
            Game.apply(p, r, TextUtil.today()).first.let { it.copy(tef = (it.tef + TefAttempt(TextUtil.today(), tr("نوشتاری ${pr.section}", "Writing ${pr.section}", "写作 ${pr.section}"), note = tr("${faNum(words)} کلمه", if (words == 1) "1 word" else "$words words", "$words 词"))).takeLast(60)) }
        }
        nav.pop()
    }
    PlatformBackHandler { leave() }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding()) {
        TopBar(tr("نوشتاری · بخش ${pr.section}", "Writing · Section ${pr.section}", "写作 · ${pr.section} 部分"), onBack = ::leave) { Countdown(pr.minutes * 60, true, Modifier.padding(end = 12.dp)) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            Fr(consigne, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(Modifier.height(8.dp))
            SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                if (pr.title.isNotBlank() && pr.section == "A") Fr(pr.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
                Fr(if (pr.section == "B") "« ${pr.prompt} »" else pr.prompt, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
            }
            TextButton(onClick = { help = !help }) { Text(if (help) tr("بستن راهنما", "Close guide", "关闭指南") else tr("راهنما: توضیح فارسی، نقشه و عبارت‌های مفید", "Guide: explanation, plan and useful phrases", "指南：讲解、写作提纲和实用表达")) }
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
    Page(if (section == "A") tr("بخش A · کسب اطلاعات", "Section A · Getting information", "A 部分 · 获取信息") else tr("بخش B · قانع کردن دوست", "Section B · Convincing a friend", "B 部分 · 说服朋友"), onBack = nav::pop) {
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
                .onFailure { error = it.message ?: tr("خطا", "Error", "出错了") }
            busy = false
        }
    }
    val start = rememberMic(speech = true, onDenied = { error = tr("اجازه‌ی میکروفون و تشخیص گفتار لازم است؛ می‌توانی تایپ هم بکنی.", "Microphone and speech recognition access is needed. You can also type.", "需要麦克风和语音识别权限；你也可以打字。") }) {
        app.tts.stop(); error = ""; partial = ""; listening = true
        app.stt.listen(p.settings.accent, { partial = it }, { alts -> listening = false; alts.firstOrNull()?.let { send(it) } ?: run { error = tr("چیزی نشنیدم؛ دوباره بگو.", "I didn't hear anything. Say it again.", "没有听到声音，请再说一遍。") } }, { listening = false; error = it })
    }
    Column(Modifier.fillMaxWidth()) {
        turns.forEach { m ->
            val mine = m.role == "user"
            Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), horizontalArrangement = if (mine) Arrangement.Absolute.Right else Arrangement.Absolute.Left) {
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
                    Text(if (listening) partial.ifBlank { tr("دارم گوش می‌کنم…", "Listening…", "正在听…") } else tr("بزن و به فرانسه جواب بده", "Tap and answer in French", "点击并用法语回答"), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.Top) {
                    FrenchField(typed, { typed = it }, Modifier.weight(1f), placeholder = tr("یا تایپ کن…", "Or type…", "或者打字…"), onDone = { send(typed.text); typed = TextFieldValue("") })
                    Spacer(Modifier.width(8.dp))
                    SecondaryButton(tr("ارسال", "Send", "发送")) { send(typed.text); typed = TextFieldValue("") }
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
            Game.apply(p, r, TextUtil.today()).first.let { it.copy(tef = (it.tef + TefAttempt(TextUtil.today(), tr("شفاهی ${pr.section}", "Speaking ${pr.section}", "口语 ${pr.section}"), note = if (ai) tr("${faNum(said)} نوبت", if (said == 1) "1 turn" else "$said turns", "$said 轮") else tr("تمرین", "Practice", "练习"))).takeLast(60)) }
        }
        if (ai && said >= 2) {
            loading = true
            scope.launch {
                val transcript = turns.joinToString("\n") { (if (it.role == "user") "Candidat : " else "Examinateur : ") + it.text }
                app.tutor.evaluateSpeaking(pr.document + "\n" + pr.prompt, transcript, "B2", pr.section).onSuccess { feedback = it }.onFailure { error = it.message ?: tr("خطا", "Error", "出错了") }
                loading = false
            }
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding()) {
        TopBar(tr("شفاهی · بخش ${pr.section}", "Speaking · Section ${pr.section}", "口语 · ${pr.section} 部分"), onBack = nav::pop) { if (stage == 1) Countdown(pr.minutes * 60, true, Modifier.padding(end = 12.dp)) }
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp)) {
            SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) { Fr(pr.document, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge) }
            Spacer(Modifier.height(8.dp))
            Fr(pr.prompt, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            if (stage == 0) {
                AutoText(pr.fa, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(10.dp))
                Banner(if (pr.section == "A") tr("رسمی حرف بزن (vous). حدود ده سؤال متنوع بپرس و هر جا جواب ناقص بود، توضیح بیشتر بخواه.", "Speak formally (vous). Ask about ten varied questions, and ask for more detail when an answer is incomplete.", "用正式语气（vous）。提出约十个不同的问题，回答不完整时请对方进一步说明。")
                else tr("دوستانه حرف بزن (tu). اول آگهی را معرفی کن، بعد قانعش کن؛ دوستت مدام مخالفت می‌کند.", "Speak informally (tu). First present the ad, then convince your friend, who keeps objecting.", "用非正式语气（tu）。先介绍广告，再说服朋友；朋友会不断反对。"), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
                Spacer(Modifier.height(12.dp))
                PrimaryButton(if (ai) tr("شروع مکالمه با آزمونگر هوشمند", "Start talking with the AI examiner", "开始与 AI 考官对话") else tr("شروع تمرین (بدون هوش مصنوعی)", "Start practice (without AI)", "开始练习（不使用 AI）")) { stage = 1 }
                if (!ai) Text(tr("با کلید هوش مصنوعی (Gemini، OpenRouter یا Claude)، هوش مصنوعی نقش آزمونگر را بازی می‌کند و در پایان ارزیابی می‌دهد.", "With an AI key (Gemini, OpenRouter or Claude), the AI plays the examiner and gives you feedback at the end.", "有了 AI 密钥（Gemini、OpenRouter 或 Claude），AI 会扮演考官，并在结束时给出评估。"), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (stage >= 1 && ai) {
                Spacer(Modifier.height(10.dp))
                Conversation(app.tutor.examinerSystem(pr.section, pr.document, pr.prompt), if (pr.section == "A") "Allô, bonjour ?" else "Salut ! Alors, quoi de neuf ?", turns, enabled = stage == 1)
            }
            if (stage == 1 && !ai) {
                Spacer(Modifier.height(10.dp))
                Text(if (pr.section == "B") tr("بلند تمرین کن. هر مخالفت را بزن تا پخش شود و جوابش را بده:", "Practise out loud. Tap each objection to hear it, then answer it:", "大声练习。点击每条反对意见收听，然后回应：")
                    else tr("بلند تمرین کن. ده سؤال متنوع بپرس؛ بعد با نمونه‌ها مقایسه کن.", "Practise out loud. Ask ten varied questions, then compare with the examples.", "大声练习。提出十个不同的问题，然后与示例对比。"), style = MaterialTheme.typography.bodyMedium)
                pr.objections.forEach { ExampleRow(it, "") }
            }
            if (stage == 1) { Spacer(Modifier.height(12.dp)); PrimaryButton(tr("پایان و جمع‌بندی", "Finish and review", "结束并总结"), color = MaterialTheme.colorScheme.secondary) { debrief() } }
            if (stage == 2) {
                Spacer(Modifier.height(10.dp))
                if (loading) Loading(tr("در حال ارزیابی مکالمه…", "Evaluating the conversation…", "正在评估对话…"))
                if (error.isNotBlank()) AutoText(error, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                feedback?.let { FeedbackView(it) }
                Spacer(Modifier.height(10.dp))
                Text(if (pr.section == "A") tr("نمونه‌ی سؤال‌ها", "Sample questions", "示例问题") else tr("نمونه‌ی استدلال‌ها", "Sample arguments", "示例论点"), style = MaterialTheme.typography.titleMedium)
                pr.model.forEach { ExampleRow(it, "") }
                if (pr.objections.isNotEmpty()) { Text(tr("مخالفت‌های محتمل", "Likely objections", "可能的反对意见"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium); pr.objections.forEach { ExampleRow(it, "") } }
                if (pr.useful.isNotEmpty()) { Text(tr("عبارت‌های مفید", "Useful phrases", "实用表达"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium); pr.useful.forEach { ExampleRow(it.fr, it.fa) } }
                Spacer(Modifier.height(12.dp))
                PrimaryButton(tr("بازگشت", "Back", "返回")) { nav.pop() }
            }
        }
    }
}
