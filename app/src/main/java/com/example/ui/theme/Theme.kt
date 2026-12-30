package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class TradingSemanticColors(
    val profit: Color,
    val profitContainer: Color,
    val loss: Color,
    val lossContainer: Color,
    val warning: Color,
    val warningContainer: Color,
    val accentCyan: Color,
    val emaFast: Color,
    val emaSlow: Color,
    val smaLine: Color,
    val chartGrid: Color,
    val borderSubtle: Color,
    val surfaceElevated: Color,
)

private val DarkSemanticColors = TradingSemanticColors(
    profit = EmeraldProfit,
    profitContainer = EmeraldContainerDark,
    loss = CrimsonLoss,
    lossContainer = CrimsonContainerDark,
    warning = AmberWarn,
    warningContainer = AmberContainerDark,
    accentCyan = CyanAccent,
    emaFast = CyanAccent,
    emaSlow = AmberWarn,
    smaLine = VioletIndicator,
    chartGrid = Color(0xFF1A2433),
    borderSubtle = HairlineDark,
    surfaceElevated = SlateSurfaceElevated,
)

private val LightSemanticColors = TradingSemanticColors(
    profit = EmeraldLight,
    profitContainer = EmeraldContainerLight,
    loss = CrimsonLight,
    lossContainer = CrimsonContainerLight,
    warning = AmberLight,
    warningContainer = Color(0xFFFEF3C7),
    accentCyan = CyanLight,
    emaFast = CyanLight,
    emaSlow = AmberLight,
    smaLine = Color(0xFF7C3AED),
    chartGrid = Color(0xFFE2E8F0),
    borderSubtle = HairlineLight,
    surfaceElevated = CardTintLight,
)

val LocalTradingColors = staticCompositionLocalOf { DarkSemanticColors }

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldProfit,
    onPrimary = Color(0xFF04261B),
    primaryContainer = EmeraldContainerDark,
    onPrimaryContainer = Color(0xFF6EE7B7),
    secondary = CyanAccent,
    onSecondary = Color(0xFF042233),
    secondaryContainer = CyanContainerDark,
    onSecondaryContainer = Color(0xFFBAE6FD),
    tertiary = AmberWarn,
    onTertiary = Color(0xFF2B1C00),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = Color(0xFFFCD34D),
    error = CrimsonLoss,
    onError = Color(0xFF2B0607),
    errorContainer = CrimsonContainerDark,
    onErrorContainer = Color(0xFFFCA5A5),
    background = ObsidianBg,
    onBackground = InkLight,
    surface = SlateSurface,
    onSurface = InkLight,
    surfaceVariant = SlateSurfaceElevated,
    onSurfaceVariant = InkMutedDark,
    surfaceContainerLowest = ObsidianBg,
    surfaceContainerLow = SlateSurface,
    surfaceContainer = SlateSurfaceElevated,
    surfaceContainerHigh = SlateSurfaceHighest,
    outline = HairlineDark,
    outlineVariant = Color(0xFF1E293B),
)

private val LightColorScheme = lightColorScheme(
    primary = EmeraldLight,
    onPrimary = Color.White,
    primaryContainer = EmeraldContainerLight,
    onPrimaryContainer = Color(0xFF064E3B),
    secondary = CyanLight,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFE0F2FE),
    onSecondaryContainer = Color(0xFF0C4A6E),
    tertiary = AmberLight,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFFEF3C7),
    onTertiaryContainer = Color(0xFF78350F),
    error = CrimsonLight,
    onError = Color.White,
    errorContainer = CrimsonContainerLight,
    onErrorContainer = Color(0xFF7F1D1D),
    background = PaperBg,
    onBackground = InkDark,
    surface = CardWhite,
    onSurface = InkDark,
    surfaceVariant = CardTintLight,
    onSurfaceVariant = InkMutedLight,
    surfaceContainerLowest = CardWhite,
    surfaceContainerLow = Color(0xFFF8FAFC),
    surfaceContainer = CardTintLight,
    surfaceContainerHigh = Color(0xFFE2E8F0),
    outline = HairlineLight,
    outlineVariant = Color(0xFFE5EAF2),
)

private val TradePulseShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(18.dp),
    extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun TradePulseTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalTradingColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = Typography,
            shapes = TradePulseShapes,
            content = content,
        )
    }
}
