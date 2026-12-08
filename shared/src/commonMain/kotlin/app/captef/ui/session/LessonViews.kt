package app.captef.ui.session

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.captef.data.GrammarPoint
import app.captef.domain.LessonPart
import app.captef.domain.LessonPage
import app.captef.domain.LessonRecap
import app.captef.domain.SessionBuilder
import app.captef.domain.TextUtil
import app.captef.i18n.I18n
import app.captef.i18n.tr
import app.captef.ui.components.*
import app.captef.ui.theme.LocalExtra

private val lessonText @Composable get() = MaterialTheme.typography.bodyLarge.copy(fontSize = 18.sp, lineHeight = 33.sp)

@Composable
private fun LessonHeader(g: GrammarPoint, page: Int? = null, pages: Int? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(tr("📖 درس", "📖 Lesson", "📖 课程"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        Spacer(Modifier.weight(1f))
        if (page != null && pages != null) Pill(tr("${faNum(page + 1)} از ${faNum(pages)}", "${page + 1} of $pages", "${page + 1} / $pages"))
    }
    AutoText(g.title.fa, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.headlineSmall)
    if (g.title.fr.isNotBlank()) Fr(g.title.fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Spacer(Modifier.height(14.dp))
}

@Composable
fun LessonSectionBody(text: String) {
    // A section may start with a bold heading line; every line keeps its own direction.
    text.split("\n").filter { it.isNotBlank() }.forEach { line ->
        AutoText(line, Modifier.fillMaxWidth().padding(bottom = 10.dp), style = lessonText)
    }
}

@Composable
fun LessonTable(g: GrammarPoint) {
    // Short columns (pronoun, verb form) take the width of their longest cell so a verb is never split mid-word;
    // the last column (meaning) takes what is left and wraps. Each short column is capped at 40% of the row.
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp)
    val bold = style.copy(fontWeight = FontWeight.Bold)
    val cols = g.table.maxOfOrNull { it.size } ?: 0
    SectionCard(padding = 4.dp) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val density = LocalDensity.current
            val inner = maxWidth - 24.dp
            val gap = 10.dp
            val widths: List<Dp> = remember(g, cols, inner, style, density) {
                (0 until cols - 1).map { ci ->
                    val widest = g.table.mapNotNull { it.getOrNull(ci) }
                        .maxOfOrNull { w -> measurer.measure(w, if (ci == 1 || (cols == 2 && ci == 0)) bold else style).size.width } ?: 0
                    with(density) { widest.toDp() }.coerceAtMost(inner * 0.4f)
                }
            }
            Column {
                g.table.forEachIndexed { i, row ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Ltr {
                        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(gap)) {
                            row.forEachIndexed { ci, cell ->
                                val m = if (ci < row.size - 1 && ci < widths.size) Modifier.width(widths[ci]) else Modifier.weight(1f)
                                AutoText(cell, m, style = style,
                                    fontWeight = if (ci == 1 || (row.size == 2 && ci == 0)) FontWeight.Bold else null,
                                    color = if (ci == row.size - 1 && (if (I18n.lang.rtl) TextUtil.isRtl(cell) else row.size >= 3)) MaterialTheme.colorScheme.onSurfaceVariant else Color.Unspecified)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun LessonMistakes(g: GrammarPoint) {
    val extra = LocalExtra.current
    g.mistakes.forEach { m ->
        Column(Modifier.fillMaxWidth().padding(vertical = 6.dp).clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surface).padding(14.dp)) {
            Fr("✗  ${m.wrong}", Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.error)
            Fr("✓  ${m.right}", Modifier.fillMaxWidth().padding(top = 4.dp), style = MaterialTheme.typography.titleMedium, color = extra.success)
            if (m.why.isNotBlank()) AutoText(m.why, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** One page of the grammar lesson. */
@Composable
fun LessonPageView(step: LessonPage, onNext: () -> Unit) {
    val last = step.page == step.pages - 1
    TeachFrame(button = if (last) tr("درس را خواندم ✓", "I read the lesson ✓", "我读完了 ✓") else tr("ادامه", "Continue", "继续"), onNext = onNext) {
        LessonHeader(step.g, step.page, step.pages)
        when (val part = step.part) {
            is LessonPart.Section -> LessonSectionBody(part.text)
            LessonPart.Table -> {
                Text(tr("جدول", "Table", "表格"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                LessonTable(step.g)
            }
            is LessonPart.Examples -> {
                Text(tr("مثال‌ها؛ هر کدام را بشنو و بلند تکرار کن", "Examples: listen to each one and repeat it aloud", "例句：逐句听，并大声跟读"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(8.dp))
                SectionCard { part.items.forEach { ExampleRow(it.fr, it.fa) } }
            }
            LessonPart.Mistakes -> {
                Text(tr("اشتباه‌های رایج", "Common mistakes", "常见错误"), style = MaterialTheme.typography.titleMedium)
                Spacer(Modifier.height(4.dp))
                LessonMistakes(step.g)
            }
        }
        if (last) {
            Spacer(Modifier.height(12.dp))
            Banner(tr("بعد از واژه‌های این درس، تمرین همین نکته‌ها می‌آید. هر وقت لازم شد، دکمه‌ی «📖 درس» داخل تمرین‌ها همین درس را دوباره باز می‌کند.", "Practice on these points comes after this unit's words. Whenever you need it, the \"📖 Lesson\" button inside the exercises opens this lesson again.", "学完本单元的单词后，会练习这些要点。需要时，练习中的“📖 课程”按钮可以再次打开本课。"),
                MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.onPrimaryContainer)
        }
    }
}

/** The whole lesson on one scrolling page (lesson notes, and the "lesson" button inside exercises). */
@Composable
fun LessonSheet(points: List<GrammarPoint>, modifier: Modifier = Modifier) {
    Column(modifier) {
        points.forEachIndexed { i, g ->
            if (i > 0) { Spacer(Modifier.height(20.dp)); HorizontalDivider(); Spacer(Modifier.height(20.dp)) }
            LessonHeader(g)
            SessionBuilder.lessonParts(g).forEach { part ->
                when (part) {
                    is LessonPart.Section -> LessonSectionBody(part.text)
                    LessonPart.Table -> { LessonTable(g); Spacer(Modifier.height(12.dp)) }
                    is LessonPart.Examples -> { SectionCard { part.items.forEach { ExampleRow(it.fr, it.fa) } }; Spacer(Modifier.height(12.dp)) }
                    LessonPart.Mistakes -> {
                        Text(tr("اشتباه‌های رایج", "Common mistakes", "常见错误"), style = MaterialTheme.typography.titleMedium)
                        LessonMistakes(g)
                    }
                }
            }
        }
    }
}

@Composable
fun LessonDialog(points: List<GrammarPoint>, onClose: () -> Unit) {
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize().safeDrawingPadding(), color = MaterialTheme.colorScheme.background) {
            Column(Modifier.fillMaxSize()) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onClose) { Text("✕", fontSize = 22.sp) }
                    Text(tr("درس", "Lesson", "课程"), style = MaterialTheme.typography.titleLarge)
                }
                LessonSheet(points, Modifier.weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 8.dp))
                Box(Modifier.padding(horizontal = 20.dp, vertical = 12.dp)) { PrimaryButton(tr("برگشت به تمرین", "Back to practice", "返回练习"), onClick = onClose) }
            }
        }
    }
}

/** Opens a practice session: the rule at a glance, with the full lesson one tap away. */
@Composable
fun LessonRecapView(step: LessonRecap, onNext: () -> Unit) {
    var full by remember { mutableStateOf(false) }
    TeachFrame(button = tr("شروع تمرین", "Start practice", "开始练习"), onNext = onNext) {
        Text(tr("🧩 مرور سریع پیش از تمرین", "🧩 Quick review before practice", "🧩 练习前快速回顾"), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.primary)
        AutoText(step.g.title.fa, Modifier.fillMaxWidth().padding(top = 6.dp), style = MaterialTheme.typography.headlineSmall)
        Fr(step.g.title.fr, Modifier.fillMaxWidth(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        if (step.g.table.isNotEmpty()) { LessonTable(step.g); Spacer(Modifier.height(12.dp)) }
        SectionCard { step.g.examples.take(3).forEach { ExampleRow(it.fr, it.fa) } }
        Spacer(Modifier.height(12.dp))
        SecondaryButton(tr("📖 خواندن دوباره‌ی کل درس", "📖 Read the whole lesson again", "📖 重新阅读整课"), Modifier.fillMaxWidth()) { full = true }
    }
    if (full) LessonDialog(listOf(step.g)) { full = false }
}
