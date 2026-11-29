package com.acpdk.obdnex.ui.kit

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.acpdk.obdnex.R

enum class ThemeMode { Light, System, Dark }

@Immutable
data class DkColors(
    val bg: Color,
    val surface: Color,
    val surfaceSunk: Color,
    val line: Color,
    val lineStrong: Color,
    val text: Color,
    val textMuted: Color,
    val textFaint: Color,
    val accent: Color,
    val accentHover: Color,
    val accentSoft: Color,
    val onAccent: Color,
    val onSeal: Color,
    val knob: Color,
    val warn: Color,
    val warnSoft: Color,
    val danger: Color,
    val dangerSoft: Color,
    val scrim: Color,
    val edge: Color,
    val dark: Boolean,
)

val DkLight = DkColors(
    bg = Color(0xFFF3F5F7), surface = Color(0xFFFFFFFF), surfaceSunk = Color(0xFFE8ECF0),
    line = Color(0xFFD5DBE2), lineStrong = Color(0xFFB4BDC8),
    text = Color(0xFF1A2233), textMuted = Color(0xFF5B6677), textFaint = Color(0xFF8A94A3),
    accent = Color(0xFF1F7A6B), accentHover = Color(0xFF186457), accentSoft = Color(0xFFE8F3F0), onAccent = Color(0xFFFFFFFF),
    onSeal = Color(0xFFFFFFFF), knob = Color(0xFFFFFFFF),
    warn = Color(0xFF945D0B), warnSoft = Color(0xFFF6EAD3), danger = Color(0xFFB23A33), dangerSoft = Color(0xFFF6DFDC),
    scrim = Color(0x7310151D), edge = Color(0xB3FFFFFF), dark = false,
)

val DkDark = DkColors(
    bg = Color(0xFF10151D), surface = Color(0xFF171E28), surfaceSunk = Color(0xFF0B0F15),
    line = Color(0xFF263040), lineStrong = Color(0xFF3A4658),
    text = Color(0xFFE6EBF0), textMuted = Color(0xFF93A0B2), textFaint = Color(0xFF5E6A7C),
    accent = Color(0xFF4DB6A2), accentHover = Color(0xFF6CC8B6), accentSoft = Color(0xFF16322E), onAccent = Color(0xFF08201C),
    onSeal = Color(0xFF0B0F15), knob = Color(0xFFFFFFFF),
    warn = Color(0xFFE0A548), warnSoft = Color(0xFF33270F), danger = Color(0xFFEE7A70), dangerSoft = Color(0xFF3A1B19),
    scrim = Color(0x99000000), edge = Color(0x0AFFFFFF), dark = true,
)

object DkSpace {
    val s1 = 4.dp
    val s2 = 8.dp
    val s3 = 12.dp
    val s4 = 16.dp
    val s5 = 24.dp
    val s6 = 32.dp
    val s7 = 48.dp
    val s8 = 64.dp
}

object DkRadius {
    val inner = 4.dp
    val control = 6.dp
    val panel = 10.dp
}

object DkControl {
    val sm = 32.dp
    val md = 40.dp
    val lg = 48.dp
}

object DkMotion {
    const val FAST = 120
    const val BASE = 200
    const val SLOW = 320
    const val PRESS = 0.97f
    val ease = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val easeOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
    val easeIn = CubicBezierEasing(0.4f, 0f, 1f, 1f)
}

val Strong = FontWeight(650)

@Immutable
data class DkType(val mono: TextStyle, val monoLarge: TextStyle)

@Immutable
private data class Dk(val colors: DkColors, val type: DkType)

private val LocalDk = staticCompositionLocalOf<Dk> { error("DkTheme is missing") }

object DkTheme {
    val colors: DkColors
        @Composable @ReadOnlyComposable get() = LocalDk.current.colors
    val type: DkType
        @Composable @ReadOnlyComposable get() = LocalDk.current.type
}

private val Sans = FontFamily(
    Font(R.font.hanken_grotesk_400, FontWeight.Normal),
    Font(R.font.hanken_grotesk_500, FontWeight.Medium),
    Font(R.font.hanken_grotesk_650, Strong),
)

