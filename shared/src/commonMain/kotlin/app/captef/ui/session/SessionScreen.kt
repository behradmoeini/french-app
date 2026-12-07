package app.captef.ui.session

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.captef.LocalApp
import app.captef.Permission
import app.captef.PlatformBackHandler
import app.captef.data.DialogueLine
import app.captef.domain.*
import app.captef.i18n.AppLang
import app.captef.i18n.I18n
import app.captef.i18n.tr
import app.captef.ui.components.*
import app.captef.ui.theme.LocalExtra
import kotlinx.coroutines.launch

@Composable
fun SessionScreen(spec: SessionSpec, onExit: () -> Unit, onNext: (() -> Unit)? = null) {
    val app = LocalApp.current
    val ctl = remember(spec) { SessionController(spec) }
    var reward by remember(spec) { mutableStateOf<SessionReward?>(null) }
    var result by remember(spec) { mutableStateOf<SessionResult?>(null) }
    var confirmExit by remember { mutableStateOf(false) }

    fun finish(completed: Boolean) {
        val r = ctl.result(completed)
        var rw: SessionReward? = null
        if (completed || r.total > 0) app.store.update { p -> Game.apply(p, r, TextUtil.today()).also { rw = it.second }.first }
        if (completed) { result = r; reward = rw } else onExit()
    }

    DisposableEffect(Unit) { onDispose { app.tts.stop(); app.stt.stop() } }
    PlatformBackHandler { if (reward != null) onExit() else confirmExit = true }

    LaunchedEffect(ctl.done) {
        if (spec.steps.isEmpty()) onExit()
        else if (ctl.done && reward == null) finish(true)
    }

    if (confirmExit) {
        AlertDialog(
            onDismissRequest = { confirmExit = false },
            title = { Text(tr("خروج از جلسه؟", "Leave the session?", "退出本次学习？")) },
            text = { Text(tr("پاسخ‌هایی که تا اینجا داده‌ای حساب می‌شوند، ولی درس کامل نمی‌شود.", "Your answers so far will count, but the lesson won't be completed.", "目前的答案会被记录，但本课不会算作完成。")) },
            confirmButton = { TextButton(onClick = { confirmExit = false; finish(false) }) { Text(tr("خروج", "Leave", "退出")) } },
            dismissButton = { TextButton(onClick = { confirmExit = false }) { Text(tr("ادامه می‌دهم", "Keep going", "继续学习")) } },
        )
    }

    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        val rw = reward
        val rs = result
        if (rw != null && rs != null) {
            ResultView(spec, rs, rw, onExit, onNext)
        } else {
            Column(Modifier.fillMaxSize().safeDrawingPadding()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = { confirmExit = true }) { Text("✕", fontSize = 22.sp) }
                    Bar(ctl.progress, Modifier.weight(1f), color = LocalExtra.current.success, height = 12.dp)
                    Box(Modifier.width(56.dp), contentAlignment = Alignment.Center) {
                        if (ctl.combo >= 3) Text("🔥${faNum(ctl.combo)}", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.tertiary)
                    }
                }
                val step = ctl.current
                if (step != null) key(ctl.index) { StepHost(step, ctl) }
            }
        }
    }
}

@Composable
private fun StepHost(step: Step, ctl: SessionController) {
    CompositionLocalProvider(LocalStepBack provides (if (ctl.canGoBack) ({ ctl.back() }) else null)) { StepContent(step, ctl) }
}

@Composable
private fun StepContent(step: Step, ctl: SessionController) {
    when (step) {
        is TeachWord -> TeachWordView(step, ctl::next)
        is TeachPhrase -> TeachPhraseView(step, ctl::next)
        is TeachGrammar -> TeachGrammarView(step, ctl::next)
        is LessonPage -> LessonPageView(step, ctl::next)
        is LessonRecap -> LessonRecapView(step, ctl::next)
        is TeachPron -> TeachPronView(step, ctl::next)
        is TeachDialogue -> TeachDialogueView(step, ctl::next)
        is TeachReading -> TeachReadingView(step, ctl::next)
        is InfoCard -> InfoView(step, ctl::next)
        is Choice -> ChoiceView(step, ctl)
        is Build -> BuildView(step, ctl)
        is TypeIn -> TypeView(step, ctl)
        is Match -> MatchView(step, ctl)
        is Say -> SayView(step, ctl)
        is WriteTask -> WriteTaskView(step, ctl::next)
        is SpeakTask -> SpeakTaskView(step, ctl::next)
    }
}

// ---------- frames ----------

@Composable
fun TeachFrame(button: String = tr("ادامه", "Continue", "继续"), onNext: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    val back = LocalStepBack.current
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp), content = content)
        if (back == null) Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) { PrimaryButton(button, onClick = onNext) }
        else Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // In the right-to-left layout "previous" sits on the right and "next" on the left; the arrow follows.
            SecondaryButton(tr("→ قبلی", "← Back", "← 上一步"), Modifier.weight(1f).heightIn(min = 52.dp), onClick = back)
            PrimaryButton(button, Modifier.weight(2f), onClick = onNext)
        }
    }
}

/** Goes back to the previous reading card of the session, or null when there is none. */
val LocalStepBack = staticCompositionLocalOf<(() -> Unit)?> { null }

data class Checked(val verdict: Verdict, val answer: String = "", val why: String = "", val note: String = "")

