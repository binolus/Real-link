package com.watch5.link.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

object RealLinkPalette {
    val ActionBlueLight = Color(0xFF0066CC)
    val ActionBlueDark = Color(0xFF3B9EFF)

    // Light surfaces: clean Apple Health off-white canvas with crisp white cards
    val CanvasLight = Color(0xFFF2F2F7)
    val CardLight = Color(0xFFFFFFFF)
    val CardSubtleLight = Color(0xFFF8F8FA)
    val InkLight = Color(0xFF1C1C1E)
    val MutedInkLight = Color(0xFF5A5A60)
    val DividerLight = Color(0xFFE5E5EA)

    // Dark surfaces: obsidian canvas with elevated charcoal cards
    val CanvasDark = Color(0xFF0B0C10)
    val CardDark = Color(0xFF16181F)
    val CardSubtleDark = Color(0xFF1F222C)
    val InkDark = Color(0xFFF5F6FA)
    val MutedInkDark = Color(0xFF9BA0B0)
    val DividerDark = Color(0xFF262A36)

    // Semantic health metric accents
    val StepsGreen = Color(0xFF22C55E)
    val StepsGreenDark = Color(0xFF34D399)
    val HeartRed = Color(0xFFF43F5E)
    val Spo2Blue = Color(0xFF0EA5E9)
    val SleepIndigo = Color(0xFF6366F1)
    val CaloriesAmber = Color(0xFFF59E0B)

    val ConnectedLight = Color(0xFF15803D)
    val ConnectedDark = Color(0xFF34D399)
    val ErrorLight = Color(0xFFDC2626)
    val ErrorDark = Color(0xFFFF5A5F)
}

private val LightColors = lightColorScheme(
    primary = RealLinkPalette.ActionBlueLight,
    onPrimary = Color.White,
    secondaryContainer = Color(0xFFE5F0FC),
    onSecondaryContainer = RealLinkPalette.ActionBlueLight,
    background = RealLinkPalette.CanvasLight,
    onBackground = RealLinkPalette.InkLight,
    surface = RealLinkPalette.CardLight,
    onSurface = RealLinkPalette.InkLight,
    surfaceVariant = RealLinkPalette.CardSubtleLight,
    onSurfaceVariant = RealLinkPalette.MutedInkLight,
    outline = RealLinkPalette.DividerLight,
    error = RealLinkPalette.ErrorLight,
    onError = Color.White
)

private val DarkColors = darkColorScheme(
    primary = RealLinkPalette.ActionBlueDark,
    onPrimary = Color(0xFF061322),
    secondaryContainer = Color(0xFF1A2D45),
    onSecondaryContainer = RealLinkPalette.ActionBlueDark,
    background = RealLinkPalette.CanvasDark,
    onBackground = RealLinkPalette.InkDark,
    surface = RealLinkPalette.CardDark,
    onSurface = RealLinkPalette.InkDark,
    surfaceVariant = RealLinkPalette.CardSubtleDark,
    onSurfaceVariant = RealLinkPalette.MutedInkDark,
    outline = RealLinkPalette.DividerDark,
    error = RealLinkPalette.ErrorDark,
    onError = Color.Black
)

private val RealLinkTypography = Typography(
    displayLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 38.sp,
        lineHeight = 42.sp,
        letterSpacing = (-0.8).sp
    ),
    headlineMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Bold,
        fontSize = 26.sp,
        lineHeight = 32.sp,
        letterSpacing = (-0.3).sp
    ),
    titleLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 20.sp,
        lineHeight = 25.sp
    ),
    titleMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 16.sp,
        lineHeight = 22.sp
    ),
    bodyLarge = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 15.sp,
        lineHeight = 22.sp
    ),
    bodyMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.Normal,
        fontSize = 13.sp,
        lineHeight = 18.sp
    ),
    labelMedium = TextStyle(
        fontFamily = FontFamily.SansSerif,
        fontWeight = FontWeight.SemiBold,
        fontSize = 12.sp,
        lineHeight = 16.sp
    )
)

@Composable
fun Watch5Theme(
    darkTheme: Boolean,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = RealLinkTypography,
        content = content
    )
}
