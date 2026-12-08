package app.captef.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.captef.domain.TextUtil

/** Text whose direction and alignment follow its own script (Persian right, French left). */
@Composable
fun AutoText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    center: Boolean = false,
    maxLines: Int = Int.MAX_VALUE,
) {
    val rtl = TextUtil.isRtl(text)
    Text(
        text = rich(TextUtil.isolateRuns(text, rtl)),
        modifier = modifier,
        style = style.copy(textDirection = if (rtl) TextDirection.Rtl else TextDirection.Ltr),
        color = color,
        fontWeight = fontWeight,
        textAlign = if (center) TextAlign.Center else if (rtl) TextAlign.Right else TextAlign.Left,
        maxLines = maxLines,
        overflow = TextOverflow.Ellipsis,
    )
}

/** French text: always left-to-right. */
@Composable
fun Fr(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    center: Boolean = false,
) {
    Text(text, modifier, style = style.copy(textDirection = TextDirection.Ltr), color = color, fontWeight = fontWeight,
        textAlign = if (center) TextAlign.Center else TextAlign.Left)
}

/** `**bold**` support for explanations. */
fun rich(text: String) = buildAnnotatedString {
    val parts = text.split("**")
    parts.forEachIndexed { i, part ->
        if (i % 2 == 1 && i < parts.size - (if (parts.size % 2 == 0) 1 else 0)) withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(part) }
        else append(part)
    }
}

@Composable
fun Ltr(content: @Composable () -> Unit) =
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)

@Composable
fun SectionCard(
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.surface,
    onClick: (() -> Unit)? = null,
    padding: Dp = 16.dp,
    content: @Composable ColumnScope.() -> Unit,
) {
    val m = modifier.fillMaxWidth()
    Surface(
        modifier = if (onClick != null) m.clip(MaterialTheme.shapes.large).clickable(onClick = onClick) else m,
        shape = MaterialTheme.shapes.large,
        color = color,
        tonalElevation = 0.dp,
        shadowElevation = 1.dp,
    ) {
        Column(Modifier.padding(padding), content = content)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, color: Color = MaterialTheme.colorScheme.primary, onClick: () -> Unit) {
    Button(onClick = onClick, enabled = enabled, modifier = modifier.fillMaxWidth().heightIn(min = 52.dp),
        shape = MaterialTheme.shapes.medium, colors = ButtonDefaults.buttonColors(containerColor = color)) {
        Text(text, style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
fun SecondaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, onClick: () -> Unit) {
    OutlinedButton(onClick = onClick, enabled = enabled, modifier = modifier.heightIn(min = 48.dp), shape = MaterialTheme.shapes.medium) {
        Text(text, style = MaterialTheme.typography.labelLarge)
    }
}

/** Round "listen" button. */
@Composable
fun AudioButton(onClick: () -> Unit, modifier: Modifier = Modifier, size: Dp = 48.dp, label: String = "🔊", active: Boolean = false) {
    Box(
        modifier.size(size).clip(CircleShape)
            .background(if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.primaryContainer)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(label, fontSize = (size.value * 0.42f).sp)
    }
}

@Composable
fun Pill(text: String, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.surfaceVariant, content: Color = MaterialTheme.colorScheme.onSurfaceVariant) {
    Box(modifier.clip(RoundedCornerShape(50)).background(color).padding(horizontal = 10.dp, vertical = 3.dp)) {
        Text(text, style = MaterialTheme.typography.labelMedium, color = content, maxLines = 1)
    }
}

@Composable
fun ProgressRing(progress: Float, modifier: Modifier = Modifier, size: Dp = 64.dp, stroke: Dp = 7.dp,
                 color: Color = MaterialTheme.colorScheme.tertiary, track: Color = MaterialTheme.colorScheme.surfaceVariant,
                 content: @Composable () -> Unit = {}) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), label = "ring")
    Box(modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(size)) {
            val s = stroke.toPx()
            val d = this.size.minDimension - s
            val tl = Offset(s / 2, s / 2)
            drawArc(track, 0f, 360f, false, tl, Size(d, d), style = Stroke(s))
            drawArc(color, -90f, 360f * p, false, tl, Size(d, d), style = Stroke(s, cap = StrokeCap.Round))
        }
        content()
    }
}

