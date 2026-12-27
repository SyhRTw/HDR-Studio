package com.hdrstudio.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.Typography
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** Hand-picked palette: electric blue + ink + airy glass surfaces. */
object Palette {
    val Blue = Color(0xFF1677FF)
    val DeepBlue = Color(0xFF0A5BFF)
    val Cyan = Color(0xFF10B8E8)
    val Ice = Color(0xFFEAF4FF)
    val Mint = Color(0xFF12B76A)
    val Amber = Color(0xFFF79009)
    val Red = Color(0xFFF04438)
    val Violet = Color(0xFF7A5CFF)
    val Ink = Color(0xFF0B1526)
    val InkSoft = Color(0xFF1E2A3D)
    val Muted = Color(0xFF68758A)
    val Faint = Color(0xFF98A4B7)
    val Background = Color(0xFFF4F7FC)
    val Card = Color(0xFFFFFFFF)
    val Line = Color(0xFFE6ECF5)
    val Track = Color(0xFFE7EEF8)
    val BlueSoft = Color(0xFFEAF3FF)
    val CyanSoft = Color(0xFFE7FAFE)
    val GreenSoft = Color(0xFFE8F9F0)
    val AmberSoft = Color(0xFFFFF4E3)
    val RedSoft = Color(0xFFFFECEA)

    val HeroGradient = Brush.linearGradient(listOf(Color(0xFF0B57F5), Color(0xFF1DA8FF)))
    val CoolGradient = Brush.linearGradient(listOf(Color(0xFF1178FF), Color(0xFF35D2F5)))
    val MintGradient = Brush.linearGradient(listOf(Color(0xFF07A86A), Color(0xFF4FDB9C)))
    val VioletGradient = Brush.linearGradient(listOf(Color(0xFF6C55FF), Color(0xFFAA7CFF)))
}

private val LightColors = lightColorScheme(
    primary = Palette.Blue,
    onPrimary = Color.White,
    primaryContainer = Palette.BlueSoft,
    onPrimaryContainer = Color(0xFF063B9B),
    secondary = Palette.Cyan,
    onSecondary = Color.White,
    secondaryContainer = Palette.CyanSoft,
    onSecondaryContainer = Color(0xFF065269),
    tertiary = Palette.Violet,
    onTertiary = Color.White,
    background = Palette.Background,
    onBackground = Palette.Ink,
    surface = Palette.Card,
    onSurface = Palette.Ink,
    surfaceVariant = Color(0xFFF1F5FB),
    onSurfaceVariant = Palette.Muted,
    outline = Color(0xFFC9D3E2),
    outlineVariant = Palette.Line,
    error = Palette.Red,
    onError = Color.White,
    errorContainer = Palette.RedSoft,
    onErrorContainer = Color(0xFF9B1C13),
    surfaceContainer = Color(0xFFF8FAFE),
    surfaceContainerHigh = Color(0xFFFFFFFF),
    surfaceContainerHighest = Color(0xFFF2F6FC),
    surfaceContainerLow = Color(0xFFF9FBFE),
)

private val AppTypography = Typography(
    displayLarge = TextStyle(fontWeight = FontWeight.Black, fontSize = 44.sp, lineHeight = 50.sp, letterSpacing = (-1.2).sp),
    displayMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 36.sp, lineHeight = 42.sp, letterSpacing = (-0.8).sp),
    headlineLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 30.sp, lineHeight = 36.sp, letterSpacing = (-0.6).sp),
    headlineMedium = TextStyle(fontWeight = FontWeight.Bold, fontSize = 25.sp, lineHeight = 31.sp, letterSpacing = (-0.4).sp),
    headlineSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 21.sp, lineHeight = 27.sp),
    titleLarge = TextStyle(fontWeight = FontWeight.Bold, fontSize = 19.sp, lineHeight = 25.sp),
    titleMedium = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 15.sp, lineHeight = 21.sp),
    titleSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 13.sp, lineHeight = 18.sp),
    bodyLarge = TextStyle(fontWeight = FontWeight.Normal, fontSize = 15.sp, lineHeight = 22.sp),
    bodyMedium = TextStyle(fontWeight = FontWeight.Normal, fontSize = 13.sp, lineHeight = 19.sp),
    bodySmall = TextStyle(fontWeight = FontWeight.Normal, fontSize = 12.sp, lineHeight = 17.sp),
    labelLarge = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 14.sp, lineHeight = 20.sp),
    labelMedium = TextStyle(fontWeight = FontWeight.Medium, fontSize = 12.sp, lineHeight = 16.sp),
    labelSmall = TextStyle(fontWeight = FontWeight.SemiBold, fontSize = 10.sp, lineHeight = 14.sp, letterSpacing = 0.2.sp),
)

private val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

@Composable
fun HdrStudioTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
