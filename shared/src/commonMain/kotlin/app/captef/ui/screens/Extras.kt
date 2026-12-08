package app.captef.ui.screens

import app.captef.i18n.AppLang
import app.captef.i18n.I18n
import app.captef.i18n.tr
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
    var io by remember { mutableStateOf("") }
    val notif = app.platform.rememberPermission(Permission.NOTIFICATIONS)
    val export = app.platform.rememberExport { io = it }
    val import = app.platform.rememberImport { text ->
        if (text != null) io = if (app.store.importJson(text)) tr("پیشرفت بازیابی شد.", "Progress restored.", "进度已恢复。") else tr("این فایل پشتیبان معتبر نیست.", "This backup file isn't valid.", "此备份文件无效。")
    }
    LaunchedEffect(s.ttsRate, s.accent) { app.tts.configure(s.ttsRate, s.accent) }

    Page(tr("تنظیمات", "Settings", "设置"), onBack = nav::pop) {
        Text("زبان · Language · 语言", style = MaterialTheme.typography.titleMedium)
        Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AppLang.choices.forEach { l ->
                FilterChip(selected = I18n.lang == l, onClick = { set { it.copy(lang = l.code) } }, label = { Text(l.label) })
            }
        }
        Text(tr("هدف روزانه", "Daily goal", "每日目标"), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.titleMedium)
        @OptIn(ExperimentalLayoutApi::class)
        FlowRow(Modifier.fillMaxWidth().padding(vertical = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(30 to tr("سبک", "Light", "轻松"), 50 to tr("معمولی", "Regular", "常规"), 80 to tr("جدی", "Serious", "认真"), 120 to tr("فشرده", "Intense", "高强度")).forEach { (xp, label) ->
                FilterChip(selected = s.dailyGoalXp == xp, onClick = { set { it.copy(dailyGoalXp = xp) } }, label = { Text("$label · ${faNum(xp)}") })
            }
        }
        Text(tr("هر جلسه‌ی ۵ دقیقه‌ای حدود ۲۰ تا ۳۵ امتیاز دارد.", "Each 5-minute session earns about 20–35 XP.", "每个 5 分钟的课时约得 20–35 分。"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

        Text(tr("صدا", "Audio", "声音"), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Text(tr("سرعت گفتار: ${faNum((s.ttsRate * 100).toInt())}٪", "Speech rate: ${(s.ttsRate * 100).toInt()}%", "语速：${(s.ttsRate * 100).toInt()}%"), style = MaterialTheme.typography.bodyMedium)
        Slider(value = s.ttsRate, onValueChange = { v -> set { it.copy(ttsRate = v) } }, valueRange = 0.6f..1.2f, steps = 5)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            FilterChip(selected = s.accent == "fr-FR", onClick = { set { it.copy(accent = "fr-FR") } }, label = { Text(tr("لهجه‌ی فرانسه", "France accent", "法国口音")) })
            FilterChip(selected = s.accent == "fr-CA", onClick = { set { it.copy(accent = "fr-CA") } }, label = { Text(tr("لهجه‌ی کانادا", "Canadian accent", "加拿大口音")) })
            AudioButton({ app.tts.speak("Bonjour ! Bienvenue dans votre cours de français.") }, size = 40.dp)
        }
        TextButton(onClick = { app.platform.installVoices() }) { Text(tr("نصب یا به‌روزرسانی صدای فرانسه", "Install or update the French voice", "安装或更新法语语音")) }
        Toggle(tr("پخش خودکار صدا در تمرین‌ها", "Auto-play audio in exercises", "练习中自动播放音频"), s.autoPlayAudio) { v -> set { it.copy(autoPlayAudio = v) } }
        // The English gloss only adds something when the learner's own language is not English.
        if (I18n.lang == AppLang.FA) Toggle(tr("نمایش معادل انگلیسی واژه‌ها", "Show English for words", "显示单词的英文释义"), s.showEnglish) { v -> set { it.copy(showEnglish = v) } }
        Toggle(tr("یادآوری روزانه (فقط وقتی هدف روز کامل نشده)", "Daily reminder (only if today's goal isn't met)", "每日提醒（仅在当天目标未完成时）"), s.reminders) { v ->
            set { it.copy(reminders = v) }
            if (v) notif { granted -> app.platform.setReminders(granted) } else app.platform.setReminders(false)
        }

        AiSettingsSection()

        Text(tr("به‌روزرسانی", "Updates", "更新"), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Text(tr("نسخه‌ی نصب‌شده: ${app.version}", "Installed version: ${app.version}", "已安装版本：${app.version}"), style = MaterialTheme.typography.bodyMedium)
        if (app.platform.selfUpdate) {
            Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                SecondaryButton(tr("بررسی نسخه‌ی جدید", "Check for updates", "检查更新"), onClick = onCheckUpdate)
                Spacer(Modifier.width(10.dp))
                Text(updateStatus, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        } else {
            Text(tr("به‌روزرسانی‌ها از Google Play می‌آیند.", "Updates come from Google Play.", "更新通过 Google Play 提供。"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }

        if (app.platform.ads.privacyOptionsRequired) {
            Text(tr("حریم خصوصی", "Privacy", "隐私"), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
            SecondaryButton(tr("Privacy options · تنظیمات حریم خصوصی تبلیغات", "Ad privacy options", "广告隐私选项"), Modifier.padding(top = 6.dp)) { app.platform.ads.showPrivacyOptions() }
        }

        Text(tr("پشتیبان پیشرفت", "Progress backup", "进度备份"), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.titleMedium)
        Row(Modifier.padding(top = 6.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (export != null) SecondaryButton(tr("ذخیره در فایل", "Save to file", "保存到文件")) { export("cap-tef-progress.json", app.store.exportJson()) }
            if (import != null) SecondaryButton(tr("بازیابی از فایل", "Restore from file", "从文件恢复")) { import() }
        }
        if (io.isNotBlank()) Text(io, Modifier.padding(top = 4.dp), style = MaterialTheme.typography.bodySmall)
    }
}

@Composable
private fun Toggle(text: String, value: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        Switch(checked = value, onCheckedChange = onChange)
    }
}

// ---------- Resources ----------

@Composable
fun ResourcesScreen() {
    val app = LocalApp.current
    val nav = LocalNav.current
    Page(tr("منابع پیشنهادی", "Recommended resources", "推荐资源"), onBack = nav::pop) {
        Text(tr("این برنامه پایه را می‌سازد؛ برای رسیدن به B2 باید هر روز فرانسه‌ی واقعی هم بشنوی و بخوانی. این‌ها بهترین منابع رایگان و کتاب‌های مرجع هستند.", "This app builds the foundation. To reach B2 you also need to hear and read real French every day. These are the best free resources and reference books.", "本应用帮你打好基础；要达到 B2，你还需要每天听、读真实的法语。以下是最好的免费资源和参考书。"),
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
        TopBar(tr("جفت‌یابی سرعتی", "Speed match", "快速配对"), onBack = nav::pop) { Pill("⏱ ${faNum(left)}", Modifier.padding(end = 8.dp)); Pill("⚡ ${faNum(score)}", Modifier.padding(end = 12.dp), color = MaterialTheme.colorScheme.tertiaryContainer) }
        if (over) {
            Column(Modifier.fillMaxSize().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
                Text("⚡", fontSize = 72.sp)
                Text(tr("${faNum(score)} جفت", if (score == 1) "1 pair" else "$score pairs", "$score 对"), style = MaterialTheme.typography.displaySmall)
                Text(tr("رکورد تو: ${faNum(maxOf(app.store.value.bestMatchScore, score))}", "Your best: ${maxOf(app.store.value.bestMatchScore, score)}", "你的最高纪录：${maxOf(app.store.value.bestMatchScore, score)}"), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.height(24.dp))
                PrimaryButton(tr("بازگشت", "Back", "返回")) { nav.pop() }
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
        TopBar(tr("گفت‌وگو · سطح $level", "Conversation · Level $level", "对话 · $level 级"), onBack = nav::pop)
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
        Triple("🧭", tr("از صفر تا TEF Canada", "From zero to TEF Canada", "从零到 TEF Canada"), tr("مسیر کامل A1 تا B2 در جلسه‌های ۵ دقیقه‌ای. هر وقت چند دقیقه وقت داشتی باز کن، یک جلسه برو و ببند.", "A full A1-to-B2 path in 5-minute sessions. Got a few minutes? Open the app, do a session, close it.", "从 A1 到 B2 的完整路线，每课时 5 分钟。有几分钟空闲就打开，学一课再关掉。")),
        Triple("🧠", tr("روشی که واقعاً جواب می‌دهد", "A method that actually works", "真正有效的方法"), tr("مرور فاصله‌دار هر واژه را درست قبل از فراموشی برمی‌گرداند. از روز اول می‌شنوی، می‌سازی، می‌نویسی و حرف می‌زنی؛ اشتباه‌ها همان جلسه دوباره می‌آیند.", "Spaced review brings each word back right before you forget it. From day one you listen, build, write and speak, and mistakes come back in the same session.", "间隔复习会在你快要忘记时让单词再次出现。从第一天起你就会听、组句、写和说；做错的题会在同一课时里再出现。")),
        Triple("🎯", tr("هدف: NCLC 7 در هر چهار مهارت", "Goal: NCLC 7 in all four skills", "目标：四项技能均达到 NCLC 7"), tr("از سطح B1 تمرین‌ها شکل آزمون می‌گیرند: ادامه‌ی خبر، نامه به روزنامه، تماس برای کسب اطلاعات و قانع کردن دوست، با شبیه‌ساز زمان‌دار.", "From B1, exercises take the exam's shape: finishing a news story, a letter to a newspaper, a call to get information and convincing a friend, with a timed simulator.", "从 B1 开始，练习采用考试题型：续写新闻、给报社写信、打电话询问信息、说服朋友，并配有计时模拟。")),
    )
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            // The page scrolls when it doesn't fit (short phones, landscape, large fonts); the dots and button stay at the bottom.
            BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).heightIn(min = maxHeight),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            if (page < pages.size) {
                val (emoji, title, body) = pages[page]
                Text(emoji, fontSize = 84.sp)
                Text(title, Modifier.padding(top = 16.dp), style = MaterialTheme.typography.headlineMedium, textAlign = TextAlign.Center)
                Text(body, Modifier.padding(top = 12.dp), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                Text("⚙️", fontSize = 64.sp)
                Text(tr("هدف روزانه‌ات را انتخاب کن", "Pick your daily goal", "选择你的每日目标"), Modifier.padding(top = 12.dp), style = MaterialTheme.typography.headlineSmall, textAlign = TextAlign.Center)
                Spacer(Modifier.height(12.dp))
                listOf(30 to tr("سبک · حدود ۵ دقیقه در روز", "Light · about 5 min a day", "轻松 · 每天约 5 分钟"), 50 to tr("معمولی · حدود ۱۰ دقیقه", "Regular · about 10 min", "常规 · 约 10 分钟"), 80 to tr("جدی · حدود ۲۰ دقیقه", "Serious · about 20 min", "认真 · 约 20 分钟"), 120 to tr("فشرده · ۳۰ دقیقه یا بیشتر", "Intense · 30 min or more", "高强度 · 30 分钟或更多")).forEach { (xp, label) ->
                    SectionCard(Modifier.padding(vertical = 4.dp), padding = 14.dp, onClick = { goal = xp },
                        color = if (goal == xp) MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface) { Text(label, style = MaterialTheme.typography.titleSmall) }
                }
                OutlinedTextField(name, { name = it.take(24) }, Modifier.fillMaxWidth().padding(top = 8.dp), singleLine = true, label = { Text(tr("اسمت (اختیاری)", "Your name (optional)", "你的名字（可选）")) })
                Text(tr("برای رسیدن به B2 به‌طور معمول حدود ۶۰۰ ساعت یادگیری لازم است؛ هرچه هدف روزانه بالاتر، مسیر کوتاه‌تر.", "Reaching B2 usually takes about 600 hours of study. The higher your daily goal, the shorter the path.", "达到 B2 通常需要约 600 小时的学习；每日目标越高，路程越短。"), Modifier.padding(top = 8.dp),
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
            }
            }
            }
            Spacer(Modifier.height(12.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                repeat(pages.size + 1) { Box(Modifier.size(8.dp).clip(MaterialTheme.shapes.small).background(if (it == page) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant)) }
            }
            Spacer(Modifier.height(16.dp))
            PrimaryButton(if (page < pages.size) tr("ادامه", "Continue", "继续") else tr("شروع کنیم", "Let's start", "开始吧")) {
                if (page < pages.size) page += 1 else {
                    app.store.update { it.copy(settings = it.settings.copy(onboarded = true, dailyGoalXp = goal, name = name.trim())) }
                    notif { granted -> app.platform.setReminders(granted) }
                    onDone()
                }
            }
        }
    }
}

/** First screen of a fresh install: which language the learner wants explanations in. */
@Composable
fun LanguagePicker(onPick: (AppLang) -> Unit) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text("🧭", fontSize = 72.sp)
            Text("Cap TEF", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.headlineMedium)
            // Shown before any language is chosen, so the question is asked in every language at once.
            Text("زبان خودت را انتخاب کن\nChoose your language\n选择你的语言", Modifier.padding(top = 16.dp, bottom = 20.dp),
                style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
            AppLang.choices.forEach { l ->
                SectionCard(Modifier.fillMaxWidth().padding(vertical = 5.dp), padding = 16.dp, onClick = { onPick(l) }) {
                    Text(l.label, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
                }
            }
        }
    }
}
