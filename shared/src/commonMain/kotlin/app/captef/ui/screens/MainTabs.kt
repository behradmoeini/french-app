package app.captef.ui.screens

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
        if (onBack != null) IconButton(onClick = onBack) { Text("→", fontSize = 24.sp) }
        else Spacer(Modifier.width(16.dp))
        Text(title, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge, maxLines = 1)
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
                Text(if (p.settings.name.isNotBlank()) "سلام ${p.settings.name} 👋" else "Bonjour ! 👋", style = MaterialTheme.typography.headlineSmall)
                Text(if (log.xp >= goal) "هدف امروز کامل شد. آفرین!" else "۵ دقیقه وقت داری؟ همین کافی است.",
                    style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            ProgressRing(log.xp.toFloat() / goal, size = 68.dp) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(faNum(log.xp), style = MaterialTheme.typography.titleMedium)
                    Text("از ${faNum(goal)}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        updateBanner()
        if (tts == TtsState.NO_FRENCH || tts == TtsState.UNAVAILABLE) {
            Banner("صدای فرانسه روی گوشی نصب نیست؛ بدون آن بخش شنیداری کار نمی‌کند.", extra.warnContainer, extra.warn, action = "نصب") { app.platform.installVoices() }
            Spacer(Modifier.height(12.dp))
        }
        SectionCard {
            Row(Modifier.fillMaxWidth()) {
                Stat("🔥", faNum(streak), "روز پیاپی")
                Stat("⭐", faNum(p.xp), "امتیاز کل")
                Stat("🧊", faNum(p.freezes), "محافظ زنجیره")
                Stat("🔤", faNum(p.cards.keys.count { it.startsWith("v|") }), "واژه")
            }
        }
        Spacer(Modifier.height(12.dp))
        if (next != null) {
            val unit = app.content.unit(next.unitId)
            SectionCard(color = MaterialTheme.colorScheme.primary, onClick = { nav.push(Screen.Session(lessonSpec(app, next))) }) {
                Text("ادامه‌ی مسیر", style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.8f))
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
            SectionCard(color = extra.successContainer) { Text("🎉 همه‌ی درس‌های موجود را تمام کرده‌ای! با مرور و بخش TEF ادامه بده؛ درس‌های تازه با به‌روزرسانی می‌رسند.", color = extra.success) }
        }
        Spacer(Modifier.height(12.dp))
        SectionCard(onClick = if (due > 0) ({ nav.push(Screen.Session(reviewSpec(app))) }) else null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("🧠", fontSize = 30.sp)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    Text("مرور هوشمند", style = MaterialTheme.typography.titleMedium)
                    Text(if (due > 0) "${faNum(due)} کارت آماده‌ی مرور است" else "فعلاً چیزی برای مرور نیست", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (due > 0) Pill(faNum(minOf(due, 99)), color = MaterialTheme.colorScheme.secondary, content = MaterialTheme.colorScheme.onSecondary)
            }
        }
        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text("مأموریت‌های امروز", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(6.dp))
            Quest("یک درس تازه", "lesson" in log.quests)
            Quest("یک دور مرور", "review" in log.quests || (due == 0 && log.sessions > 0))
            Quest("یک تمرین شنیداری، گفتاری یا TEF", "practice" in log.quests)
        }
        Spacer(Modifier.height(12.dp))
        SectionCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("مسیر تا NCLC 7", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Pill(standing.label, color = MaterialTheme.colorScheme.primaryContainer, content = MaterialTheme.colorScheme.onPrimaryContainer)
            }
            Spacer(Modifier.height(10.dp))
            Bar(standing.fraction, height = 12.dp)
            Ltr {
                Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
                    listOf("B2", "B1", "A2", "A1").forEach { Text(it, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
                }
            }
            Text("NCLC تقریبی فعلی: ${standing.nclc} — این فقط جای تو در مسیر درس‌هاست، نه پیش‌بینی نمره.", Modifier.padding(top = 6.dp),
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            if (p.skills.isNotEmpty()) {
                Spacer(Modifier.height(10.dp))
                Skill.entries.forEach { s ->
                    val st = p.skills[s.key] ?: return@forEach
                    if (st.total < 5) return@forEach
                    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${s.emoji} ${s.fa}", Modifier.width(110.dp), style = MaterialTheme.typography.bodyMedium)
                        Bar(st.correct.toFloat() / st.total, Modifier.weight(1f), color = extra.success)
                        Text("${faNum(st.correct * 100 / st.total)}٪", Modifier.width(48.dp).padding(start = 8.dp), style = MaterialTheme.typography.labelMedium)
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
                        Text(if (prog >= 1f) "✅" else "${faNum((prog * 100).toInt())}٪", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        item { Text("درس‌های تازه با هر به‌روزرسانی اضافه می‌شوند.", Modifier.fillMaxWidth().padding(8.dp), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center) }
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
                Text("${faNum(lessons.size)} جلسه‌ی کوتاه · ${faNum(unit.vocab.size)} واژه", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
        Spacer(Modifier.height(10.dp))
        SectionCard(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            Text("بعد از این درس می‌توانم:", style = MaterialTheme.typography.titleSmall)
            unit.goals.forEach { Bullet(it, mark = "✓") }
        }
        Spacer(Modifier.height(10.dp))
        if (unit.grammar.isNotEmpty()) SecondaryButton("📖 درس‌نامه‌ی این بخش (هر وقت خواستی بخوان)", Modifier.fillMaxWidth()) { notes = true }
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
                    else lockedTip = "🔒 جلسه‌ها به ترتیب باز می‌شوند تا هیچ تمرینی پیش از درسش نیاید. اول «${app.builder.nextLesson(p)?.title.orEmpty()}» را تمام کن."
                }) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(if (open) l.kind.emoji else "🔒", fontSize = 24.sp)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(l.title, style = MaterialTheme.typography.titleSmall, maxLines = 2,
                            color = if (open) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline)
                        Text(l.kind.fa, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (st != null && st.times > 0) Stars(st.stars) else if (isNext) Pill("شروع", color = MaterialTheme.colorScheme.primary, content = MaterialTheme.colorScheme.onPrimary)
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
        busy = if (listening) "در حال ساختن یک فایل شنیداری تازه…" else "در حال ساختن یک متن تازه…"; error = ""
        scope.launch {
            val level = Game.standing(app.store.value, byLevel).level
            val known = app.store.value.cards.keys.filter { it.startsWith("v|") }.shuffled().take(12).mapNotNull { app.content.vocab(it)?.second?.fr }
            app.tutor.generatePassage(level, listening, known).onSuccess { g ->
                val steps: List<Step> = if (listening) {
                    val lines = g.fr.split(Regex("(?<=[.!?])\\s+")).filter { it.isNotBlank() }.map { DialogueLine("A", "Audio", it.trim(), "") }
                    val d = Dialogue(Title(g.title, "شنیداری تازه"), "یک فایل صوتی تازه در سطح $level. اول فقط گوش کن.", lines, g.questions)
                    listOf(TeachDialogue(d, false)) + app.builder.questionSteps(g.questions, Skill.CO, AudioCtx(g.title, lines)) +
                        InfoCard("📝", "متن و ترجمه", g.fr + "\n\n" + g.fa)
                } else {
                    val r = Reading(Title(g.title, "متن تازه"), "IA", g.fr, g.fa, g.questions)
                    listOf(TeachReading(r)) + app.builder.questionSteps(g.questions, Skill.CE, TextCtx(g.title, g.fr, g.fa))
                }
                busy = ""
                nav.push(Screen.Session(SessionSpec(SessionKind.AI, g.title, steps)))
            }.onFailure { busy = ""; error = it.message ?: "خطا" }
        }
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("تمرین آزاد", style = MaterialTheme.typography.headlineSmall)
        Text("هر کدام حدود ۳ تا ۵ دقیقه", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PracticeCard("🎧", "شنیداری سریع", "دیکته و جمله‌سازی از روی صدا با جمله‌هایی که یاد گرفته‌ای", phraseCount >= 4) {
            nav.push(Screen.Session(SessionSpec(SessionKind.LISTENING, "شنیداری سریع", app.builder.listeningPractice(app.store.value))))
        }
        PracticeCard("🗣️", "تمرین تلفظ", "جمله‌ها را بلند بگو؛ گوشی می‌شنود و تطبیق می‌دهد", phraseCount >= 4) {
            nav.push(Screen.Session(SessionSpec(SessionKind.SPEAKING, "تمرین تلفظ", app.builder.speakingPractice(app.store.value))))
        }
        PracticeCard("⚡", "بازی جفت‌یابی سرعتی", "۶۰ ثانیه؛ هرچه بیشتر جفت پیدا کن. رکورد: ${faNum(p.bestMatchScore)}", true) { nav.push(Screen.MatchGame) }
        Text("با هوش مصنوعی", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
        if (!app.tutor.configured) Banner("برای این بخش کلید هوش مصنوعی لازم است (Gemini یا OpenRouter رایگان، یا Claude).", MaterialTheme.colorScheme.surfaceVariant, MaterialTheme.colorScheme.onSurfaceVariant, action = "تنظیمات") { nav.push(Screen.Settings) }
        PracticeCard("💬", "گفت‌وگو با شریک زبانی", "مکالمه‌ی صوتی یا متنی در سطح خودت، با اصلاح ملایم", app.tutor.configured) { nav.push(Screen.AiChat) }
        PracticeCard("📰", "متن تازه در سطح من", "یک متن کوتاه با چهار سؤال، هر بار جدید", app.tutor.configured && busy.isBlank()) { generate(false) }
        PracticeCard("📻", "شنیداری تازه در سطح من", "یک فایل صوتی کوتاه با چهار سؤال، هر بار جدید", app.tutor.configured && busy.isBlank()) { generate(true) }
        if (busy.isNotBlank()) Loading(busy)
        if (error.isNotBlank()) AutoText(error, Modifier.fillMaxWidth(), color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
        if (phraseCount < 4) Text("شنیداری سریع و تمرین تلفظ بعد از اولین درس «جمله‌های کاربردی» باز می‌شوند.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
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
            Text("پیشرفت من", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall)
            IconButton(onClick = { nav.push(Screen.Settings) }) { Text("⚙️", fontSize = 22.sp) }
        }
        SectionCard {
            Row(Modifier.fillMaxWidth()) {
                Stat("🔥", faNum(Game.currentStreak(p, today)), "زنجیره")
                Stat("🏅", faNum(p.bestStreak), "بهترین زنجیره")
                Stat("⏱", faNum(minutes), "دقیقه تمرین")
            }
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth()) {
                Stat("🔤", faNum(p.cards.keys.count { it.startsWith("v|") }), "واژه‌ی شروع‌شده")
                Stat("🧠", faNum(p.cards.values.count { Srs.isMature(it) }), "کارت تثبیت‌شده")
                Stat("📘", faNum(p.lessons.values.count { it.times > 0 }), "جلسه‌ی کامل")
            }
        }
        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text("۱۴ روز اخیر", style = MaterialTheme.typography.titleMedium)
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
            Text("سبز = روزهایی که به هدف رسیدی", Modifier.padding(top = 6.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(12.dp))
        SectionCard {
            Text("قدرت کارت‌ها", style = MaterialTheme.typography.titleMedium)
            val groups = p.cards.values.groupBy { Srs.strength(it) }
            val total = p.cards.size.coerceAtLeast(1)
            listOf(1 to "تازه", 2 to "در حال یادگیری", 3 to "خوب", 4 to "تثبیت‌شده").forEach { (k, label) ->
                val n = (groups[k]?.size ?: 0) + if (k == 1) (groups[0]?.size ?: 0) else 0
                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(label, Modifier.width(110.dp), style = MaterialTheme.typography.bodyMedium)
                    Bar(n.toFloat() / total, Modifier.weight(1f), color = if (k >= 3) extra.success else MaterialTheme.colorScheme.primary)
                    Text(faNum(n), Modifier.width(48.dp).padding(start = 8.dp), style = MaterialTheme.typography.labelMedium)
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        Text("نشان‌ها", style = MaterialTheme.typography.titleMedium)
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
        SecondaryButton("📚 منابع بیرونی پیشنهادی", Modifier.fillMaxWidth()) { nav.push(Screen.Resources) }
        Text("Cap TEF ${app.version}", Modifier.fillMaxWidth().padding(top = 12.dp), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline, textAlign = TextAlign.Center)
    }
}

@Suppress("unused")
private fun Progress.touch() = xp
