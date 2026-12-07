package app.captef.ui.session

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.captef.LocalApp
import app.captef.ai.Feedback
import kotlin.io.encoding.Base64
import app.captef.ai.PronFeedback
import app.captef.SystemFileSystem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okio.Path.Companion.toPath
import app.captef.domain.SpeakTask
import app.captef.domain.TextUtil
import app.captef.domain.WriteTask
import app.captef.i18n.tr
import app.captef.ui.components.*
import app.captef.ui.theme.LocalExtra
import kotlinx.coroutines.launch

/** Renders an AI evaluation (writing or speaking). */
@Composable
fun FeedbackView(f: Feedback, modifier: Modifier = Modifier) {
    val app = LocalApp.current
    val extra = LocalExtra.current
    Column(modifier.fillMaxWidth()) {
        SectionCard(color = MaterialTheme.colorScheme.primaryContainer) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("ارزیابی مربی هوشمند", "AI coach feedback", "AI 教练评估"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                if (f.level.isNotBlank()) Pill(tr("سطح ${f.level}", "Level ${f.level}", "水平 ${f.level}"), color = MaterialTheme.colorScheme.primary, content = MaterialTheme.colorScheme.onPrimary)
                if (f.nclc.isNotBlank()) { Spacer(Modifier.width(6.dp)); Pill("NCLC ${f.nclc}") }
            }
            if (f.summary.isNotBlank()) AutoText(f.summary, Modifier.fillMaxWidth().padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text(tr("تخمین هوش مصنوعی است، نه نمره‌ی رسمی.", "This is an AI estimate, not an official score.", "这是 AI 估计，不是正式分数。"), Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        val scores = listOf(tr("انجام تکلیف", "Task", "任务完成") to f.task, tr("انسجام و وضوح", "Coherence", "连贯与清晰") to f.organisation, tr("واژگان", "Vocabulary", "词汇") to f.lexis, tr("دستور و املا", "Grammar & spelling", "语法与拼写") to f.grammar).filter { it.second >= 0 }
        if (scores.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            SectionCard {
                scores.forEach { (label, s) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.width(110.dp), style = MaterialTheme.typography.bodyMedium)
                        Bar(s.coerceIn(0, 5) / 5f, Modifier.weight(1f), color = if (s >= 4) extra.success else if (s >= 3) extra.gold else MaterialTheme.colorScheme.error)
                        Text("${faNum(s.coerceIn(0, 5))}/${faNum(5)}", Modifier.width(44.dp).padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        if (f.strengths.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(tr("نقاط قوت", "Strengths", "优点"), style = MaterialTheme.typography.titleSmall)
            f.strengths.forEach { Bullet(it, mark = "✓") }
        }
        if (f.errors.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(tr("اصلاح‌ها", "Corrections", "修改"), style = MaterialTheme.typography.titleSmall)
            f.errors.forEach { e ->
                Column(Modifier.fillMaxWidth().padding(vertical = 4.dp).clip(MaterialTheme.shapes.medium).background(MaterialTheme.colorScheme.surface).padding(10.dp)) {
                    if (e.wrong.isNotBlank()) Fr("✗ ${e.wrong}", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.error)
                    if (e.right.isNotBlank()) Fr("✓ ${e.right}", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, color = extra.success, fontWeight = FontWeight.Medium)
                    if (e.why.isNotBlank()) AutoText(e.why, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (f.improved.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("نسخه‌ی بهترِ همین متن", "An improved version of your text", "改进后的版本"), Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                AudioButton({ app.tts.speak(f.improved) }, size = 36.dp)
            }
            SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) { Fr(f.improved, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge) }
        }
        if (f.tips.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text(tr("قدم بعدی", "Next step", "下一步"), style = MaterialTheme.typography.titleSmall)
            f.tips.forEach { Bullet(it, mark = "→") }
        }
    }
}

@Composable
fun ModelAnswer(title: String, model: String, extra: @Composable ColumnScope.() -> Unit = {}) {
    val app = LocalApp.current
    SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
            AudioButton({ app.tts.speak(model) }, size = 36.dp)
        }
        Fr(model, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge)
        extra()
    }
}

@Composable
fun Checklist(items: List<String>) {
    val done = remember { mutableStateListOf<Int>() }
    items.forEachIndexed { i, item ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Checkbox(checked = i in done, onCheckedChange = { if (it) done.add(i) else done.remove(i) })
            AutoText(item, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** Shared editor + evaluation for unit writing tasks and TEF writing. */
@Composable
fun WritingWorkspace(
    prompt: String,
    minWords: Int,
    model: String,
    checklist: List<String>,
    level: String,
    tefSection: String?,
    value: TextFieldValue,
    onChange: (TextFieldValue) -> Unit,
    locked: Boolean = false,
) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    var feedback by remember { mutableStateOf<Feedback?>(null) }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var showModel by remember { mutableStateOf(false) }
    val words = TextUtil.wordCount(value.text)
    val extra = LocalExtra.current

    FrenchField(value, onChange, singleLine = false, minLines = 6, enabled = !locked && feedback == null, placeholder = tr("اینجا به فرانسه بنویس…", "Write in French here…", "在这里用法语写…"))
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(tr("${faNum(words)} کلمه", if (words == 1) "1 word" else "$words words", "$words 个词"), style = MaterialTheme.typography.labelLarge, color = if (words >= minWords) extra.success else MaterialTheme.colorScheme.onSurfaceVariant)
        Text(tr("  /  حداقل ${faNum(minWords)}", "  /  min. $minWords", "  /  至少 $minWords"), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(10.dp))
    if (loading) Loading(tr("مربی هوشمند دارد متنت را می‌خواند…", "The AI coach is reading your text…", "AI 教练正在阅读你的文章…"))
    else if (feedback == null) {
        if (app.tutor.configured) {
            PrimaryButton(tr("ارزیابی با هوش مصنوعی", "Check with AI", "用 AI 评估"), enabled = words >= 3) {
                loading = true; error = ""
                scope.launch {
                    app.tutor.evaluateWriting(prompt, value.text, level, tefSection).onSuccess { feedback = it }.onFailure { error = it.message ?: tr("خطا", "Error", "出错了") }
                    loading = false
                }
            }
        } else {
            Banner(tr("برای تصحیح خودکار، کلید هوش مصنوعی (Gemini یا OpenRouter رایگان، یا Claude) را در تنظیمات وارد کن. فعلاً با نمونه‌ی پاسخ مقایسه کن.", "For automatic correction, add an AI key (free Gemini or OpenRouter, or Claude) in Settings. For now, compare with the model answer.", "如需自动批改，请在设置中填入 AI 密钥（免费的 Gemini 或 OpenRouter，或 Claude）。现在可以先对照参考答案。"), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (error.isNotBlank()) AutoText(error, Modifier.fillMaxWidth().padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    feedback?.let { Spacer(Modifier.height(6.dp)); FeedbackView(it) }
    Spacer(Modifier.height(10.dp))
    if (!showModel) SecondaryButton(tr("نمایش نمونه‌ی پاسخ", "Show model answer", "查看参考答案"), Modifier.fillMaxWidth()) { showModel = true }
    else {
        ModelAnswer(tr("نمونه‌ی پاسخ", "Model answer", "参考答案"), model)
        if (checklist.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text(tr("خودارزیابی", "Self-check", "自我检查"), style = MaterialTheme.typography.titleSmall)
            Checklist(checklist)
        }
    }
}

@Composable
fun WriteTaskView(step: WriteTask, onNext: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue("")) }
    Column(Modifier.fillMaxSize().imePadding()) {
        TeachFrame(onNext = onNext) {
            Text(tr("✍️ نوشتن", "✍️ Writing", "✍️ 写作"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
            AutoText(step.task.prompt, Modifier.fillMaxWidth().padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
            WritingWorkspace(step.task.prompt, step.task.minWords, step.task.model, step.task.checklist, step.level, null, value, { value = it })
        }
    }
}

@Composable
fun SpeakTaskView(step: SpeakTask, onNext: () -> Unit) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val p by app.store.state.collectAsStateWithLifecycle()
    var transcript by remember { mutableStateOf(TextFieldValue("")) }
    var listening by remember { mutableStateOf(false) }
    var partial by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }
    var feedback by remember { mutableStateOf<Feedback?>(null) }
    var loading by remember { mutableStateOf(false) }
    var showModel by remember { mutableStateOf(false) }

    val start = rememberMic(speech = true, onDenied = { error = tr("برای تمرین گفتاری باید اجازه‌ی میکروفون و تشخیص گفتار را بدهی.", "Speaking practice needs microphone and speech recognition permission.", "口语练习需要麦克风和语音识别权限。") }) {
        app.tts.stop(); error = ""; partial = ""; listening = true
        app.stt.listen(p.settings.accent, { partial = it }, { alts ->
            listening = false
            alts.firstOrNull()?.let { transcript = TextFieldValue((transcript.text + " " + it).trim()) }
        }, { listening = false; error = it })
    }
    TeachFrame(onNext = { app.stt.stop(); onNext() }) {
        Text(tr("🗣️ گفتن", "🗣️ Speaking", "🗣️ 口语"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        AutoText(step.task.prompt, Modifier.fillMaxWidth().padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
        if (step.task.hints.isNotEmpty()) SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(tr("برای شروع:", "To get started:", "开头可以这样说："), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            step.task.hints.forEach { Fr(it, Modifier.fillMaxWidth().padding(top = 2.dp), style = MaterialTheme.typography.bodyLarge) }
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (app.stt.available) {
                MicButton(listening, { if (listening) app.stt.stop() else start() })
                Text(if (listening) partial.ifBlank { tr("دارم گوش می‌کنم…", "Listening…", "正在听…") } else tr("بزن و حرف بزن؛ می‌توانی چند بار ادامه بدهی", "Tap and speak. You can continue several times", "点击后开始说，可以多次接着说"),
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text(tr("تشخیص گفتار در دسترس نیست؛ بلند بگو و بعد با نمونه مقایسه کن.", "Speech recognition isn't available. Say it aloud, then compare with the model.", "语音识别不可用。请大声说出来，再对照参考答案。"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (error.isNotBlank()) Text(error, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (transcript.text.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text(tr("آنچه شنیدم (می‌توانی اصلاح کنی):", "What I heard (you can correct it):", "我听到的内容（可以修改）："), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FrenchField(transcript, { transcript = it }, singleLine = false, minLines = 2, enabled = feedback == null)
            Spacer(Modifier.height(8.dp))
            if (loading) Loading(tr("در حال ارزیابی…", "Evaluating…", "正在评估…"))
            else if (feedback == null && app.tutor.configured) PrimaryButton(tr("ارزیابی با هوش مصنوعی", "Check with AI", "用 AI 评估")) {
                loading = true
                scope.launch {
                    app.tutor.evaluateSpeaking(step.task.prompt, transcript.text, step.level, null).onSuccess { feedback = it }.onFailure { error = it.message ?: tr("خطا", "Error", "出错了") }
                    loading = false
                }
            }
        }
        feedback?.let { Spacer(Modifier.height(6.dp)); FeedbackView(it) }
        Spacer(Modifier.height(10.dp))
        if (!showModel) SecondaryButton(tr("نمایش نمونه‌ی پاسخ", "Show model answer", "查看参考答案"), Modifier.fillMaxWidth()) { showModel = true }
        else ModelAnswer(tr("نمونه‌ی پاسخ", "Model answer", "参考答案"), step.task.model)
    }
}

/**
 * Pronunciation feedback. With a Gemini or OpenRouter key, a free audio model listens to the recording itself.
 * Otherwise the text AI infers likely problems from what the speech recognizer in [SayView] understood.
 */
@Composable
fun PronunciationCoach(target: String, heard: List<String>) {
    val app = LocalApp.current
    val scope = rememberCoroutineScope()
    val extra = LocalExtra.current
    val audio = app.ai.audioConfigured
    var recording by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<PronFeedback?>(null) }
    var analysed by remember { mutableStateOf<List<String>?>(null) }
    var error by remember { mutableStateOf("") }
    val file = remember { "${app.cacheDir}/audio/pron.wav" }
    fun size(): Long = try { SystemFileSystem.metadataOrNull(file.toPath())?.size ?: 0L } catch (_: Exception) { 0L }
    DisposableEffect(Unit) { onDispose { if (audio) { app.recorder.stop(); app.recorder.stopPlayback() } } }

    val startRecording = rememberMic(onDenied = { error = tr("اجازه‌ی میکروفون لازم است.", "Microphone permission is needed.", "需要麦克风权限。") }) {
        app.tts.stop(); app.stt.stop(); error = ""; result = null
        recording = app.recorder.start(file, maxSeconds = 20)
        if (!recording) error = tr("ضبط صدا شروع نشد.", "Recording didn't start.", "录音未能开始。")
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp)) {
        Text(if (audio) tr("🎧 تحلیل تلفظ از روی صدای خودت (${app.ai.listener?.title.orEmpty()})", "🎧 Pronunciation check from your own voice (${app.ai.listener?.title.orEmpty()})", "🎧 根据你的录音分析发音（${app.ai.listener?.title.orEmpty()}）") else tr("🤖 تحلیل تلفظ", "🤖 Pronunciation check", "🤖 发音分析"), style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        when {
            loading -> Loading(if (audio) tr("مدل دارد به صدایت گوش می‌دهد…", "The model is listening to your voice…", "模型正在听你的录音…") else tr("در حال تحلیل…", "Analysing…", "正在分析…"))
            audio && recording -> PrimaryButton(tr("⏹ پایان ضبط و تحلیل", "⏹ Stop and analyse", "⏹ 停止录音并分析"), color = MaterialTheme.colorScheme.secondary) {
                recording = false; loading = true
                scope.launch {
                    val b64 = withContext(Dispatchers.Default) {
                        app.recorder.stop()
                        if (size() > 4000) Base64.encode(SystemFileSystem.read(file.toPath()) { readByteArray() }) else null
                    }
                    if (b64 == null) error = tr("صدایی ضبط نشد.", "No sound was recorded.", "没有录到声音。")
                    else app.tutor.pronunciationAudio(b64, target).onSuccess { result = it }.onFailure { error = it.message ?: tr("خطا", "Error", "出错了") }
                    loading = false
                }
            }
            audio -> Row {
                SecondaryButton(if (result == null) tr("⏺ ضبط کن", "⏺ Record", "⏺ 录音") else tr("⏺ دوباره", "⏺ Again", "⏺ 再录一次"), Modifier.weight(1f), onClick = startRecording)
                if (result != null && size() > 0) { Spacer(Modifier.width(8.dp)); SecondaryButton(tr("▶ صدای خودم", "▶ My recording", "▶ 我的录音"), Modifier.weight(1f)) { app.recorder.play(file) } }
            }
            heard.isEmpty() -> AutoText(tr("اول میکروفون را بزن و جمله را بگو؛ بعد هوش مصنوعی از روی آنچه گوشی شنیده، اشکال‌های احتمالی را می‌گوید.", "First tap the mic and say the sentence. The AI then points out likely problems from what your phone heard.", "先点麦克风说出句子，AI 会根据手机听到的内容指出可能的问题。"),
                Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            analysed != heard -> SecondaryButton(tr("تحلیل آخرین تلاش", "Analyse my last try", "分析最近一次尝试"), Modifier.fillMaxWidth()) {
                loading = true; error = ""
                val attempt = heard
                scope.launch {
                    app.tutor.pronunciation(attempt, target)
                        .onSuccess { result = it; analysed = attempt }
                        .onFailure { error = it.message ?: tr("خطا", "Error", "出错了") }
                    loading = false
                }
            }
        }
        if (error.isNotBlank()) AutoText(error, Modifier.fillMaxWidth().padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        result?.let { r ->
            Spacer(Modifier.height(8.dp))
            if (r.score >= 0) Text(tr("امتیاز تلفظ${if (audio) "" else " (تخمینی)"}: ${faNum(r.score)} از ۱۰۰", "Pronunciation score${if (audio) "" else " (estimate)"}: ${r.score}/100", "发音得分${if (audio) "" else "（估计）"}：${r.score}/100"), style = MaterialTheme.typography.titleMedium, color = if (r.score >= 70) extra.success else extra.warn)
            if (r.heard.isNotBlank()) Fr("« ${r.heard} »", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (r.summary.isNotBlank()) AutoText(r.summary, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodyMedium)
            r.issues.forEach { i ->
                Column(Modifier.fillMaxWidth().padding(top = 6.dp)) {
                    Fr("${i.wrong} → ${i.right}", Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                    if (i.why.isNotBlank()) AutoText(i.why, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}
