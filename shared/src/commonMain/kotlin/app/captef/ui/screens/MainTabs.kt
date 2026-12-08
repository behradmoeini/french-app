package app.captef.ui.screens

import app.captef.i18n.I18n
import app.captef.i18n.tr
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.captef.LocalApp
import app.captef.audio.TtsState
import app.captef.data.Dialogue
import app.captef.data.DialogueLine
import app.captef.data.Progress
import app.captef.data.Reading
import app.captef.data.Title
import app.captef.domain.*
import app.captef.ui.LocalNav
import app.captef.ui.Screen
import app.captef.ui.components.*
import app.captef.ui.lessonSpec
import app.captef.ui.reviewSpec
import app.captef.ui.session.LessonDialog
import app.captef.ui.session.SessionSpec
import app.captef.ui.theme.LocalExtra
import kotlinx.coroutines.launch

@Composable
fun TopBar(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}) {
    Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        if (onBack != null) IconButton(onClick = onBack) { Text(if (I18n.lang.rtl) "→" else "←", fontSize = 24.sp) }
        else Spacer(Modifier.width(16.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
        actions()
    }
}

@Composable
fun Page(title: String, onBack: (() -> Unit)? = null, actions: @Composable RowScope.() -> Unit = {}, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).safeDrawingPadding()) {
        TopBar(title, onBack, actions)
        Column(Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 24.dp), content = content)
    }
}

private fun lessonsByLevel(app: app.captef.AppContainer): Map<String, List<LessonRef>> =
    app.content.course.levels.associate { l -> l.id to app.content.unitsOf(l.id).flatMap { app.builder.lessonsOf(it) } }

// ---------- Home ----------