@Composable
fun GradedFrame(
    instruction: String,
    canCheck: Boolean,
    checked: Checked?,
    onCheck: () -> Unit,
    onContinue: () -> Unit,
    showCheck: Boolean = true,
    explain: (suspend () -> Result<String>)? = null,
    cardId: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val app = LocalApp.current
    val lesson = remember(cardId) { app.builder.lessonFor(cardId) }
    var showLesson by remember { mutableStateOf(false) }
    if (showLesson) LessonDialog(lesson) { showLesson = false }
    // After checking, the verdict and the teaching note open as a large card in the middle of the
    // screen: at the bottom edge they sat under the thumb and were easy to miss.
    var peek by remember(checked) { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().imePadding()) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(instruction, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
                    if (lesson.isNotEmpty()) TextButton(onClick = { showLesson = true }) { Text(tr("📖 درس", "📖 Lesson", "📖 课程")) }
                }
                Spacer(Modifier.height(14.dp))
                content()
                Spacer(Modifier.height(12.dp))
            }
            when {
                checked == null -> if (showCheck) Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) {
                    PrimaryButton(tr("بررسی", "Check", "检查"), enabled = canCheck, onClick = onCheck)
                }
                peek -> Row(Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SecondaryButton(tr("💡 نمایش نکته", "💡 Show tip", "💡 查看提示"), Modifier.weight(1f)) { peek = false }
                    PrimaryButton(tr("ادامه", "Continue", "继续"), Modifier.weight(1f), color = verdictColor(checked.verdict), onClick = onContinue)
                }
            }
        }
        AnimatedVisibility(
            visible = checked != null && !peek,
            enter = fadeIn(tween(160)) + scaleIn(tween(200), initialScale = 0.92f),
            exit = fadeOut(tween(120)),
        ) {
            if (checked != null) FeedbackCard(checked, explain, onContinue, onPeek = { peek = true })
        }
    }
}

@Composable
private fun verdictColor(v: Verdict): Color =
    if (v == Verdict.WRONG) MaterialTheme.colorScheme.error else LocalExtra.current.success

@Composable
private fun FeedbackCard(checked: Checked, explain: (suspend () -> Result<String>)?, onContinue: () -> Unit, onPeek: () -> Unit) {
    val extra = LocalExtra.current
    val ok = checked.verdict != Verdict.WRONG
    val fg = verdictColor(checked.verdict)
    val tint = if (ok) extra.successContainer else MaterialTheme.colorScheme.errorContainer
    val big = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 32.sp)
    // The scrim swallows taps so the exercise underneath cannot be changed after checking.
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = 0.5f))
        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) {}
        .padding(horizontal = 18.dp, vertical = 24.dp), contentAlignment = Alignment.Center) {
        Surface(Modifier.widthIn(max = 560.dp).fillMaxWidth(), shape = MaterialTheme.shapes.extraLarge,
            color = MaterialTheme.colorScheme.surface, shadowElevation = 12.dp) {
            Column(Modifier.heightIn(max = 640.dp)) {
                Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(22.dp),
                    horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(when (checked.verdict) { Verdict.CORRECT -> "✅"; Verdict.WRONG -> "❌"; else -> "✍️" }, fontSize = 44.sp)
                    Text(when (checked.verdict) {
                        Verdict.CORRECT -> tr("آفرین! درست است", "Well done! That's right", "太棒了！答对了")
                        Verdict.ACCENT -> tr("درست است، فقط اکسان‌ها را ببین", "Correct, just check the accents", "正确，注意一下重音符号")
                        Verdict.TYPO -> tr("تقریباً درست؛ املا را ببین", "Almost right. Check the spelling", "差不多对了，注意拼写")
                        Verdict.WRONG -> tr("درست نبود", "Not quite", "不对")
                    }, Modifier.padding(top = 6.dp), style = MaterialTheme.typography.headlineSmall, color = fg, textAlign = TextAlign.Center)
                    if (checked.answer.isNotBlank() && checked.verdict != Verdict.CORRECT) {
                        Spacer(Modifier.height(14.dp))
                        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(tint).padding(14.dp)) {
                            Text(tr("پاسخ درست", "Correct answer", "正确答案"), style = MaterialTheme.typography.labelLarge, color = fg)
                            AutoText(checked.answer, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface)
                        }
                    }
                    for (text in listOf(checked.note, checked.why).filter { it.isNotBlank() }) {
                        Spacer(Modifier.height(14.dp))
                        Column(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.tertiaryContainer).padding(16.dp)) {
                            Text(tr("💡 نکته", "💡 Tip", "💡 提示"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onTertiaryContainer)
                            AutoText(text, Modifier.fillMaxWidth().padding(top = 6.dp), style = big, color = MaterialTheme.colorScheme.onTertiaryContainer)
                        }
                    }
                    if (!ok && explain != null) AiExplain(explain)
                }
                Column(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, bottom = 18.dp)) {
                    PrimaryButton(tr("ادامه", "Continue", "继续"), color = fg, onClick = onContinue)
                    TextButton(onClick = onPeek, modifier = Modifier.align(Alignment.CenterHorizontally)) { Text(tr("👁 دیدن خود تمرین", "👁 See the exercise", "👁 查看题目")) }
                }
            }
        }
    }
}

@Composable
private fun AiExplain(explain: suspend () -> Result<String>) {
    val scope = rememberCoroutineScope()
    var state by remember { mutableStateOf<String?>(null) }
    var loading by remember { mutableStateOf(false) }
    when {
        loading -> Text(tr("در حال پرسیدن از مربی هوشمند…", "Asking the AI coach…", "正在询问 AI 教练…"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodySmall)
        state != null -> AutoText(state!!, Modifier.fillMaxWidth().padding(top = 12.dp).clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(16.dp),
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 32.sp))
        else -> TextButton(onClick = {
            loading = true
            scope.launch { state = explain().getOrElse { it.message ?: tr("خطا", "Error", "出错了") }; loading = false }
        }) { Text(tr("🤖 چرا؟ توضیح بیشتر", "🤖 Why? Explain more", "🤖 为什么？详细解释")) }
    }
}

