package com.fitalarm.app.ui.theme

import android.graphics.Typeface
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

/** Paleta: grafite levemente esverdeado + um único verde neon como acento. */
object Fit {
    val Bg = Color(0xFF0C0F0D)
    val Surface = Color(0xFF151A17)
    val SurfaceHigh = Color(0xFF1E2521)
    val Line = Color(0xFF2B3430)
    val Neon = Color(0xFF39FF6A)
    val NeonDim = Color(0xFF1FA84A)
    val NeonDeep = Color(0xFF10381D)
    val OnNeon = Color(0xFF04210E)
    val Text = Color(0xFFEAF2EC)
    val Muted = Color(0xFF8D9A92)
    val Warn = Color(0xFFFFC857)
    val Danger = Color(0xFFFF5C5C)
}

/** Condensada em negrito (fonte do sistema): dá o tom de cartaz esportivo sem baixar fontes. */
val DisplayFont: FontFamily = FontFamily(Typeface.create("sans-serif-condensed", Typeface.BOLD))

private val FitColors = darkColorScheme(
    primary = Fit.Neon,
    onPrimary = Fit.OnNeon,
    primaryContainer = Fit.NeonDeep,
    onPrimaryContainer = Fit.Neon,
    secondary = Fit.NeonDim,
    onSecondary = Fit.OnNeon,
    secondaryContainer = Fit.SurfaceHigh,
    onSecondaryContainer = Fit.Text,
    tertiary = Fit.Warn,
    onTertiary = Color.Black,
    background = Fit.Bg,
    onBackground = Fit.Text,
    surface = Fit.Surface,
    onSurface = Fit.Text,
    surfaceVariant = Fit.SurfaceHigh,
    onSurfaceVariant = Fit.Muted,
    surfaceContainer = Fit.Surface,
    surfaceContainerHigh = Fit.SurfaceHigh,
    surfaceContainerHighest = Fit.SurfaceHigh,
    outline = Fit.Line,
    outlineVariant = Fit.Line,
    error = Fit.Danger,
    onError = Color.Black,
)

private fun display(size: Int, spacing: Int = 0) = TextStyle(
    fontFamily = DisplayFont,
    fontWeight = FontWeight.Bold,
    fontSize = size.sp,
    lineHeight = (size + 2).sp,
    letterSpacing = spacing.sp,
)

val FitTypography = Typography(
    displayLarge = display(96, -2),
    displayMedium = display(64, -1),
    displaySmall = display(44),
    headlineLarge = display(36),
    headlineMedium = display(28),
    headlineSmall = display(22),
    titleLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 20.sp, lineHeight = 26.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 16.sp, lineHeight = 22.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 14.sp, lineHeight = 20.sp),
    bodyLarge = TextStyle(fontSize = 16.sp, lineHeight = 24.sp),
    bodyMedium = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
    bodySmall = TextStyle(fontSize = 12.sp, lineHeight = 16.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.Medium, fontSize = 11.sp, lineHeight = 16.sp),
)

@Composable
fun FitAlarmTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = FitColors, typography = FitTypography, content = content)
}
