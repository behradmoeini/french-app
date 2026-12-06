package app.captef.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.captef.LocalApp
import app.captef.Permission
import app.captef.ai.AiClient
import app.captef.ai.ModelInfo
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.ui.window.Dialog
import app.captef.ai.Msg
import app.captef.data.Settings
import app.captef.domain.*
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
    val scope = rememberCoroutineScope()
    val p by app.store.state.collectAsStateWithLifecycle()
    val s = p.settings
    fun set(f: (Settings) -> Settings) = app.store.update { it.copy(settings = f(it.settings)) }
    var key by remember { mutableStateOf(app.secrets.apiKey) }
    var showKey by remember { mutableStateOf(false) }
    var test by remember { mutableStateOf("") }
    var orKey by remember { mutableStateOf(app.openRouterSecrets.apiKey) }
    var gemKey by remember { mutableStateOf(app.geminiSecrets.apiKey) }
    var picker by remember { mutableStateOf<String?>(null) }
    var io by remember { mutableStateOf("") }
    val notif = app.platform.rememberPermission(Permission.NOTIFICATIONS)
    val export = app.platform.rememberExport { io = it }
    val import = app.platform.rememberImport { text ->
        if (text != null) io = if (app.store.importJson(text)) "پیشرفت بازیابی شد." else "این فایل پشتیبان معتبر نیست."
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
        TextButton(onClick = { app.platform.installVoices() }) { Text("نصب یا به‌روزرسانی صدای فرانسه") }
        Toggle("پخش خودکار صدا در تمرین‌ها", s.autoPlayAudio) { v -> set { it.copy(autoPlayAudio = v) } }
        Toggle("نمایش معادل انگلیسی واژه‌ها", s.showEnglish) { v -> set { it.copy(showEnglish = v) } }
        Toggle("یادآوری روزانه (فقط وقتی هدف روز کامل نشده)", s.reminders) { v ->
            set { it.copy(reminders = v) }
            if (v) notif { granted -> app.platform.setReminders(granted) } else app.platform.setReminders(false)
        }

        Text("هوش مصنوعی", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        AutoText("برای تصحیح نوشته، مکالمه با آزمونگر، تحلیل تلفظ و ساخت تمرین تازه. کلیدها فقط روی همین گوشی ذخیره می‌شوند.",
            Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FilterChip(selected = s.aiProvider == "gemini", onClick = { set { it.copy(aiProvider = "gemini") }; test = "" }, label = { Text("Gemini") })
            FilterChip(selected = s.aiProvider != "claude" && s.aiProvider != "gemini", onClick = { set { it.copy(aiProvider = "openrouter") }; test = "" }, label = { Text("OpenRouter") })
            FilterChip(selected = s.aiProvider == "claude", onClick = { set { it.copy(aiProvider = "claude") }; test = "" }, label = { Text("Claude") })
        }
        AutoText("Gemini و OpenRouter رایگان‌اند (با سقف روزانه). Claude پولی است.", Modifier.fillMaxWidth(),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Text("Gemini (Google) — رایگان، صدا را مستقیم می‌شنود", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall)
        AutoText("کلید رایگان را از aistudio.google.com/apikey بگیر (فقط حساب گوگل لازم است، کارت بانکی نه). اگر کلید Gemini باشد، تحلیل تلفظ با Gemini انجام می‌شود: خودِ صدایت را می‌شنود، نه متن را. در نسخه‌ی رایگان، گوگل ممکن است از داده‌ها برای بهبود محصولش استفاده کند.",
            Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = gemKey, onValueChange = { gemKey = it.trim(); app.geminiSecrets.apiKey = gemKey; test = "" }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            singleLine = true, label = { Text("کلید Gemini (AIza…)") }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
        OutlinedTextField(value = s.geminiModel, onValueChange = { v -> set { it.copy(geminiModel = v.trim()) } }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            singleLine = true, label = { Text("مدل Gemini (خالی = ${AiClient.GEMINI_MODELS.first()})") }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))

        Text("OpenRouter", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall)
        AutoText("کلید را از openrouter.ai/keys بگیر. مدل‌هایی که آخرشان :free است رایگان‌اند (تعداد درخواست روزانه محدود است). اگر کلید Gemini نباشد، تحلیل تلفظ با مدل صوتی رایگان OpenRouter انجام می‌شود.",
            Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(value = orKey, onValueChange = { orKey = it.trim(); app.openRouterSecrets.apiKey = orKey; test = "" }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            singleLine = true, label = { Text("کلید OpenRouter (sk-or-…)") }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
            visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            trailingIcon = { TextButton(onClick = { showKey = !showKey }) { Text(if (showKey) "پنهان" else "نمایش") } })
        if (s.aiProvider != "claude" && s.aiProvider != "gemini") {
            OutlinedTextField(value = s.orModel, onValueChange = { v -> set { it.copy(orModel = v.trim()) } }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                singleLine = true, label = { Text("مدل متن") }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                trailingIcon = { TextButton(onClick = { picker = "text" }) { Text("فهرست") } })
        }
        OutlinedTextField(value = s.audioModel, onValueChange = { v -> set { it.copy(audioModel = v.trim()) } }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
            singleLine = true, label = { Text("مدل صوتی (خالی = رایگانِ خودکار)") }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
            trailingIcon = { TextButton(onClick = { picker = "audio" }) { Text("فهرست") } })

        if (s.aiProvider == "claude") {
            Text("Claude API", Modifier.padding(top = 10.dp), style = MaterialTheme.typography.titleSmall)
            AutoText("کلید را از platform.claude.com ← API Keys بگیر. اشتراک Claude.ai یا Claude Code اینجا کار نمی‌کند؛ API جدا و به‌ازای مصرف پرداخت می‌شود.",
                Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedTextField(value = key, onValueChange = { key = it.trim(); app.secrets.apiKey = key; test = "" }, modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                singleLine = true, label = { Text("کلید API Claude (sk-ant-…)") }, textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr),
                visualTransformation = if (showKey) VisualTransformation.None else PasswordVisualTransformation(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false))
            val current = AiClient.resolveClaudeModel(s.aiModel)
            AiClient.CLAUDE_MODELS.forEach { m ->
                Row(Modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).clickable { set { it.copy(aiModel = m.id) } }.padding(vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    RadioButton(selected = current == m.id, onClick = { set { it.copy(aiModel = m.id) } })
                    Column(Modifier.weight(1f)) {
                        Fr(m.name, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                        AutoText(m.note, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Fr("$" + dollars(m.inPrice) + " in / $" + dollars(m.outPrice) + " out · 1M tokens", Modifier.fillMaxWidth(),
                            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
        Row(Modifier.padding(top = 6.dp)) {
            SecondaryButton("آزمایش اتصال", enabled = when (s.aiProvider) { "claude" -> key.isNotBlank(); "gemini" -> gemKey.isNotBlank(); else -> orKey.isNotBlank() }) {
                test = "در حال آزمایش…"
                scope.launch { test = app.ai.chat(listOf(Msg("user", "Réponds uniquement : OK")), maxTokens = 2000).fold({ "✓ وصل شد." }, { it.message ?: "خطا" }) }
            }
        }
        if (test.isNotBlank()) AutoText(test, Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)

        Text("به‌روزرسانی", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Text("نسخه‌ی نصب‌شده: ${app.version}", style = MaterialTheme.typography.bodyMedium)
        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            SecondaryButton("بررسی نسخه‌ی جدید", onClick = onCheckUpdate)
            Spacer(Modifier.width(10.dp))
            Text(updateStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        Text("پشتیبان پیشرفت", Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (export != null) SecondaryButton("ذخیره در فایل") { export("cap-tef-progress.json", app.store.exportJson()) }
            if (import != null) SecondaryButton("بازیابی از فایل") { import() }
        }
        if (io.isNotBlank()) Text(io, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
    }
    picker?.let { kind ->
        ModelPicker(audio = kind == "audio", onPick = { m -> set { if (kind == "audio") it.copy(audioModel = m) else it.copy(orModel = m) }; picker = null }, onDismiss = { picker = null })
    }
}

@Composable
private fun Toggle(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = value, onCheckedChange = onChange)
    }
}

/** "1.25" style amount with two decimals, without platform formatting APIs. */
private fun dollars(v: Double): String {
    val cents = kotlin.math.round(v * 100).toLong()
    return "${cents / 100}.${(cents % 100).toString().padStart(2, '0')}"
}

@Composable
private fun ModelPicker(audio: Boolean, onPick: (String) -> Unit, onDismiss: () -> Unit) {
    val app = LocalApp.current
    var models by remember { mutableStateOf<List<ModelInfo>?>(null) }
    var error by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var freeOnly by remember { mutableStateOf(true) }
    LaunchedEffect(Unit) { app.ai.models().onSuccess { models = it }.onFailure { error = it.message ?: "خطا" } }
    Dialog(onDismissRequest = onDismiss) {
        Surface(shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth().fillMaxHeight(0.85f)) {
            Column(Modifier.padding(16.dp)) {
                Text(if (audio) "انتخاب مدل صوتی" else "انتخاب مدل متن", style = MaterialTheme.typography.titleLarge)
                OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth().padding(vertical = 6.dp), singleLine = true, label = { Text("جست‌وجو") },
                    textStyle = MaterialTheme.typography.bodyMedium.copy(textDirection = TextDirection.Ltr))
                Row(verticalAlignment = Alignment.CenterVertically) { Checkbox(freeOnly, { freeOnly = it }); Text("فقط مدل‌های رایگان") }
                if (audio) TextButton(onClick = { onPick("") }) { Text("انتخاب خودکار مدل صوتی رایگان") }
                val list = models
                when {
                    error.isNotBlank() -> Text(error, color = MaterialTheme.colorScheme.error)
                    list == null -> Loading("در حال دریافت فهرست…")
                    else -> LazyColumn(Modifier.weight(1f)) {
                        items(list.filter { (!audio || it.audio) && (!freeOnly || it.free) && it.id.contains(query, ignoreCase = true) }.take(200), key = { it.id }) { m ->
                            Column(Modifier.fillMaxWidth().clickable { onPick(m.id) }.padding(vertical = 8.dp)) {
                                Fr((if (m.audio) "🎧 " else "") + m.id, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
                                Fr(if (m.free) "free" else if (m.inPrice >= 0) "$" + dollars(m.inPrice) + " / 1M input tokens" else "", Modifier.fillMaxWidth(),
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
    Page("منابع پیشنهادی", onBack = nav::pop) {
        Text("این برنامه پایه را می‌سازد؛ برای رسیدن به B2 باید هر روز فرانسه‌ی واقعی هم بشنوی و بخوانی. این‌ها بهترین منابع رایگان و کتاب‌های مرجع هستند.",
            style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        app.content.resources.groups.forEach { g ->
            Text("${g.emoji} ${g.title}", Modifier.padding(top = 14.dp, bottom = 4.dp), style = MaterialTheme.typography.titleMedium)
            g.items.forEach { r ->
                SectionCard(Modifier.padding(vertical = 4.dp), padding = 12.dp, onClick = if (r.url.isNotBlank()) ({
                    app.platform.openUrl(r.url)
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
    val notif = app.platform.rememberPermission(Permission.NOTIFICATIONS)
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
                    notif { granted -> app.platform.setReminders(granted) }
                    onDone()
                }
            }
        }
    }
}