// ---------- teaching steps ----------

@Composable
private fun autoPlay(text: String?) {
    val app = LocalApp.current
    val settings by app.store.state.collectAsStateWithLifecycle()
    LaunchedEffect(text) { if (!text.isNullOrBlank() && settings.settings.autoPlayAudio) app.tts.speak(text) }
}

@Composable
private fun TeachWordView(step: TeachWord, onNext: () -> Unit) {
    val app = LocalApp.current
    val p by app.store.state.collectAsStateWithLifecycle()
    val extra = LocalExtra.current
    val v = step.v
    autoPlay(v.fr)
    TeachFrame(onNext = onNext) {
        Text(tr("واژه‌ی جدید", "New word", "新单词"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AudioButton({ app.tts.speak(v.fr) }, size = 56.dp)
                Spacer(Modifier.width(8.dp))
                AudioButton({ app.tts.speak(v.fr, slow = true) }, size = 40.dp, label = "🐢")
                Spacer(Modifier.weight(1f))
                when (v.g) {
                    "m" -> Pill(tr("مذکر", "masculine", "阳性"), color = extra.masculine.copy(alpha = 0.15f), content = extra.masculine)
                    "f" -> Pill(tr("مؤنث", "feminine", "阴性"), color = extra.feminine.copy(alpha = 0.15f), content = extra.feminine)
                    "mf" -> Pill(tr("مذکر / مؤنث", "masc. / fem.", "阳性 / 阴性"))
                }
            }
            Spacer(Modifier.height(12.dp))
            val wordColor = when (v.g) { "m" -> extra.masculine; "f" -> extra.feminine; else -> MaterialTheme.colorScheme.onSurface }
            Fr(v.fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.displaySmall, color = wordColor)
            Spacer(Modifier.height(6.dp))
            AutoText(v.fa, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall)
            if (I18n.lang == AppLang.FA && p.settings.showEnglish && v.en.isNotBlank()) Fr(v.en, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        v.ex?.let { ex ->
            Spacer(Modifier.height(12.dp))
            SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Fr(ex.fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
                        AutoText(ex.fa, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    AudioButton({ app.tts.speak(ex.fr) }, size = 40.dp)
                }
            }
        }
        v.note?.takeIf { it.isNotBlank() }?.let {
            Spacer(Modifier.height(12.dp))
            Banner("💡 $it", MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        }
    }
}

@Composable
private fun TeachPhraseView(step: TeachPhrase, onNext: () -> Unit) {
    val app = LocalApp.current
    val p by app.store.state.collectAsStateWithLifecycle()
    autoPlay(step.p.fr)
    TeachFrame(onNext = onNext) {
        Text(tr("جمله‌ی کاربردی", "Useful phrase", "常用句子"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.height(12.dp))
        SectionCard {
            Row { AudioButton({ app.tts.speak(step.p.fr) }, size = 56.dp); Spacer(Modifier.width(8.dp)); AudioButton({ app.tts.speak(step.p.fr, slow = true) }, size = 40.dp, label = "🐢") }
            Spacer(Modifier.height(14.dp))
            Fr(step.p.fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineMedium)
            Spacer(Modifier.height(8.dp))
            AutoText(step.p.fa, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Normal)
            if (I18n.lang == AppLang.FA && p.settings.showEnglish && step.p.en.isNotBlank()) Fr(step.p.en, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        Text(tr("یک بار با صدای بلند تکرارش کن.", "Repeat it aloud once.", "大声跟读一遍。"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun ExampleRow(fr: String, fa: String) {
    val app = LocalApp.current
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Fr(fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium)
            if (fa.isNotBlank()) AutoText(fa, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.width(8.dp))
        AudioButton({ app.tts.speak(fr) }, size = 38.dp)
    }
}

@Composable
private fun TeachGrammarView(step: TeachGrammar, onNext: () -> Unit) {
    val g = step.g
    TeachFrame(button = tr("برویم تمرین", "Let's practise", "开始练习"), onNext = onNext) {
        Text(tr("🧩 دستور زبان", "🧩 Grammar", "🧩 语法"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Fr(g.title.fr, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.headlineSmall)
        AutoText(g.title.fa, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        for (para in g.explain.split("\n").filter { it.isNotBlank() }) {
            AutoText(para, Modifier.fillMaxWidth().padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge)
        }
        if (g.table.isNotEmpty()) {
            Spacer(Modifier.height(4.dp))
            SectionCard(padding = 4.dp) {
                g.table.forEachIndexed { i, row ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Ltr {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            row.forEachIndexed { ci, cell ->
                                val w = if (row.size == 3) (if (ci == 2) 1.3f else 1f) else 1f
                                AutoText(cell, Modifier.weight(w), style = MaterialTheme.typography.bodyLarge,
                                    fontWeight = if (ci == 1 || (row.size == 2 && ci == 0)) FontWeight.Bold else null,
                                    color = if (ci == row.size - 1 && (if (I18n.lang.rtl) TextUtil.isRtl(cell) else row.size >= 3)) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified)
                            }
                        }
                    }
                }
            }
        }
        if (g.examples.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
            Text(tr("مثال‌ها", "Examples", "例句"), style = MaterialTheme.typography.titleSmall)
            g.examples.forEach { ExampleRow(it.fr, it.fa) }
        }
    }
}

@Composable
private fun TeachPronView(step: TeachPron, onNext: () -> Unit) {
    TeachFrame(onNext = onNext) {
        Text(tr("👄 تلفظ", "👄 Pronunciation", "👄 发音"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        AutoText(step.p.title, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(10.dp))
        for (para in step.p.explain.split("\n").filter { it.isNotBlank() }) AutoText(para, Modifier.fillMaxWidth().padding(bottom = 8.dp), style = MaterialTheme.typography.bodyLarge)
        SectionCard { step.p.examples.forEach { ExampleRow(it.fr, it.fa) } }
        Spacer(Modifier.height(8.dp))
        Text(tr("هر مثال را بشنو و بلند تکرار کن.", "Listen to each example and repeat it aloud.", "逐个听例句，并大声跟读。"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun LinesPlayer(lines: List<DialogueLine>, modifier: Modifier = Modifier, label: String = tr("پخش", "Play", "播放")) {
    val app = LocalApp.current
    val speaking by app.tts.speaking.collectAsStateWithLifecycle()
    Row(modifier.fillMaxWidth().clip(MaterialTheme.shapes.large).background(MaterialTheme.colorScheme.primaryContainer).padding(12.dp),
        verticalAlignment = Alignment.CenterVertically) {
        AudioButton({ if (speaking) app.tts.stop() else app.tts.speakLines(lines) }, size = 52.dp, label = if (speaking) "⏸" else "▶", active = true)
        Spacer(Modifier.width(12.dp))
        Text(if (speaking) tr("در حال پخش…", "Playing…", "正在播放…") else label, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
    }
}

@Composable
private fun TeachDialogueView(step: TeachDialogue, onNext: () -> Unit) {
    val app = LocalApp.current
    val d = step.d
    val active by app.tts.activeLine.collectAsStateWithLifecycle()
    var show by remember { mutableStateOf(step.reveal) }
    TeachFrame(button = if (step.reveal) tr("ادامه", "Continue", "继续") else tr("برویم سراغ سؤال‌ها", "On to the questions", "开始答题"), onNext = { app.tts.stop(); onNext() }) {
        Text(if (step.reveal) tr("🎧 متن و ترجمه", "🎧 Transcript & translation", "🎧 原文与翻译") else tr("🎧 شنیداری", "🎧 Listening", "🎧 听力"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Fr(d.title.fr, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.headlineSmall)
        if (d.context.isNotBlank()) AutoText(d.context, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        LinesPlayer(d.lines, label = if (step.reveal) tr("دوباره بشنو", "Listen again", "再听一遍") else tr("اول فقط گوش کن (بدون متن)", "First just listen (no text)", "先只听（不看文字）"))
        Spacer(Modifier.height(12.dp))
        if (!show) {
            TextButton(onClick = { show = true }) { Text(tr("نمایش متن (بهتر است اول بدون متن بشنوی)", "Show text (better to listen without it first)", "显示文字（最好先不看文字听）")) }
        } else {
            val speakers = d.lines.map { it.s }.distinct()
            d.lines.forEachIndexed { i, ln ->
                val mine = speakers.indexOf(ln.s) % 2 == 1
                val bg = when {
                    active == i -> MaterialTheme.colorScheme.tertiaryContainer
                    mine -> MaterialTheme.colorScheme.surfaceContainerHigh
                    else -> MaterialTheme.colorScheme.surface
                }
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(MaterialTheme.shapes.medium).background(bg)
                    .clickable { app.tts.speak(ln.fr) }.padding(12.dp)) {
                    Fr(ln.name, Modifier.fillMaxWidth(), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
                    Fr(ln.fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Normal)
                    if (step.reveal && ln.fa.isNotBlank()) AutoText(ln.fa, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun TeachReadingView(step: TeachReading, onNext: () -> Unit) {
    val app = LocalApp.current
    val r = step.r
    var showFa by remember { mutableStateOf(false) }
    TeachFrame(button = tr("برویم سراغ سؤال‌ها", "On to the questions", "开始答题"), onNext = { app.tts.stop(); onNext() }) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("📖 خواندن", "📖 Reading", "📖 阅读"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(8.dp))
            if (r.kind.isNotBlank()) Pill(r.kind)
        }
        Fr(r.title.fr, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(10.dp))
        SectionCard { Fr(r.fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, lineHeight = 30.sp)) }
        Spacer(Modifier.height(8.dp))
        Row {
            SecondaryButton(tr("🔊 بشنو", "🔊 Listen", "🔊 听"), onClick = { app.tts.speak(r.fr) })
            Spacer(Modifier.width(8.dp))
            if (r.fa.isNotBlank()) SecondaryButton(if (showFa) tr("بستن ترجمه", "Hide translation", "隐藏翻译") else tr("ترجمه", "Translation", "翻译"), onClick = { showFa = !showFa })
        }
        if (showFa) AutoText(r.fa, Modifier.fillMaxWidth().padding(top = 10.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun InfoView(step: InfoCard, onNext: () -> Unit) {
    TeachFrame(onNext = onNext) {
        Spacer(Modifier.height(24.dp))
        Text(step.emoji, Modifier.fillMaxWidth(), fontSize = 56.sp, textAlign = TextAlign.Center)
        Text(step.title, Modifier.fillMaxWidth().padding(vertical = 12.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
        if (step.body.isNotBlank()) SectionCard { AutoText(step.body, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge) }
        step.bullets.forEach { Bullet(it) }
    }
}

// ---------- graded steps ----------

@Composable
fun CtxView(ctx: Ctx?) {
    when (ctx) {
        is AudioCtx -> { LinesPlayer(ctx.lines, label = tr("دوباره گوش کن", "Listen again", "再听一遍")); Spacer(Modifier.height(12.dp)) }
        is TextCtx -> {
            Surface(Modifier.fillMaxWidth().heightIn(max = 230.dp), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface, shadowElevation = 1.dp) {
                Column(Modifier.verticalScroll(rememberScrollState()).padding(12.dp)) {
                    if (ctx.title.isNotBlank()) Fr(ctx.title, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.primary)
                    Fr(ctx.text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge)
                }
            }
            Spacer(Modifier.height(12.dp))
        }
        null -> {}
    }
}

@Composable
fun OptionCard(text: String, state: Int, onClick: (() -> Unit)?) {
    // state: 0 idle, 1 selected, 2 correct, 3 wrong
    val extra = LocalExtra.current
    val (border, bg) = when (state) {
        1 -> MaterialTheme.colorScheme.primary to MaterialTheme.colorScheme.primaryContainer
        2 -> extra.success to extra.successContainer
        3 -> MaterialTheme.colorScheme.error to MaterialTheme.colorScheme.errorContainer
        else -> MaterialTheme.colorScheme.outlineVariant to MaterialTheme.colorScheme.surface
    }
    val base = Modifier.fillMaxWidth().padding(vertical = 5.dp).clip(MaterialTheme.shapes.medium).background(bg).border(2.dp, border, MaterialTheme.shapes.medium)
    Box((if (onClick != null) base.clickable(onClick = onClick) else base).padding(horizontal = 16.dp, vertical = 14.dp)) {
        AutoText(text, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, color = MaterialTheme.colorScheme.onSurface)
    }
}

@Composable
private fun ChoiceView(step: Choice, ctl: SessionController) {
    val app = LocalApp.current
    var selected by remember { mutableIntStateOf(-1) }
    var checked by remember { mutableStateOf<Checked?>(null) }
    if (step.ctx == null) autoPlay(step.audio)
    GradedFrame(
        instruction = step.instruction,
        canCheck = selected >= 0,
        checked = checked,
        onCheck = {
            val ok = selected == step.correct
            ctl.record(step, if (ok) Verdict.CORRECT else Verdict.WRONG)
            checked = Checked(if (ok) Verdict.CORRECT else Verdict.WRONG, step.options[step.correct], step.why)
            val say = step.reveal.ifBlank { if (step.audioOnly) "" else step.audio.orEmpty() }
            if (say.isNotBlank() && !TextUtil.isRtl(say)) app.tts.speak(say)
        },
        onContinue = ctl::next,
        cardId = step.cardId,
        explain = if (app.tutor.configured) ({
            app.tutor.explain(step.prompt.ifBlank { step.audio.orEmpty() }, step.options.getOrElse(selected) { "" }, step.options[step.correct], step.why)
        }) else null,
    ) {
        CtxView(step.ctx)
        if (step.audioOnly && checked == null) {
            Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                AudioButton({ app.tts.speak(step.audio.orEmpty()) }, size = 84.dp, active = true)
                Spacer(Modifier.width(16.dp))
                AudioButton({ app.tts.speak(step.audio.orEmpty(), slow = true) }, size = 52.dp, label = "🐢")
            }
        } else if (step.prompt.isNotBlank()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                val shown = if (checked != null && step.reveal.isNotBlank() && step.prompt.contains("___")) step.reveal else step.prompt
                AutoText(shown, Modifier.weight(1f), style = if (shown.length > 60) MaterialTheme.typography.titleMedium else MaterialTheme.typography.headlineSmall,
                    fontWeight = if (shown.length > 60) FontWeight.Medium else FontWeight.Bold)
                if (step.audio != null && step.ctx == null) { Spacer(Modifier.width(8.dp)); AudioButton({ app.tts.speak(step.audio) }, size = 44.dp) }
            }
        }
        if (step.hint.isNotBlank()) AutoText(step.hint, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        step.options.forEachIndexed { i, opt ->
            val st = when {
                checked != null && i == step.correct -> 2
                checked != null && i == selected -> 3
                checked == null && i == selected -> 1
                else -> 0
            }
            OptionCard(opt, st, if (checked == null) ({ selected = i }) else null)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BuildView(step: Build, ctl: SessionController) {
    val app = LocalApp.current
    val chosen = remember { mutableStateListOf<Int>() }
    var checked by remember { mutableStateOf<Checked?>(null) }
    autoPlay(step.audio)
    GradedFrame(
        instruction = step.instruction,
        canCheck = chosen.isNotEmpty(),
        checked = checked,
        onCheck = {
            val built = TextUtil.normalize(chosen.joinToString(" ") { step.bank[it] })
            val ok = built == TextUtil.normalize(step.solution.joinToString(" "))
            ctl.record(step, if (ok) Verdict.CORRECT else Verdict.WRONG)
            checked = Checked(if (ok) Verdict.CORRECT else Verdict.WRONG, step.sentence, step.why, if (step.audio != null) step.fa else "")
            app.tts.speak(step.sentence)
        },
        onContinue = ctl::next,
        cardId = step.cardId,
        explain = if (app.tutor.configured) ({
            app.tutor.explain(step.prompt.ifBlank { step.sentence }, chosen.joinToString(" ") { step.bank[it] }, step.sentence, step.why)
        }) else null,
    ) {
        if (step.audio != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AudioButton({ app.tts.speak(step.audio) }, size = 64.dp, active = true)
                Spacer(Modifier.width(12.dp))
                AudioButton({ app.tts.speak(step.audio, slow = true) }, size = 44.dp, label = "🐢")
            }
        }
        if (step.prompt.isNotBlank()) AutoText(step.prompt, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(14.dp))
        Ltr {
            Column {
                FlowRow(Modifier.fillMaxWidth().heightIn(min = 104.dp).clip(MaterialTheme.shapes.medium)
                    .border(1.5.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium).padding(8.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    chosen.forEach { idx -> Tile(step.bank[idx], true) { if (checked == null) chosen.remove(idx) } }
                }
                Spacer(Modifier.height(16.dp))
                FlowRow(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    step.bank.forEachIndexed { i, w ->
                        val used = i in chosen
                        Tile(w, !used) { if (checked == null && !used) chosen.add(i) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Tile(text: String, enabled: Boolean, onClick: () -> Unit) {
    val bg = if (enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant
    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(bg).border(1.5.dp, MaterialTheme.colorScheme.outline.copy(alpha = if (enabled) 1f else 0.3f), RoundedCornerShape(12.dp))
        .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 14.dp, vertical = 10.dp)) {
        Fr(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium,
            color = if (enabled) MaterialTheme.colorScheme.onSurface else Color.Transparent)
    }
}

/** A French text field with the accent bar; returns the current value through [onChange]. */
@Composable
fun FrenchField(value: TextFieldValue, onChange: (TextFieldValue) -> Unit, modifier: Modifier = Modifier, enabled: Boolean = true,
                singleLine: Boolean = true, minLines: Int = 1, placeholder: String = "", onDone: (() -> Unit)? = null) {
    Column(modifier) {
        OutlinedTextField(
            value = value, onValueChange = onChange, enabled = enabled, singleLine = singleLine, minLines = minLines,
            modifier = Modifier.fillMaxWidth(),
            textStyle = MaterialTheme.typography.titleMedium.copy(textDirection = TextDirection.Ltr, fontWeight = FontWeight.Normal),
            placeholder = { if (placeholder.isNotBlank()) Text(placeholder, color = MaterialTheme.colorScheme.outline) },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.None, autoCorrectEnabled = false,
                keyboardType = KeyboardType.Text, imeAction = if (singleLine) ImeAction.Done else ImeAction.Default),
            keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
            shape = MaterialTheme.shapes.medium,
        )
        if (enabled) {
            Spacer(Modifier.height(8.dp))
            AccentBar({ c ->
                val s = value.selection
                val t = value.text.replaceRange(s.min, s.max, c)
                onChange(TextFieldValue(t, TextRange(s.min + c.length)))
            })
        }
    }
}

@Composable
private fun TypeView(step: TypeIn, ctl: SessionController) {
    val app = LocalApp.current
    var value by remember { mutableStateOf(TextFieldValue("")) }
    var checked by remember { mutableStateOf<Checked?>(null) }
    autoPlay(step.audio)
    fun check() {
        if (checked != null || value.text.isBlank()) return
        val v = TextUtil.gradeTyped(value.text, step.accepted)
        ctl.record(step, v)
        checked = Checked(v, step.accepted.first(), step.why, if (step.audioOnly) step.fa else "")
        val full = if (step.prompt.contains("___")) step.prompt.replace("___", step.accepted.first()) else step.accepted.first()
        app.tts.speak(full)
    }
    GradedFrame(
        instruction = step.instruction,
        canCheck = value.text.isNotBlank(),
        checked = checked,
        onCheck = ::check,
        onContinue = ctl::next,
        cardId = step.cardId,
        explain = if (app.tutor.configured && !step.audioOnly) ({ app.tutor.explain(step.prompt, value.text, step.accepted.first(), step.why) }) else null,
    ) {
        if (step.audio != null) {
            Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                AudioButton({ app.tts.speak(step.audio) }, size = 64.dp, active = true)
                Spacer(Modifier.width(12.dp))
                AudioButton({ app.tts.speak(step.audio, slow = true) }, size = 44.dp, label = "🐢")
            }
        }
        if (!step.audioOnly && step.prompt.isNotBlank()) AutoText(step.prompt, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall)
        if (step.hint.isNotBlank()) AutoText(step.hint, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(14.dp))
        FrenchField(value, { if (checked == null) value = it }, enabled = checked == null, placeholder = tr("به فرانسه بنویس", "Type in French", "用法语输入"), onDone = ::check)
    }
}

@Composable
private fun MatchView(step: Match, ctl: SessionController) {
    val app = LocalApp.current
    val extra = LocalExtra.current
    val left = remember { step.pairs.map { it.first }.shuffled() }
    val right = remember { step.pairs.map { it.second }.shuffled() }
    val solution = remember { step.pairs.toMap() }
    var selL by remember { mutableStateOf<String?>(null) }
    var selR by remember { mutableStateOf<String?>(null) }
    val done = remember { mutableStateListOf<String>() }
    var mistakes by remember { mutableIntStateOf(0) }
    var wrong by remember { mutableStateOf<Pair<String, String>?>(null) }
    var checked by remember { mutableStateOf<Checked?>(null) }

    LaunchedEffect(selL, selR) {
        val l = selL; val r = selR
        if (l != null && r != null) {
            if (solution[l] == r) { done.add(l); selL = null; selR = null }
            else { mistakes += 1; wrong = l to r; kotlinx.coroutines.delay(450); wrong = null; selL = null; selR = null }
            if (done.size == step.pairs.size && checked == null) {
                val v = if (mistakes <= 1) Verdict.CORRECT else Verdict.WRONG
                ctl.record(step, v)
                checked = Checked(if (mistakes <= 1) Verdict.CORRECT else Verdict.WRONG, note = if (mistakes > 1) tr("${faNum(mistakes)} اشتباه داشتی؛ این واژه‌ها دوباره می‌آیند.", "You made $mistakes mistakes. These words will come back.", "你错了 $mistakes 次，这些单词之后会再出现。") else "")
            }
        }
    }
    GradedFrame(tr("جفت‌ها را پیدا کن", "Match the pairs", "配对"), canCheck = false, checked = checked, onCheck = {}, onContinue = ctl::next, showCheck = false) {
        Ltr {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Column(Modifier.weight(1f)) {
                    left.forEach { l ->
                        val st = when { l in done -> 2; wrong?.first == l -> 3; selL == l -> 1; else -> 0 }
                        MatchCell(l, st, extra.success) { if (l !in done && wrong == null) { selL = l; app.tts.speak(l) } }
                    }
                }
                Column(Modifier.weight(1f)) {
                    right.forEach { r ->
                        val matched = done.any { solution[it] == r }
                        val st = when { matched -> 2; wrong?.second == r -> 3; selR == r -> 1; else -> 0 }
                        MatchCell(r, st, extra.success) { if (!matched && wrong == null) selR = r }
                    }
                }
            }
        }
    }
}

@Composable
private fun MatchCell(text: String, state: Int, success: Color, onClick: () -> Unit) {
    val (border, bg, alpha) = when (state) {
        1 -> Triple(MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, 1f)
        2 -> Triple(success.copy(alpha = 0.4f), MaterialTheme.colorScheme.surfaceVariant, 0.45f)
        3 -> Triple(MaterialTheme.colorScheme.error, MaterialTheme.colorScheme.errorContainer, 1f)
        else -> Triple(MaterialTheme.colorScheme.outlineVariant, MaterialTheme.colorScheme.surface, 1f)
    }
    Box(Modifier.fillMaxWidth().padding(vertical = 5.dp).heightIn(min = 58.dp).clip(MaterialTheme.shapes.medium).background(bg)
        .border(2.dp, border, MaterialTheme.shapes.medium).clickable(enabled = state != 2, onClick = onClick).padding(10.dp),
        contentAlignment = Alignment.Center) {
        AutoText(text, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium, center = true,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = alpha))
    }
}

/**
 * Asks for the microphone (and, with [speech], for speech recognition, which iOS authorises
 * separately) when needed, then runs [block].
 */
@Composable
fun rememberMic(speech: Boolean = false, onDenied: () -> Unit = {}, block: () -> Unit): () -> Unit {
    val app = LocalApp.current
    val current by rememberUpdatedState(block)
    val denied by rememberUpdatedState(onDenied)
    val mic = app.platform.rememberPermission(Permission.MICROPHONE)
    val recognition = app.platform.rememberPermission(Permission.SPEECH)
    return {
        mic { ok ->
            when {
                !ok -> denied()
                speech -> recognition { ok2 -> if (ok2) current() else denied() }
                else -> current()
            }
        }
    }
}

@Composable
fun MicButton(listening: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val bg = if (listening) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
    Box(modifier.size(88.dp).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Text(if (listening) "⏹" else "🎤", fontSize = 34.sp)
    }
}

@Composable
private fun SayView(step: Say, ctl: SessionController) {
    val app = LocalApp.current
    val extra = LocalExtra.current
    val p by app.store.state.collectAsStateWithLifecycle()
    var listening by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var heard by remember { mutableStateOf<String?>(null) }
    var alternatives by remember { mutableStateOf<List<String>>(emptyList()) }
    var best by remember { mutableFloatStateOf(-1f) }
    var error by remember { mutableStateOf("") }
    var checked by remember { mutableStateOf<Checked?>(null) }
    autoPlay(step.target)

    val start = rememberMic(speech = true, onDenied = { error = tr("برای تمرین گفتاری باید اجازه‌ی میکروفون و تشخیص گفتار را بدهی.", "Speaking practice needs microphone and speech recognition permission.", "口语练习需要麦克风和语音识别权限。") }) {
        app.tts.stop(); error = ""; partial = ""; listening = true
        app.stt.listen(p.settings.accent, { partial = it }, { alts ->
            listening = false
            alternatives = alts.filter { it.isNotBlank() }
            val scored = alts.map { it to TextUtil.speechMatch(it, step.target) }.maxByOrNull { it.second }
            heard = scored?.first ?: ""
            best = maxOf(best, scored?.second ?: 0f)
        }, { listening = false; error = it })
    }
    fun finish(v: Verdict?) {
        if (v != null) ctl.record(step, v)
        if (v == null) ctl.next() else checked = Checked(v, note = if (v == Verdict.WRONG) tr("اشکالی ندارد؛ این جمله دوباره برای تمرین می‌آید.", "No problem. This sentence will come back for practice.", "没关系，这个句子之后会再出现供你练习。") else "")
    }
    GradedFrame(tr("این جمله را بلند بگو", "Say this sentence aloud", "大声说出这个句子"), canCheck = false, checked = checked, onCheck = {}, onContinue = ctl::next, showCheck = false) {
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AudioButton({ app.tts.speak(step.target) }, size = 48.dp)
                Spacer(Modifier.width(6.dp))
                AudioButton({ app.tts.speak(step.target, slow = true) }, size = 40.dp, label = "🐢")
            }
            Spacer(Modifier.height(10.dp))
            val h = heard
            if (h == null) Fr(step.target, Modifier.fillMaxWidth(), style = MaterialTheme.typography.headlineSmall)
            else Ltr {
                @OptIn(ExperimentalLayoutApi::class)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextUtil.speechMatchedWords(h, step.target).forEach { (w, ok) ->
                        Fr(w, style = MaterialTheme.typography.headlineSmall, color = if (ok) extra.success else MaterialTheme.colorScheme.error)
                    }
                }
            }
            AutoText(step.fa, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(18.dp))
        if (checked == null) {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                if (app.stt.available) {
                    MicButton(listening, { if (listening) app.stt.stop() else start() })
                    Spacer(Modifier.height(8.dp))
                    Text(when {
                        listening -> partial.ifBlank { tr("دارم گوش می‌کنم…", "Listening…", "正在听…") }
                        heard != null -> tr("شنیدم: «${heard!!.ifBlank { "چیزی نشنیدم" }}»", "I heard: \"${heard!!.ifBlank { "nothing" }}\"", "我听到：“${heard!!.ifBlank { "什么也没听到" }}”")
                        else -> tr("میکروفون را بزن و جمله را بگو", "Tap the mic and say the sentence", "点麦克风，说出这个句子")
                    }, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    if (error.isNotBlank()) Text(error, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall, textAlign = TextAlign.Center)
                    if (best >= 0f) {
                        Spacer(Modifier.height(10.dp))
                        Text(tr("میزان تطابق: ${faNum((best * 100).toInt())}٪", "Match: ${(best * 100).toInt()}%", "匹配度：${(best * 100).toInt()}%"), style = MaterialTheme.typography.titleMedium,
                            color = if (best >= 0.7f) extra.success else MaterialTheme.colorScheme.error)
                        Spacer(Modifier.height(10.dp))
                        PrimaryButton(if (best >= 0.7f) tr("عالی، ادامه", "Great, continue", "很好，继续") else tr("ادامه", "Continue", "继续"), color = if (best >= 0.7f) extra.success else MaterialTheme.colorScheme.primary) {
                            finish(when { best >= 0.85f -> Verdict.CORRECT; best >= 0.7f -> Verdict.TYPO; else -> Verdict.WRONG })
                        }
                    }
                } else {
                    Text(tr("تشخیص گفتار روی این دستگاه فعال نیست. جمله را بشنو، بلند تکرار کن و خودت قضاوت کن.", "Speech recognition isn't available on this device. Listen, repeat aloud and judge for yourself.", "此设备不支持语音识别。请听句子、大声跟读，然后自己判断。"),
                        style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
                    Spacer(Modifier.height(12.dp))
                    PrimaryButton(tr("گفتم و خوب بود ✓", "I said it well ✓", "我说得不错 ✓"), color = extra.success) { finish(Verdict.CORRECT) }
                    Spacer(Modifier.height(8.dp))
                    SecondaryButton(tr("هنوز سخت است", "Still hard", "还是有点难"), Modifier.fillMaxWidth()) { finish(Verdict.WRONG) }
                }
                if (app.ai.audioConfigured || (app.tutor.configured && app.stt.available)) { Spacer(Modifier.height(12.dp)); PronunciationCoach(step.target, alternatives) }
                Spacer(Modifier.height(8.dp))
                TextButton(onClick = { finish(null) }) { Text(tr("الان نمی‌توانم صحبت کنم", "I can't speak right now", "现在不方便说话")) }
            }
        }
    }
}

// ---------- result ----------

@Composable
private fun ResultView(spec: SessionSpec, r: SessionResult, rw: SessionReward, onExit: () -> Unit, onNext: (() -> Unit)?) {
    val extra = LocalExtra.current
    Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Spacer(Modifier.height(24.dp))
        Text(if (r.accuracy >= 95) "🏆" else if (r.accuracy >= 80) "🎉" else "💪", fontSize = 72.sp)
        Text(if (r.accuracy >= 95) tr("بی‌نقص!", "Flawless!", "完美！") else if (r.accuracy >= 80) tr("آفرین!", "Well done!", "太棒了！") else tr("تمام شد!", "Done!", "完成！"), style = MaterialTheme.typography.headlineLarge)
        Text(spec.title, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        if (spec.lessonId != null) { Spacer(Modifier.height(8.dp)); Stars(rw.stars, size = 36) }
        Spacer(Modifier.height(20.dp))
        SectionCard {
            Row(Modifier.fillMaxWidth()) {
                Stat("⭐", "+${faNum(rw.xp)}", tr("امتیاز", "XP", "积分"))
                Stat("🎯", if (r.total > 0) tr("${faNum(r.accuracy)}٪", "${r.accuracy}%", "${r.accuracy}%") else "—", tr("دقت", "Accuracy", "正确率"))
                Stat("⏱", "${faNum(r.seconds / 60)}:${faNum2(r.seconds % 60)}", tr("زمان", "Time", "用时"))
            }
        }
        if (rw.streakExtended) {
            Spacer(Modifier.height(12.dp))
            Banner(tr("🔥 زنجیره‌ی تو: ${faNum(rw.streak)} روز", "🔥 Your streak: ${rw.streak} ${if (rw.streak == 1) "day" else "days"}", "🔥 连续学习：${rw.streak} 天"), MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        }
        if (rw.goalReached) {
            Spacer(Modifier.height(12.dp))
            Banner(tr("✅ هدف امروز کامل شد!", "✅ Today's goal reached!", "✅ 今日目标已完成！"), extra.successContainer, extra.success)
        }
        rw.newAchievements.forEach {
            Spacer(Modifier.height(12.dp))
            Banner(tr("${it.emoji} نشان تازه: ${it.title} — ${it.desc}", "${it.emoji} New badge: ${it.title} — ${it.desc}", "${it.emoji} 新徽章：${it.title} — ${it.desc}"), MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        }
        Spacer(Modifier.height(28.dp))
        if (onNext != null) {
            PrimaryButton(tr("جلسه‌ی بعدی", "Next session", "下一节"), onClick = onNext)
            Spacer(Modifier.height(10.dp))
            SecondaryButton(tr("برای الان کافی است", "That's enough for now", "今天先到这里"), Modifier.fillMaxWidth(), onClick = onExit)
        } else PrimaryButton(tr("ادامه", "Continue", "继续"), onClick = onExit)
    }
}
