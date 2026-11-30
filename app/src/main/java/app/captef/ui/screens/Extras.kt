package app.captef.ui.screens

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.captef.LocalApp
import app.captef.ai.ModelInfo
import app.captef.ai.Msg
import app.captef.data.Settings
import app.captef.domain.*
import app.captef.notify.ReminderWorker
import app.captef.ui.LocalNav
import app.captef.ui.components.*
import app.captef.ui.theme.LocalExtra
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

// ---------- Settings ----------

@Composable
fun SettingsScreen(onCheckUpdate: () -> Unit, updateStatus: String) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val p by app.store.state.collectAsStateWithLifecycle()
    val s = p.settings
    fun set(f: (Settings) -> Settings) = app.store.update { it.copy(settings = f(it.settings)) }
    var key by remember { mutableStateOf(app.secrets.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var test by remember { mutableStateOf("") }
    var picker by remember { mutableStateOf(false) }
    var io by remember { mutableStateOf("") }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri != null) io = try { ctx.contentResolver.openOutputStream(uri)?.use { it.write(app.store.exportJson().toByteArray()) }; "پشتیبان ذخیره شد." } catch (_: Exception) { "ذخیره نشد." }
    }
    val import = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) io = try {
            val text = ctx.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }.orEmpty()
            if (app.store.importJson(text)) "پیشرفت بازیابی شد." else "این فایل پشتیبان معتبر نیست."
        } catch (_: Exception) { "خواندن فایل ناموفق بود." }
    }
    LaunchedEffect(s.ttsRate, s.accent) { app.tts.configure(s.ttsRate, s.accent) }

    Page("تنظیمات", onBack = nav::pop) {
        Text("هدف روزانه", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30 to "سبک", 50 to "معمولی", 80 to "جدی", 120 to "فشرده").forEach { (xp, label) ->
                FilterChip(selected = s.dailyGoalXp == xp, onClick = { set { it.copy(dailyGoalXp = xp) } }, label = { Text("$label · ${faNum(xp)}") })
            }
        }
        Text("هر جلسه‌ی ۵ دقیقه‌ای حدود ۲۰ تا ۳۵ امتیاز دارد.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Text("صدا", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Text("سرعت گفتار: ${faNum((s.ttsRate * 100).toInt())}٪", style = MaterialTheme.typography.bodyMedium)
        Slider(value = s.ttsRate, onValueChange = { v -> set { it.copy(ttsRate = v) } }, valueRange = 0.6f..1.2f, steps = 5)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = s.accent == "fr-FR", onClick = { set { it.copy(accent = "fr-FR") } }, label = { Text("لهجه‌ی فرانسه") })
            FilterChip(selected = s.accent == "fr-CA", onClick = { set { it.copy(accent = "fr-CA") } }, label = { Text("لهجه‌ی کانادا") })
            AudioButton({ app.tts.speak("Bonjour ! Bienvenue dans votre cours de français.") }, size = 40.dp)
        }
        TextButton(onClick = { app.tts.installVoices(ctx) }) { Text("نصب یا به‌روزرسانی صدای فرانسه") }
        Toggle("پخش خودکار صدا در تمرین‌ها", s.autoPlayAudio) { v -> set { it.copy(autoPlayAudio = v) } }
        Toggle("نمایش معادل انگلیسی واژه‌ها", s.showEnglish) { v -> set { it.copy(showEnglish = v) } }
        Toggle("یادآوری روزانه (فقط وقتی هدف روز کامل نشده)", s.reminders) { v ->
            set { it.copy(reminders = v) }
            ReminderWorker.schedule(ctx, v)
            if (v && Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
        }

        Text("هوش مصنوعی (OpenRouter)", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Text("برای تصحیح نوشته، مکالمه با آزمونگر، تحلیل تلفظ و ساخت تمرین تازه. کلید را از openrouter.ai/keys بگیر؛ فقط روی همین گوشی ذخیره می‌شود.",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = key, onValueChange = { key = it.trim(); app.secrets.apiKey = key; test = "" }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            singleLine = true, label = { Text("کلید API") }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "پنهان" else "نمایش") } })
        OutlinedTextField(value = s.model, onValueChange = { v -> set { it.copy(model = v.trim()) } }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            singleLine = true, label = { Text("مدل") }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("انتخاب از فهرست") { picker = true }
            SecondaryButton("آزمایش اتصال", enabled = key.isNotBlank()) {
                test = "در حال آزمایش…"
                scope.launch { test = app.ai.chat(listOf(Msg("user", "Réponds uniquement : OK")), maxTokens = 20).fold({ "✓ وصل شد." }, { it.message ?: "خطا" }) }
            }
        }
        if (test.isNotBlank()) AutoText(test, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
        Text("برای تحلیل تلفظ مدلی لازم است که ورودی صوتی بپذیرد (در فهرست با 🎧 مشخص شده).", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Text("به‌روزرسانی", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Text("نسخه‌ی نصب‌شده: ${app.version}", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SecondaryButton("بررسی نسخه‌ی جدید", onClick = onCheckUpdate)
            Spacer(Modifier.width(10.dp))
            Text(updateStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Text("پشتیبان پیشرفت", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SecondaryButton("ذخیره در فایل") { export.launch("cap-tef-progress.json") }
            SecondaryButton("بازیابی از فایل") { import.launch(arrayOf("application/json", "*/*")) }
        }
        if (io.isNotBlank()) Text(io, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
    }
    if (picker) ModelPicker(onPick = { m -> set { it.copy(model = m) }; picker = false }, onDismiss = { picker = false })
}

@Composable
private fun Toggle(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = value, onCheckedChange = onChange)
    }
}

@Composable
private fun ModelPicker(onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val app = LocalApp.current
    var models by remember { mutableStateOf<List<ModelInfo>?>(null) }
    var error by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var audioOnly by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { app.ai.models().onSuccess { models = it }.onFailure { error = it.message ?: "خطا" } }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            Column(Modifier.padding(16.dp)) {
                Text("انتخاب مدل", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 6.dp), singleLine = true, label = { Text("جست‌وجو") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(audioOnly, { audioOnly = it }); Text("فقط مدل‌های دارای ورودی صوتی 🎧") }
                val list = models
                when {
                    error.isNotBlank() -> Text(error, color = MaterialTheme.colorScheme.error)
                    list == null -> Loading("در حال دریافت فهرست…")
                    else -> LazyColumn(Modifier.weight(1f)) {
                        items(list.filter { (!audioOnly || it.audio) && it.id.contains(query, ignoreCase = true) }.take(200), key = { it.id }) { m ->
                            Column(Modifier.fillMaxWidth().clickable { onPick(m.id) }.padding(vertical = 8.dp)) {
                                Fr((if (m.audio) "🎧 " else "") + m.id, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                if (m.promptPrice >= 0) Fr("$" + String.format(java.util.Locale.US, "%.2f", m.promptPrice * 1_000_000) + " / 1M input tokens", Modifier.fillMaxWidth(),
                                    style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        }
                    }
                }
                TextButton(onClick = onDismiss, modifier = Modifier.align(Alignment.End)) { Text("بستن") }
            }
        }
    }
}

// ---------- Resources ----------

@Composable
fun ResourcesScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val ctx = LocalContext.current
    Page("منابع پیشنهادی", onBack = nav::pop) {
        Text("این برنامه پایه را می‌سازد؛ برای رسیدن به B2 باید هر روز فرانسه‌ی واقعی هم بشنوی و بخوانی. این‌ها بهترین منابع رایگان و کتاب‌های مرجع هستند.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        app.content.resources.groups.forEach { g ->
            Text("${g.emoji} ${g.title}", Modifier.padding(top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
            g.items.forEach { r ->
                SectionCard(Modifier.padding(vertical = 4.dp), padding = 12.dp, onClick = if (r.url.isNotBlank()) ({
                    try { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(r.url)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) } catch (_: Exception) {}
                }) else null) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Fr(r.title, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall)
                        if (r.level.isNotBlank()) Ltr { Pill(r.level) }
                    }
                    AutoText(r.desc, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

// ---------- Speed match ----------

@Composable
fun MatchGameScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val extra = LocalExtra.current
    var left by remember { mutableIntStateOf(60) }
    var score by remember { mutableIntStateOf(0) }
    var board by remember { mutableIntStateOf(0) }
    var over by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (left > 0) { delay(1000); left -= 1 }
        over = true
        app.store.update { p ->
            val r = SessionResult(SessionKind.LISTENING, null, List(score) { Answer(null, Skill.VOCAB, Verdict.CORRECT) }, 60, true)
            Game.apply(p, r, TextUtil.today()).first.let { it.copy(bestMatchScore = maxOf(it.bestMatchScore, score)) }
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        TopBar("جفت‌یابی سرعتی", onBack = nav::pop) { Pill("⏱ ${faNum(left)}", Modifier.padding(end = 8.dp)); Pill("⚡ ${faNum(score)}", Modifier.padding(end = 12.dp), color = MaterialTheme.colorScheme.tertiaryContainer) }
        if (over) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("⚡", fontSize = 72.sp)
                Text("${faNum(score)} جفت", style = MaterialTheme.typography.displaySmall)
                Text("رکورد تو: ${faNum(maxOf(app.store.value.bestMatchScore, score))}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                PrimaryButton("بازگشت") { nav.pop() }
            }
        } else key(board) {
            val pairs = remember { app.builder.matchPairs(app.store.value, 5) }
            val leftCol = remember { pairs.map { it.first }.shuffled() }
            val rightCol = remember { pairs.map { it.second }.shuffled() }
            val sol = remember { pairs.toMap() }
            val done = remember { mutableStateListOf<String>() }
            var selL by remember { mutableStateOf<String?>(null) }
            var selR by remember { mutableStateOf<String?>(null) }
            var wrong by remember { mutableStateOf(false) }
            LaunchedEffect(selL, selR) {
                val l = selL; val r = selR
                if (l != null && r != null) {
                    if (sol[l] == r) { done.add(l); score += 1 } else { wrong = true; delay(300); wrong = false }
                    selL = null; selR = null
                    if (done.size == pairs.size) board += 1
                }
            }
            Ltr {
                Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    listOf(leftCol to true, rightCol to false).forEach { (col, isLeft) ->
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            col.forEach { w ->
                                val matched = if (isLeft) w in done else done.any { sol[it] == w }
                                val sel = if (isLeft) selL == w else selR == w
                                val bg = when { matched -> extra.successContainer; sel && wrong -> MaterialTheme.colorScheme.errorContainer; sel -> MaterialTheme.colorScheme.primaryContainer; else -> MaterialTheme.colorScheme.surface }
                                Box(Modifier.fillMaxWidth().weight(1f).clip(MaterialTheme.shapes.medium).background(bg)
                                    .clickable(enabled = !matched) { if (isLeft) selL = w else selR = w }.padding(8.dp), contentAlignment = Alignment.Center) {
                                    AutoText(w, style = MaterialTheme.typography.titleMedium, center = true, color = MaterialTheme.colorScheme.onSurface.copy(alpha = if (matched) 0.35f else 1f))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

// ---------- AI conversation partner ----------

@Composable
fun AiChatScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val turns = remember { mutableStateListOf<Msg>() }
    val level = remember {
        val byLevel = app.content.course.levels.associate { l -> l.id to app.content.unitsOf(l.id).flatMap { app.builder.lessonsOf(it) } }
        Game.standing(app.store.value, byLevel).level
    }
    DisposableEffect(Unit) {
        onDispose {
            app.tts.stop(); app.stt.stop()
            val said = turns.count { it.role == "user" }
            if (said >= 3) app.store.update { p ->
                Game.apply(p, SessionResult(SessionKind.AI, null, List(minOf(said, 15)) { Answer(null, Skill.EO, Verdict.CORRECT) }, said * 20, true), TextUtil.today()).first
            }
        }
    }
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding().imePadding()) {
        TopBar("گفت‌وگو · سطح $level", onBack = nav::pop)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState(), reverseScrolling = true).padding(horizontal = 16.dp).padding(bottom = 16.dp)) {
            Conversation(app.tutor.partnerSystem(level), "Bonjour ! Comment ça va aujourd'hui ?", turns)
        }
    }
}

// ---------- Onboarding ----------

@Composable
fun Onboarding(onDone: () -> Unit) {
    val app = LocalApp.current
    var page by remember { mutableIntStateOf(0) }
    var goal by remember { mutableIntStateOf(50) }
    var name by remember { mutableStateOf("") }
    val notif = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    val pages = listOf(
        Triple("🧭", "از صفر تا TEF Canada", "مسیر کامل A1 تا B2 در جلسه‌های ۵ دقیقه‌ای. هر وقت چند دقیقه وقت داشتی باز کن، یک جلسه برو و ببند."),
        Triple("🧠", "روشی که واقعاً جواب می‌دهد", "مرور فاصله‌دار هر واژه را درست قبل از فراموشی برمی‌گرداند. از روز اول می‌شنوی، می‌سازی، می‌نویسی و حرف می‌زنی؛ اشتباه‌ها همان جلسه دوباره می‌آیند."),
        Triple("🎯", "هدف: NCLC 7 در هر چهار مهارت", "از سطح B1 تمرین‌ها شکل آزمون می‌گیرند: ادامه‌ی خبر، نامه به روزنامه، تماس برای کسب اطلاعات و قانع کردن دوست، با شبیه‌ساز زمان‌دار."),
    )
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Spacer(Modifier.weight(1f))
            if (page < pages.size) {
                val (emoji, title, body) = pages[page]
                Text(emoji, fontSize = 84.sp)
                Text(title, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text(body, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("⚙️", fontSize = 64.sp)
                Text("هدف روزانه‌ات را انتخاب کن", Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                listOf(30 to "سبک · حدود ۵ دقیقه در روز", 50 to "معمولی · حدود ۱۰ دقیقه", 80 to "جدی · حدود ۲۰ دقیقه", 120 to "فشرده · ۳۰ دقیقه یا بیشتر").forEach { (xp, label) ->
                    SectionCard(Modifier.padding(vertical = 4.dp), padding = 14.dp, onClick = { goal = xp },
                        color = if (goal == xp) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) { Text(label, style = MaterialTheme.typography.titleSmall) }
                }
                OutlinedTextField(name, { name = it.take(24) }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, label = { Text("اسمت (اختیاری)") })
                Text("برای رسیدن به B2 به‌طور معمول حدود ۶۰۰ ساعت یادگیری لازم است؛ هرچه هدف روزانه بالاتر، مسیر کوتاه‌تر.", Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            Spacer(Modifier.weight(1f))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(pages.size + 1) { Box(Modifier.size(8.dp).clip(MaterialTheme.shapes.small).background(if (it == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) }
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(if (page < pages.size) "ادامه" else "شروع کنیم") {
                if (page < pages.size) page += 1 else {
                    app.store.update { it.copy(settings = it.settings.copy(onboarded = true, dailyGoalXp = goal, name = name.trim())) }
                    if (Build.VERSION.SDK_INT >= 33) notif.launch(Manifest.permission.POST_NOTIFICATIONS)
                    onDone()
                }
            }
        }
    }
}