@Composable
fun Bar(progress: Float, modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.primary, height: Dp = 8.dp) {
    val p by animateFloatAsState(progress.coerceIn(0f, 1f), label = "bar")
    // Drawn manually so that it fills from the right in the RTL interface.
    Box(modifier.fillMaxWidth().height(height).clip(RoundedCornerShape(50)).background(MaterialTheme.colorScheme.surfaceVariant)) {
        Box(Modifier.fillMaxWidth(p).height(height).clip(RoundedCornerShape(50)).background(color))
    }
}

@Composable
fun Stars(n: Int, modifier: Modifier = Modifier, size: Int = 14) {
    Row(modifier) { repeat(3) { Text(if (it < n) "★" else "☆", fontSize = size.sp, color = if (it < n) Color(0xFFF59F00) else MaterialTheme.colorScheme.outline) } }
}

@Composable
fun Loading(text: String = "", modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        CircularProgressIndicator()
        if (text.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
        }
    }
}

/** Widest the app's content gets: on tablets and in landscape it stays a readable centred column instead of stretching. */
val MaxContentWidth = 640.dp

@Composable
fun ReadableWidth(content: @Composable () -> Unit) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
        Box(Modifier.widthIn(max = MaxContentWidth).fillMaxSize()) { content() }
    }
}

val ACCENTS = listOf("é", "è", "ê", "à", "â", "ç", "ù", "û", "î", "ï", "ô", "œ", "ë", "'", "É", "À", "Ç")

/** Row of accented letters above the keyboard. */
@Composable
fun AccentBar(onChar: (String) -> Unit, modifier: Modifier = Modifier) {
    Ltr {
        Row(modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            for (c in ACCENTS) {
                Box(Modifier.clip(RoundedCornerShape(8.dp)).background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable { onChar(c) }.padding(horizontal = 12.dp, vertical = 8.dp)) {
                    Text(c, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
                }
            }
        }
    }
}

@Composable
fun Banner(text: String, color: Color, content: Color, modifier: Modifier = Modifier, action: String? = null, onAction: (() -> Unit)? = null) {
    Row(modifier.fillMaxWidth().clip(MaterialTheme.shapes.medium).background(color).padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        AutoText(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = content)
        if (action != null && onAction != null) {
            Spacer(Modifier.width(8.dp))
            Text(action, Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onAction).padding(8.dp),
                style = MaterialTheme.typography.labelLarge, color = content, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
fun Bullet(text: String, modifier: Modifier = Modifier, mark: String = "•") {
    Row(modifier.fillMaxWidth().padding(vertical = 3.dp)) {
        Text(mark, Modifier.width(20.dp), color = MaterialTheme.colorScheme.primary)
        AutoText(text, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
fun Outlined(modifier: Modifier = Modifier, color: Color = MaterialTheme.colorScheme.outlineVariant, content: @Composable () -> Unit) {
    Box(modifier.clip(MaterialTheme.shapes.medium).border(1.5.dp, color, MaterialTheme.shapes.medium)) { content() }
}

@Composable
fun RowScope.Stat(emoji: String, value: String, label: String) {
    Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(emoji, fontSize = 22.sp)
        Text(value, style = MaterialTheme.typography.titleMedium, color = LocalContentColor.current)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

fun faNum(n: Int): String = app.captef.domain.SessionBuilder.fa(n)

/** Two-digit number for clocks (minutes:seconds), in the interface's digits. */
fun faNum2(n: Int): String = app.captef.i18n.localDigits(n.toString().padStart(2, '0'))
