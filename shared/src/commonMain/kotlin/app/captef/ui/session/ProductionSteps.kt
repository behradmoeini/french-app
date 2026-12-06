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
                Text("ارزیابی مربی هوشمند", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                if (f.level.isNotBlank()) Pill("سطح ${f.level}", color = MaterialTheme.colorScheme.primary, content = MaterialTheme.colorScheme.onPrimary)
                if (f.nclc.isNotBlank()) { Spacer(Modifier.width(6.dp)); Pill("NCLC ${f.nclc}") }
            }
            if (f.summary.isNotBlank()) AutoText(f.summary, Modifier.fillMaxWidth().padding(top = 8.dp), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onPrimaryContainer)
            Text("تخمین هوش مصنوعی است، نه نمره‌ی رسمی.", Modifier.padding(top = 4.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onPrimaryContainer)
        }
        val scores = listOf("انجام تکلیف" to f.task, "انسجام و وضوح" to f.organisation, "واژگان" to f.lexis, "دستور و املا" to f.grammar).filter { it.second >= 0 }
        if (scores.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            SectionCard {
                scores.forEach { (label, s) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(label, Modifier.width(110.dp), style = MaterialTheme.typography.bodyMedium)
                        Bar(s.coerceIn(0, 5) / 5f, Modifier.weight(1f), color = if (s >= 4) extra.success else if (s >= 3) extra.gold else MaterialTheme.colorScheme.error)
                        Text("${faNum(s.coerceIn(0, 5))}/۵", Modifier.width(44.dp).padding(start = 8.dp), style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        if (f.strengths.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("نقاط قوت", style = MaterialTheme.typography.titleSmall)
            f.strengths.forEach { Bullet(it, mark = "✓") }
        }
        if (f.errors.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("اصلاح‌ها", style = MaterialTheme.typography.titleSmall)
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
                Text("نسخه‌ی بهترِ همین متن", Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                AudioButton({ app.tts.speak(f.improved) }, size = 36.dp)
            }
            SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) { Fr(f.improved, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge) }
        }
        if (f.tips.isNotEmpty()) {
            Spacer(Modifier.height(10.dp))
            Text("قدم بعدی", style = MaterialTheme.typography.titleSmall)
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

    FrenchField(value, onChange, singleLine = false, minLines = 6, enabled = !locked && feedback == null, placeholder = "اینجا به فرانسه بنویس…")
    Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("${faNum(words)} کلمه", style = MaterialTheme.typography.labelLarge, color = if (words >= minWords) extra.success else MaterialTheme.colorScheme.onSurfaceVariant)
        Text("  /  حداقل ${faNum(minWords)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
    Spacer(Modifier.height(10.dp))
    if (loading) Loading("مربی هوشمند دارد متنت را می‌خواند…")
    else if (feedback == null) {
        if (app.tutor.configured) {
            PrimaryButton("ارزیابی با هوش مصنوعی", enabled = words >= 3) {
                loading = true; error = ""
                scope.launch {
                    app.tutor.evaluateWriting(prompt, value.text, level, tefSection).onSuccess { feedback = it }.onFailure { error = it.message ?: "خطا" }
                    loading = false
                }
            }
        } else {
            Banner("برای تصحیح خودکار، کلید هوش مصنوعی (Gemini یا OpenRouter رایگان، یا Claude) را در تنظیمات وارد کن. فعلاً با نمونه‌ی پاسخ مقایسه کن.", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant)
        }
        if (error.isNotBlank()) AutoText(error, Modifier.fillMaxWidth().padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
    }
    feedback?.let { Spacer(Modifier.height(6.dp)); FeedbackView(it) }
    Spacer(Modifier.height(10.dp))
    if (!showModel) SecondaryButton("نمایش نمونه‌ی پاسخ", Modifier.fillMaxWidth()) { showModel = true }
    else {
        ModelAnswer("نمونه‌ی پاسخ", model)
        if (checklist.isNotEmpty()) {
            Spacer(Modifier.height(8.dp))
            Text("خودارزیابی", style = MaterialTheme.typography.titleSmall)
            Checklist(checklist)
        }
    }
}

@Composable
fun WriteTaskView(step: WriteTask, onNext: () -> Unit) {
    var value by remember { mutableStateOf(TextFieldValue("")) }
    Column(Modifier.fillMaxSize().imePadding()) {
        TeachFrame(onNext = onNext) {
            Text("✍️ نوشتن", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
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

    val start = rememberMic(speech = true, onDenied = { error = "برای تمرین گفتاری باید اجازه‌ی میکروفون و تشخیص گفتار را بدهی." }) {
        app.tts.stop(); error = ""; partial = ""; listening = true
        app.stt.listen(p.settings.accent, { partial = it }, { alts ->
            listening = false
            alts.firstOrNull()?.let { transcript = TextFieldValue((transcript.text + " " + it).trim()) }
        }, { listening = false; error = it })
    }
    TeachFrame(onNext = { app.stt.stop(); onNext() }) {
        Text("🗣️ گفتن", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        AutoText(step.task.prompt, Modifier.fillMaxWidth().padding(vertical = 8.dp), style = MaterialTheme.typography.titleMedium)
        if (step.task.hints.isNotEmpty()) SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text("برای شروع:", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            step.task.hints.forEach { Fr(it, Modifier.fillMaxWidth().padding(top = 2.dp), style = MaterialTheme.typography.bodyLarge) }
        }
        Spacer(Modifier.height(14.dp))
        Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
            if (app.stt.available) {
                MicButton(listening, { if (listening) app.stt.stop() else start() })
                Text(if (listening) partial.ifBlank { "دارم گوش می‌کنم…" } else "بزن و حرف بزن؛ می‌توانی چند بار ادامه بدهی",
                    Modifier.padding(top = 8.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else Text("تشخیص گفتار در دسترس نیست؛ بلند بگو و بعد با نمونه مقایسه کن.", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (error.isNotBlank()) Text(error, Modifier.padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        }
        if (transcript.text.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Text("آنچه شنیدم (می‌توانی اصلاح کنی):", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            FrenchField(transcript, { transcript = it }, singleLine = false, minLines = 2, enabled = feedback == null)
            Spacer(Modifier.height(8.dp))
            if (loading) Loading("در حال ارزیابی…")
            else if (feedback == null && app.tutor.configured) PrimaryButton("ارزیابی با هوش مصنوعی") {
                loading = true
                scope.launch {
                    app.tutor.evaluateSpeaking(step.task.prompt, transcript.text, step.level, null).onSuccess { feedback = it }.onFailure { error = it.message ?: "خطا" }
                    loading = false
                }
            }
        }
        feedback?.let { Spacer(Modifier.height(6.dp)); FeedbackView(it) }
        Spacer(Modifier.height(10.dp))
        if (!showModel) SecondaryButton("نمایش نمونه‌ی پاسخ", Modifier.fillMaxWidth()) { showModel = true }
        else ModelAnswer("نمونه‌ی پاسخ", step.task.model)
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

    val startRecording = rememberMic(onDenied = { error = "اجازه‌ی میکروفون لازم است." }) {
        app.tts.stop(); app.stt.stop(); error = ""; result = null
        recording = app.recorder.start(file, maxSeconds = 20)
        if (!recording) error = "ضبط صدا شروع نشد."
    }
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.surfaceContainerHigh).padding(12.dp)) {
        Text(if (audio) "🎧 تحلیل تلفظ از روی صدای خودت (${app.ai.listener?.title.orEmpty()})" else "🤖 تحلیل تلفظ", style = MaterialTheme.typography.titleSmall)
        Spacer(Modifier.height(6.dp))
        when {
            loading -> Loading(if (audio) "مدل دارد به صدایت گوش می‌دهد…" else "در حال تحلیل…")
            audio && recording -> PrimaryButton("⏹ پایان ضبط و تحلیل", color = MaterialTheme.colorScheme.secondary) {
                recording = false; loading = true
                scope.launch {
                    val b64 = withContext(Dispatchers.Default) {
                        app.recorder.stop()
                        if (size() > 4000) Base64.encode(SystemFileSystem.read(file.toPath()) { readByteArray() }) else null
                    }
                    if (b64 == null) error = "صدایی ضبط نشد."
                    else app.tutor.pronunciationAudio(b64, target).onSuccess { result = it }.onFailure { error = it.message ?: "خطا" }
                    loading = false
                }
            }
            audio -> Row {
                SecondaryButton(if (result == null) "⏺ ضبط کن" else "⏺ دوباره", Modifier.weight(1f), onClick = startRecording)
                if (result != null && size() > 0) { Spacer(Modifier.width(8.dp)); SecondaryButton("▶ صدای خودم", Modifier.weight(1f)) { app.recorder.play(file) } }
            }
            heard.isEmpty() -> AutoText("اول میکروفون را بزن و جمله را بگو؛ بعد هوش مصنوعی از روی آنچه گوشی شنیده، اشکال‌های احتمالی را می‌گوید.",
                Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            analysed != heard -> SecondaryButton("تحلیل آخرین تلاش", Modifier.fillMaxWidth()) {
                loading = true; error = ""
                val attempt = heard
                scope.launch {
                    app.tutor.pronunciation(attempt, target)
                        .onSuccess { result = it; analysed = attempt }
                        .onFailure { error = it.message ?: "خطا" }
                    loading = false
                }
            }
        }
        if (error.isNotBlank()) AutoText(error, Modifier.fillMaxWidth().padding(top = 6.dp), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        result?.let { r ->
            Spacer(Modifier.height(8.dp))
            if (r.score >= 0) Text("امتیاز تلفظ${if (audio) "" else " (تخمینی)"}: ${faNum(r.score)} از ۱۰۰", style = MaterialTheme.typography.titleMedium, color = if (r.score >= 70) extra.success else extra.warn)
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