@Composable
fun HomeTab(updateBanner: @Composable () -> Unit) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val extra = LocalExtra.current
    val p by app.store.state.collectAsStateWithLifecycle()
    val tts by app.tts.state.collectAsStateWithLifecycle()
    val today = TextUtil.today()
    val log = Game.todayLog(p, today)
    val streak = Game.currentStreak(p, today)
    val due = remember(p.cards, today) { app.builder.dueCount(p, today) }
    val next = remember(p.lessons) { app.builder.nextLesson(p) }
    val byLevel = remember { lessonsByLevel(app) }
    val standing = remember(p.lessons) { Game.standing(p, byLevel) }
    val goal = p.settings.dailyGoalXp.coerceAtLeast(10)

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (p.settings.name.isNotBlank()) tr("سلام ${p.settings.name} 👋", "Hi ${p.settings.name} 👋", "你好，${p.settings.name} 👋") else "Bonjour ! 👋", style = MaterialTheme.typography.headlineSmall)
                Text(if (log.xp >= goal) tr("هدف امروز کامل شد. آفرین!", "Today's goal is done. Well done!", "今天的目标完成了。真棒！") else tr("۵ دقیقه وقت داری؟ همین کافی است.", "Got 5 minutes? That's enough.", "有 5 分钟吗？这就够了。"),
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ProgressRing(log.xp.toFloat() / goal, size = 68.dp * LocalDensity.current.fontScale.coerceAtLeast(1f)) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(faNum(log.xp), style = MaterialTheme.typography.titleMedium)
                    Text(tr("از ${faNum(goal)}", "of $goal", "/ $goal"), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        updateBanner()
        if (tts == TtsState.NO_FRENCH || tts == TtsState.UNAVAILABLE) {
            Banner(tr("صدای فرانسه روی گوشی نصب نیست؛ بدون آن بخش شنیداری کار نمی‌کند.", "No French voice is installed on this phone. Listening won't work without it.", "手机上没有安装法语语音，没有它听力部分无法使用。"), extra.warnContainer, extra.warn, action = tr("نصب", "Install", "安装")) { app.platform.installVoices() }
            Spacer(Modifier.height(12.dp))
        }
        SectionCard {
            Row(Modifier.fillMaxWidth()) {
                Stat("🔥", faNum(streak), tr("روز پیاپی", "Day streak", "连续天数"))
                Stat("⭐", faNum(p.xp), tr("امتیاز کل", "Total XP", "总积分"))
                Stat("🧊", faNum(p.freezes), tr("محافظ زنجیره", "Streak freezes", "连续保护"))
                Stat("🔤", faNum(p.cards.keys.count { it.startsWith("v|") }), tr("واژه", "Words", "单词"))
            }
        }
        Spacer(Modifier.height(12.dp))
        if (next != null) {
            val unit = app.content.unit(next.unitId)
            SectionCard(color = MaterialTheme.colorScheme.primary, onClick = { nav.push(Screen.Session(lessonSpec(app, next))) }) {
                Text(tr("ادامه‌ی مسیر", "Continue", "继续学习"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(unit?.emoji ?: "📘", fontSize = 36.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text("${unit?.level.orEmpty()} · ${unit?.title?.fa.orEmpty()}", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
                        Text("${next.kind.emoji} ${next.title}", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f))
                    }
                    Text("▶", fontSize = 26.sp, color = MaterialTheme.colorScheme.onPrimary)
                }
            }
        } else {
            SectionCard(color = extra.successContainer) { Text(tr("🎉 همه‌ی درس‌های موجود را تمام کرده‌ای! با مرور و بخش TEF ادامه بده؛ درس‌های تازه با به‌روزرسانی می‌رسند.", "🎉 You've finished all available lessons! Keep going with review and the TEF section. New lessons come with updates.", "🎉 你已完成所有现有课程！继续复习和练习 TEF 部分吧，新课程会随更新推出。"), color = extra.success) }
        }
        Spacer(Modifier.height(12.dp))
        SectionCard(onClick = if (due > 0) ({ nav.push(Screen.Session(reviewSpec(app))) }) else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🧠", fontSize = 30.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(tr("مرور هوشمند", "Smart review", "智能复习"), style = MaterialTheme.typography.titleMedium)
                    Text(if (due > 0) tr("${faNum(due)} کارت آماده‌ی مرور است", "$due ${if (due == 1) "card is" else "cards are"} ready for review", "$due 张卡片待复习") else tr("فعلاً چیزی برای مرور نیست", "Nothing to review right now", "目前没有需要复习的内容"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (due > 0) Pill(faNum(minOf(due, 99)), color = MaterialTheme.colorScheme.secondary, content = MaterialTheme.colorScheme.onSecondary)
            }
        }
        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text(tr("مأموریت‌های امروز", "Today's quests", "今日任务"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Quest(tr("یک درس تازه", "One new lesson", "一节新课"), "lesson" in log.quests)
            Quest(tr("یک دور مرور", "One review round", "一轮复习"), "review" in log.quests || (due == 0 && log.sessions > 0))
            Quest(tr("یک تمرین شنیداری، گفتاری یا TEF", "One listening, speaking or TEF practice", "一次听力、口语或 TEF 练习"), "practice" in log.quests)
        }
        Spacer(Modifier.height(12.dp))
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(tr("مسیر تا NCLC 7", "Path to NCLC 7", "通往 NCLC 7 之路"), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Pill(standing.label, color = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(10.dp))
            Bar(standing.fraction, height = 12.dp)
            Ltr {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    (if (I18n.lang.rtl) listOf("B2", "B1", "A2", "A1") else listOf("A1", "A2", "B1", "B2")).forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
                }
            }
            Text(tr("NCLC تقریبی فعلی: ${standing.nclc} — این فقط جای تو در مسیر درس‌هاست، نه پیش‌بینی نمره.", "Approximate NCLC now: ${standing.nclc}. This only shows where you are in the course, not a score prediction.", "当前大致 NCLC：${standing.nclc}。这只表示你在课程中的位置，不是分数预测。"), Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (p.skills.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Skill.entries.forEach { s ->
                    val st = p.skills[s.key] ?: return@forEach
                    if (st.total < 5) return@forEach
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${s.emoji} ${s.fa}", Modifier.width(110.dp), style = MaterialTheme.typography.bodyMedium)
                        Bar(st.correct.toFloat() / st.total, Modifier.weight(1f), color = extra.success)
                        Text("${faNum(st.correct * 100 / st.total)}${tr("٪", "%", "%")}", Modifier.width(48.dp).padding(start = 8.dp), style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

@Composable
private fun Quest(text: String, done: Boolean) {
    val extra = LocalExtra.current
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(24.dp).clip(CircleShape).background(if (done) extra.success else MaterialTheme.colorScheme.surfaceVariant), contentAlignment = Alignment.Center) {
            if (done) Text("✓", color = Color.White, style = MaterialTheme.typography.labelLarge)
        }
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyLarge, color = if (done) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface)
    }
}

// ---------- Path ----------

@Composable
fun PathTab() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val p by app.store.state.collectAsStateWithLifecycle()
    val levels = app.content.course.levels
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        for (level in levels) {
            item(key = "h-${level.id}") {
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary).padding(horizontal = 12.dp, vertical = 6.dp)) {
                        Text(level.id, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onPrimary)
                    }
                    Spacer(Modifier.width(10.dp))
                    Column(Modifier.weight(1f)) {
                        Text(level.title, style = MaterialTheme.typography.titleMedium)
                        Text(level.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (level.nclc.isNotBlank()) Ltr { Pill(level.nclc) }
                }
            }
            items(level.units, key = { it.id }) { ref ->
                val unit = app.content.unit(ref.id) ?: return@items
                val lessons = remember(unit.id) { app.builder.lessonsOf(unit) }
                val prog = SessionBuilder.unitProgress(lessons, p)
                SectionCard(onClick = { nav.push(Screen.UnitDetail(unit.id)) }, padding = 14.dp) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(unit.emoji, fontSize = 32.sp)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(unit.title.fa, style = MaterialTheme.typography.titleMedium, maxLines = 2)
                            Fr(unit.title.fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Spacer(Modifier.height(6.dp))
                            Bar(prog, color = if (prog >= 1f) LocalExtra.current.success else MaterialTheme.colorScheme.primary)
                        }
                        Spacer(Modifier.width(10.dp))
                        Text(if (prog >= 1f) "✅" else "${faNum((prog * 100).toInt())}${tr("٪", "%", "%")}", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        item { Text(tr("درس‌های تازه با هر به‌روزرسانی اضافه می‌شوند.", "New lessons are added with every update.", "每次更新都会增加新课程。"), Modifier.fillMaxWidth().padding(8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
    }
}

@Composable
fun UnitScreen(unitId: String) {
    val app = LocalApp.current
    val nav = LocalNav.current
    val p by app.store.state.collectAsStateWithLifecycle()
    val unit = app.content.unit(unitId) ?: run { nav.pop(); return }
    val lessons = remember(unitId) { app.builder.lessonsOf(unit) }
    val nextId = remember(p.lessons) { app.builder.nextLesson(p)?.id }
    var notes by remember { mutableStateOf(false) }
    var lockedTip by remember { mutableStateOf("") }
    if (notes) LessonDialog(unit.grammar) { notes = false }
    Page("${unit.level} · ${unit.title.fa}", onBack = nav::pop) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(unit.emoji, fontSize = 44.sp)
            Spacer(Modifier.width(12.dp))
            Column {
                Fr(unit.title.fr, style = MaterialTheme.typography.headlineSmall)
                Text(tr("${faNum(lessons.size)} جلسه‌ی کوتاه · ${faNum(unit.vocab.size)} واژه",
                    "${lessons.size} short ${if (lessons.size == 1) "session" else "sessions"} · ${unit.vocab.size} ${if (unit.vocab.size == 1) "word" else "words"}",
                    "${lessons.size} 节短课 · ${unit.vocab.size} 个单词"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text(tr("بعد از این درس می‌توانم:", "After this unit I can:", "学完本单元后我能够："), style = MaterialTheme.typography.titleSmall)
            unit.goals.forEach { Bullet(it, mark = "✓") }
        }
        Spacer(Modifier.height(10.dp))
        if (unit.grammar.isNotEmpty()) SecondaryButton(tr("📖 درس‌نامه‌ی این بخش (هر وقت خواستی بخوان)", "📖 Notes for this unit (read any time)", "📖 本单元讲义（随时阅读）"), Modifier.fillMaxWidth()) { notes = true }
        if (lockedTip.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Banner(lockedTip, MaterialTheme.colorScheme.tertiaryContainer, MaterialTheme.colorScheme.onTertiaryContainer)
        }
        Spacer(Modifier.height(12.dp))
        lessons.forEach { l ->
            val st = p.lessons[l.id]
            val isNext = l.id == nextId
            val open = app.builder.unlocked(l, p)
            SectionCard(Modifier.padding(vertical = 4.dp), padding = 12.dp,
                color = when {
                    isNext -> MaterialTheme.colorScheme.primaryContainer
                    open -> MaterialTheme.colorScheme.surface
                    else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)
                },
                onClick = {
                    if (open) nav.push(Screen.Session(lessonSpec(app, l)))
                    else lockedTip = tr("🔒 جلسه‌ها به ترتیب باز می‌شوند تا هیچ تمرینی پیش از درسش نیاید. اول «${app.builder.nextLesson(p)?.title.orEmpty()}» را تمام کن.",
                        "🔒 Sessions open in order, so no exercise comes before its lesson. Finish “${app.builder.nextLesson(p)?.title.orEmpty()}” first.",
                        "🔒 课程按顺序解锁，确保练习不会出现在对应课程之前。请先完成“${app.builder.nextLesson(p)?.title.orEmpty()}”。")
                }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (open) l.kind.emoji else "🔒", fontSize = 24.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.title, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                            color = if (open) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                        Text(l.kind.fa, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (st != null && st.times > 0) Stars(st.stars) else if (isNext) Pill(tr("شروع", "Start", "开始"), color = MaterialTheme.colorScheme.primary, content = MaterialTheme.colorScheme.onPrimary)
                }
            }
        }
    }
}

// ---------- Practice ----------

@Composable
fun PracticeTab() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val scope = rememberCoroutineScope()
    val p by app.store.state.collectAsStateWithLifecycle()
    val phraseCount = p.cards.keys.count { it.startsWith("p|") }
    val byLevel = remember { lessonsByLevel(app) }
    var busy by remember { mutableStateOf("") }
    var error by remember { mutableStateOf("") }

    fun generate(listening: Boolean) {
        busy = if (listening) tr("در حال ساختن یک فایل شنیداری تازه…", "Making a new listening clip…", "正在生成新的听力音频…") else tr("در حال ساختن یک متن تازه…", "Making a new text…", "正在生成新的文章…"); error = ""
        scope.launch {
            val level = Game.standing(app.store.value, byLevel).level
            val known = app.store.value.cards.keys.filter { it.startsWith("v|") }.shuffled().take(12).mapNotNull { app.content.vocab(it)?.second?.fr }
            app.tutor.generatePassage(level, listening, known).onSuccess { g ->
                val steps: List<Step> = if (listening) {
                    val lines = g.fr.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }.map { DialogueLine("A", "Audio", it.trim(), "") }
                    val d = Dialogue(Title(g.title, tr("شنیداری تازه", "New listening", "新听力")), tr("یک فایل صوتی تازه در سطح $level. اول فقط گوش کن.", "A new audio clip at level $level. Just listen first.", "一段新的 $level 级音频。先只听。"), lines, g.questions)
                    listOf(TeachDialogue(d, false)) + app.builder.questionSteps(g.questions, Skill.CO, AudioCtx(g.title, lines)) +
                        InfoCard("📝", tr("متن و ترجمه", "Text and translation", "原文和翻译"), g.fr + "\n\n" + g.fa)
                } else {
                    val r = Reading(Title(g.title, tr("متن تازه", "New text", "新文章")), "IA", g.fr, g.fa, g.questions)
                    listOf(TeachReading(r)) + app.builder.questionSteps(g.questions, Skill.CE, TextCtx(g.title, g.fr, g.fa))
                }
                busy = ""
                nav.push(Screen.Session(SessionSpec(SessionKind.AI, g.title, steps)))
            }.onFailure { busy = ""; error = it.message ?: tr("خطا", "Error", "出错了") }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(tr("تمرین آزاد", "Free practice", "自由练习"), style = MaterialTheme.typography.headlineSmall)
        Text(tr("هر کدام حدود ۳ تا ۵ دقیقه", "About 3 to 5 minutes each", "每项约 3 到 5 分钟"), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PracticeCard("🎧", tr("شنیداری سریع", "Quick listening", "快速听力"), tr("دیکته و جمله‌سازی از روی صدا با جمله‌هایی که یاد گرفته‌ای", "Dictation and sentence building from audio, with sentences you've learned", "用学过的句子做听写和听音组句"), phraseCount >= 4) {
            nav.push(Screen.Session(SessionSpec(SessionKind.LISTENING, tr("شنیداری سریع", "Quick listening", "快速听力"), app.builder.listeningPractice(app.store.value))))
        }
        PracticeCard("🗣️", tr("تمرین تلفظ", "Pronunciation practice", "发音练习"), tr("جمله‌ها را بلند بگو؛ گوشی می‌شنود و تطبیق می‌دهد", "Say the sentences out loud. The phone listens and checks them.", "大声说出句子，手机会听并核对"), phraseCount >= 4) {
            nav.push(Screen.Session(SessionSpec(SessionKind.SPEAKING, tr("تمرین تلفظ", "Pronunciation practice", "发音练习"), app.builder.speakingPractice(app.store.value))))
        }
        PracticeCard("⚡", tr("بازی جفت‌یابی سرعتی", "Speed matching game", "极速配对游戏"), tr("۶۰ ثانیه؛ هرچه بیشتر جفت پیدا کن. رکورد: ${faNum(p.bestMatchScore)}", "60 seconds. Find as many pairs as you can. Best: ${p.bestMatchScore}", "60 秒内找出尽可能多的配对。最高纪录：${p.bestMatchScore}"), true) { nav.push(Screen.MatchGame) }
        Text(tr("با هوش مصنوعی", "With AI", "使用人工智能"), Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        if (!app.tutor.configured) Banner(tr("برای این بخش کلید هوش مصنوعی لازم است (Gemini یا OpenRouter رایگان، یا Claude).", "This section needs an AI key (Gemini or OpenRouter for free, or Claude).", "此部分需要 AI 密钥（免费的 Gemini 或 OpenRouter，或 Claude）。"), MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, action = tr("تنظیمات", "Settings", "设置")) { nav.push(Screen.Settings) }
        PracticeCard("💬", tr("گفت‌وگو با شریک زبانی", "Chat with a language partner", "与语伴对话"), tr("مکالمه‌ی صوتی یا متنی در سطح خودت، با اصلاح ملایم", "Voice or text conversation at your level, with gentle corrections", "按你的水平进行语音或文字对话，并温和纠错"), app.tutor.configured) { nav.push(Screen.AiChat) }
        PracticeCard("📰", tr("متن تازه در سطح من", "A new text at my level", "适合我水平的新文章"), tr("یک متن کوتاه با چهار سؤال، هر بار جدید", "A short text with four questions, new every time", "一篇短文配四道题，每次都不同"), app.tutor.configured && busy.isBlank()) { generate(false) }
        PracticeCard("📻", tr("شنیداری تازه در سطح من", "New listening at my level", "适合我水平的新听力"), tr("یک فایل صوتی کوتاه با چهار سؤال، هر بار جدید", "A short audio clip with four questions, new every time", "一段短音频配四道题，每次都不同"), app.tutor.configured && busy.isBlank()) { generate(true) }
        if (busy.isNotBlank()) Loading(busy)
        if (error.isNotBlank()) AutoText(error, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (phraseCount < 4) Text(tr("شنیداری سریع و تمرین تلفظ بعد از اولین درس «جمله‌های کاربردی» باز می‌شوند.", "Quick listening and pronunciation practice open after your first “Useful phrases” lesson.", "完成第一节“实用句子”课后，快速听力和发音练习就会解锁。"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
fun PracticeCard(emoji: String, title: String, desc: String, enabled: Boolean, onClick: () -> Unit) {
    SectionCard(onClick = if (enabled) onClick else null, padding = 14.dp,
        color = if (enabled) MaterialTheme.colorScheme.surface else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(emoji, fontSize = 30.sp)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleMedium, color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

// ---------- Profile ----------

@Composable
fun ProfileTab() {
    val app = LocalApp.current
    val nav = LocalNav.current
    val extra = LocalExtra.current
    val p by app.store.state.collectAsStateWithLifecycle()
    val today = TextUtil.today()
    val minutes = p.days.values.sumOf { it.seconds } / 60
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(tr("پیشرفت من", "My progress", "我的进度"), Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = { nav.push(Screen.Settings) }) { Text("⚙️", fontSize = 22.sp) }
        }
        SectionCard {
            Row(Modifier.fillMaxWidth()) {
                Stat("🔥", faNum(Game.currentStreak(p, today)), tr("زنجیره", "Streak", "连续天数"))
                Stat("🏅", faNum(p.bestStreak), tr("بهترین زنجیره", "Best streak", "最长连续"))
                Stat("⏱", faNum(minutes), tr("دقیقه تمرین", "Minutes practised", "练习分钟"))
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                Stat("🔤", faNum(p.cards.keys.count { it.startsWith("v|") }), tr("واژه‌ی شروع‌شده", "Words started", "已学单词"))
                Stat("🧠", faNum(p.cards.values.count { Srs.isMature(it) }), tr("کارت تثبیت‌شده", "Mastered cards", "已掌握卡片"))
                Stat("📘", faNum(p.lessons.values.count { it.times > 0 }), tr("جلسه‌ی کامل", "Sessions done", "已完成课程"))
            }
        }
        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text(tr("۱۴ روز اخیر", "Last 14 days", "最近 14 天"), style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(8.dp))
            val goal = p.settings.dailyGoalXp.coerceAtLeast(10)
            val days = (13 downTo 0).map { today - it }
            val max = maxOf(goal, days.maxOf { p.days[it]?.xp ?: 0 })
            Ltr {
                Row(Modifier.fillMaxWidth().height(96.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    days.forEach { d ->
                        val xp = p.days[d]?.xp ?: 0
                        Box(Modifier.weight(1f).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) {
                            Box(Modifier.fillMaxWidth().fillMaxHeight((xp.toFloat() / max).coerceIn(0.03f, 1f)).clip(RoundedCornerShape(4.dp))
                                .background(if (xp >= goal) extra.success else if (xp > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant))
                        }
                    }
                }
            }
            Text(tr("سبز = روزهایی که به هدف رسیدی", "Green = days you reached your goal", "绿色 = 达成目标的日子"), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text(tr("قدرت کارت‌ها", "Card strength", "卡片熟练度"), style = MaterialTheme.typography.titleMedium)
            val groups = p.cards.values.groupBy { Srs.strength(it) }
            val total = p.cards.size.coerceAtLeast(1)
            listOf(1 to tr("تازه", "New", "新卡"), 2 to tr("در حال یادگیری", "Learning", "学习中"), 3 to tr("خوب", "Good", "良好"), 4 to tr("تثبیت‌شده", "Mastered", "已掌握")).forEach { (k, label) ->
                val n = (groups[k]?.size ?: 0) + if (k == 1) (groups[0]?.size ?: 0) else 0
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.width(110.dp), style = MaterialTheme.typography.bodyMedium)
                    Bar(n.toFloat() / total, Modifier.weight(1f), color = if (k >= 3) extra.success else MaterialTheme.colorScheme.primary)
                    Text(faNum(n), Modifier.width(48.dp).padding(start = 8.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text(tr("نشان‌ها", "Badges", "徽章"), style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(6.dp))
        Game.achievements.chunked(3).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { a ->
                    val has = a.id in p.achievements
                    Column(Modifier.weight(1f).padding(vertical = 4.dp).clip(MaterialTheme.shapes.medium)
                        .background(if (has) MaterialTheme.colorScheme.tertiaryContainer else MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f)).padding(8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(if (has) a.emoji else "🔒", fontSize = 26.sp)
                        Text(a.title, style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center, maxLines = 1, fontWeight = FontWeight.Bold)
                        Text(a.desc, style = MaterialTheme.typography.labelSmall, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant, minLines = 2, maxLines = 2)
                    }
                }
                repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
        Spacer(Modifier.height(12.dp))
        SecondaryButton(tr("📚 منابع بیرونی پیشنهادی", "📚 Recommended outside resources", "📚 推荐的外部资源"), Modifier.fillMaxWidth()) { nav.push(Screen.Resources) }
        Text("Cap TEF ${app.version}", Modifier.fillMaxWidth().padding(top = 12.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)
    }
}

@Suppress("unused")
private fun Progress.touch() = xp