private val MonoStyle = TextStyle(
    fontFamily = FontFamily(Font(R.font.ibm_plex_mono_500, FontWeight.Medium)),
    fontWeight = FontWeight.Medium,
    fontFeatureSettings = "tnum",
)

private val Type = DkType(
    mono = MonoStyle.copy(fontSize = 14.sp, lineHeight = 20.sp, letterSpacing = 0.08.em),
    monoLarge = MonoStyle.copy(fontSize = 28.sp, lineHeight = 32.sp, letterSpacing = 0.08.em),
)

@Composable
fun DkTheme(mode: ThemeMode = ThemeMode.System, content: @Composable () -> Unit) {
    val colors = when (mode) {
        ThemeMode.Light -> DkLight
        ThemeMode.Dark -> DkDark
        ThemeMode.System -> if (isSystemInDarkTheme()) DkDark else DkLight
    }
    CompositionLocalProvider(LocalDk provides Dk(colors, Type)) {
        MaterialTheme(colorScheme = scheme(colors), typography = Typography, shapes = Shapes, content = content)
    }
}

private fun scheme(c: DkColors) = lightColorScheme(
    primary = c.accent, onPrimary = c.onAccent, primaryContainer = c.accentSoft, onPrimaryContainer = c.accent,
    secondary = c.accent, onSecondary = c.onAccent, secondaryContainer = c.accentSoft, onSecondaryContainer = c.accent,
    tertiary = c.warn, onTertiary = c.onSeal, tertiaryContainer = c.warnSoft, onTertiaryContainer = c.warn,
    error = c.danger, onError = c.onSeal, errorContainer = c.dangerSoft, onErrorContainer = c.danger,
    background = c.bg, onBackground = c.text, surface = c.surface, onSurface = c.text,
    surfaceVariant = c.surfaceSunk, onSurfaceVariant = c.textMuted, surfaceTint = Color.Transparent,
    inverseSurface = c.text, inverseOnSurface = c.bg, inversePrimary = c.accentHover,
    outline = c.lineStrong, outlineVariant = c.line, scrim = c.scrim,
    surfaceBright = c.surface, surfaceDim = c.surfaceSunk,
    surfaceContainerLowest = c.surface, surfaceContainerLow = c.surface, surfaceContainer = c.surface,
    surfaceContainerHigh = c.surface, surfaceContainerHighest = c.surface,
)

private fun style(size: Int, line: Float, weight: FontWeight = FontWeight.Normal, tracking: Float = 0f) = TextStyle(
    fontFamily = Sans,
    fontSize = size.sp,
    lineHeight = (size * line).sp,
    fontWeight = weight,
    letterSpacing = (tracking * size).sp,
)

private val Typography = Typography(
    displayLarge = style(80, 1.04f, Strong, -0.035f),
    displayMedium = style(56, 1.04f, Strong, -0.035f),
    displaySmall = style(40, 1.15f, Strong, -0.035f),
    headlineLarge = style(28, 1.3f, Strong, -0.02f),
    headlineMedium = style(23, 1.15f, Strong, -0.02f),
    headlineSmall = style(19, 1.3f, Strong, -0.02f),
    titleLarge = style(19, 1.3f, Strong, -0.02f),
    titleMedium = style(16, 1.3f, FontWeight.Medium),
    titleSmall = style(14, 1.3f, FontWeight.Medium),
    bodyLarge = style(16, 1.55f),
    bodyMedium = style(14, 1.55f),
    bodySmall = style(13, 1.4f),
    labelLarge = style(14, 1.3f, FontWeight.Medium),
    labelMedium = style(13, 1.3f, FontWeight.Medium),
    labelSmall = style(13, 1.3f, FontWeight.Medium),
)

private val Shapes = Shapes(
    extraSmall = RoundedCornerShape(DkRadius.inner),
    small = RoundedCornerShape(DkRadius.control),
    medium = RoundedCornerShape(DkRadius.panel),
    large = RoundedCornerShape(DkRadius.panel),
    extraLarge = RoundedCornerShape(DkRadius.panel),
)
