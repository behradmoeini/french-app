package app.captef.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.captef.resources.Res
import app.captef.resources.vazirmatn_bold
import app.captef.resources.vazirmatn_medium
import app.captef.resources.vazirmatn_regular
import org.jetbrains.compose.resources.Font

@Composable
fun vazirmatn() = FontFamily(
    Font(Res.font.vazirmatn_regular, FontWeight.Normal),
    Font(Res.font.vazirmatn_medium, FontWeight.Medium),
    Font(Res.font.vazirmatn_bold, FontWeight.Bold),
)

/** Colours with a meaning of their own, outside the Material roles. */
data class ExtraColors(
    val success: Color,
    val successContainer: Color,
    val warn: Color,
    val warnContainer: Color,
    val masculine: Color,
    val feminine: Color,
    val gold: Color,
)

val LocalExtra = staticCompositionLocalOf {
    ExtraColors(Color(0xFF2F9E44), Color(0xFFD3F9D8), Color(0xFFE8590C), Color(0xFFFFE8CC), Color(0xFF1C7ED6), Color(0xFFE64980), Color(0xFFF59F00))
}

private val Light = lightColorScheme(
    primary = Color(0xFF2B4ACB),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFDEE4FF),
    onPrimaryContainer = Color(0xFF0B1E66),
    secondary = Color(0xFFD6336C),
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFFFDEEB),
    onSecondaryContainer = Color(0xFF5C0F2E),
    tertiary = Color(0xFFE67700),
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFFE8CC),
    onTertiaryContainer = Color(0xFF5C2E00),
    background = Color(0xFFF6F7FB),
    onBackground = Color(0xFF171A26),
    surface = Color.White,
    onSurface = Color(0xFF171A26),
    surfaceVariant = Color(0xFFE9ECF5),
    onSurfaceVariant = Color(0xFF50566B),
    outline = Color(0xFFB4BACB),
    outlineVariant = Color(0xFFDADEEA),
    error = Color(0xFFC92A2A),
    errorContainer = Color(0xFFFFE3E3),
    onErrorContainer = Color(0xFF6B1111),
    surfaceContainer = Color(0xFFFFFFFF),
    surfaceContainerHigh = Color(0xFFF0F2F9),
    surfaceContainerLow = Color(0xFFFAFBFE),
)

private val Dark = darkColorScheme(
    primary = Color(0xFFA9B9FF),
    onPrimary = Color(0xFF0B1E66),
    primaryContainer = Color(0xFF26378F),
    onPrimaryContainer = Color(0xFFDEE4FF),
    secondary = Color(0xFFFFA8C5),
    onSecondary = Color(0xFF5C0F2E),
    secondaryContainer = Color(0xFF7A1F43),
    onSecondaryContainer = Color(0xFFFFDEEB),
    tertiary = Color(0xFFFFC078),
    onTertiary = Color(0xFF5C2E00),
    tertiaryContainer = Color(0xFF7A4300),
    onTertiaryContainer = Color(0xFFFFE8CC),
    background = Color(0xFF0F1220),
    onBackground = Color(0xFFE6E8F2),
    surface = Color(0xFF171B2C),
    onSurface = Color(0xFFE6E8F2),
    surfaceVariant = Color(0xFF262B40),
    onSurfaceVariant = Color(0xFFB3B9CE),
    outline = Color(0xFF596080),
    outlineVariant = Color(0xFF32384F),
    error = Color(0xFFFF8787),
    errorContainer = Color(0xFF6B1111),
    onErrorContainer = Color(0xFFFFE3E3),
    surfaceContainer = Color(0xFF171B2C),
    surfaceContainerHigh = Color(0xFF20253A),
    surfaceContainerLow = Color(0xFF131727),
)

private fun type(family: FontFamily): Typography {
    val base = Typography()
    fun TextStyle.fa(lineHeight: Float) = copy(fontFamily = family, lineHeight = (fontSize.value * lineHeight).sp, letterSpacing = 0.sp)
    return Typography(
        displaySmall = base.displaySmall.fa(1.35f).copy(fontWeight = FontWeight.Bold),
        headlineLarge = base.headlineLarge.fa(1.4f).copy(fontWeight = FontWeight.Bold),
        headlineMedium = base.headlineMedium.fa(1.4f).copy(fontWeight = FontWeight.Bold),
        headlineSmall = base.headlineSmall.fa(1.45f).copy(fontWeight = FontWeight.Bold),
        titleLarge = base.titleLarge.fa(1.5f).copy(fontWeight = FontWeight.Bold),
        titleMedium = base.titleMedium.fa(1.55f).copy(fontWeight = FontWeight.Bold),
        titleSmall = base.titleSmall.fa(1.55f).copy(fontWeight = FontWeight.Medium),
        bodyLarge = base.bodyLarge.fa(1.75f),
        bodyMedium = base.bodyMedium.fa(1.75f),
        bodySmall = base.bodySmall.fa(1.7f),
        labelLarge = base.labelLarge.fa(1.5f).copy(fontWeight = FontWeight.Medium),
        labelMedium = base.labelMedium.fa(1.5f),
        labelSmall = base.labelSmall.fa(1.5f),
    )
}

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

/** A Persian interface is laid out right-to-left (French blocks opt back into LTR); English and Chinese are left-to-right. */
@Composable
fun CapTefTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    val extra = if (dark) ExtraColors(Color(0xFF69DB7C), Color(0xFF1B4D26), Color(0xFFFFA94D), Color(0xFF5C2E00), Color(0xFF74C0FC), Color(0xFFF783AC), Color(0xFFFFD43B))
    else ExtraColors(Color(0xFF2F9E44), Color(0xFFD3F9D8), Color(0xFFE8590C), Color(0xFFFFE8CC), Color(0xFF1C7ED6), Color(0xFFE64980), Color(0xFFF59F00))
    MaterialTheme(colorScheme = if (dark) Dark else Light, typography = type(vazirmatn()), shapes = AppShapes) {
        CompositionLocalProvider(LocalLayoutDirection provides if (app.captef.i18n.I18n.lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr, LocalExtra provides extra, content = content)
    }
}
