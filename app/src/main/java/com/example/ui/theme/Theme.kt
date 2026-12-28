package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

data class FinTrekSemanticColors(
    val income: Color,
    val expense: Color,
    val warning: Color,
    val gold: Color,
    val sync: Color,
    val cardBorder: Color,
    val heroTop: Color,
    val heroBottom: Color,
    val heroGlow: Color,
    val isDark: Boolean,
)

private val LightSemanticColors = FinTrekSemanticColors(
    income = IncomeEmeraldLight,
    expense = ExpenseCoralLight,
    warning = WarningAmber,
    gold = ChampagneGoldDark,
    sync = SyncBlue,
    cardBorder = LightOutlineVariant,
    heroTop = ObsidianHeroTop,
    heroBottom = ObsidianHeroBottom,
    heroGlow = ObsidianGlow,
    isDark = false,
)

private val DarkSemanticColors = FinTrekSemanticColors(
    income = IncomeEmeraldDark,
    expense = ExpenseCoralDark,
    warning = Color(0xFFF2AA5B),
    gold = ChampagneGold,
    sync = SyncBlueDark,
    cardBorder = DarkOutlineVariant,
    heroTop = Color(0xFF0E251F),
    heroBottom = Color(0xFF194236),
    heroGlow = EmeraldBright,
    isDark = true,
)

val LocalFinTrekColors = staticCompositionLocalOf { LightSemanticColors }

object FinTrekColors {
    val current: FinTrekSemanticColors
        @Composable
        @ReadOnlyComposable
        get() = LocalFinTrekColors.current
}

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = Color.White,
    primaryContainer = EmeraldSoftContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = ChampagneGoldDark,
    onSecondary = Color.White,
    secondaryContainer = ChampagneGoldLight,
    onSecondaryContainer = Color(0xFF3E2B07),
    tertiary = SyncBlue,
    onTertiary = Color.White,
    tertiaryContainer = Color(0xFFDCEBFA),
    onTertiaryContainer = Color(0xFF0C2D52),
    background = LightBackground,
    onBackground = LightOnSurface,
    surface = LightSurface,
    onSurface = LightOnSurface,
    surfaceVariant = LightSurfaceVariant,
    onSurfaceVariant = LightOnSurfaceVariant,
    surfaceContainerLowest = Color.White,
    surfaceContainerLow = Color(0xFFFAFBF9),
    surfaceContainer = LightSurfaceVariant,
    surfaceContainerHigh = LightSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFFDCE3DF),
    outline = LightOutline,
    outlineVariant = LightOutlineVariant,
    error = ExpenseCoralLight,
    onError = Color.White,
    errorContainer = Color(0xFFFCE5E5),
    onErrorContainer = Color(0xFF5D1313),
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldBright,
    onPrimary = Color(0xFF04261B),
    primaryContainer = Color(0xFF124635),
    onPrimaryContainer = Color(0xFFBDF5E0),
    secondary = ChampagneGold,
    onSecondary = Color(0xFF2D2005),
    secondaryContainer = Color(0xFF4C3812),
    onSecondaryContainer = ChampagneGoldLight,
    tertiary = SyncBlueDark,
    onTertiary = Color(0xFF072344),
    tertiaryContainer = Color(0xFF143A64),
    onTertiaryContainer = Color(0xFFD4E6FA),
    background = DarkBackground,
    onBackground = DarkOnSurface,
    surface = DarkSurface,
    onSurface = DarkOnSurface,
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceContainerLowest = Color(0xFF080E0C),
    surfaceContainerLow = DarkSurface,
    surfaceContainer = DarkSurfaceVariant,
    surfaceContainerHigh = DarkSurfaceContainerHigh,
    surfaceContainerHighest = Color(0xFF2A3E37),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = ExpenseCoralDark,
    onError = Color(0xFF3E0A0A),
    errorContainer = Color(0xFF5C1E1E),
    onErrorContainer = Color(0xFFFFD6D6),
)

val FinTrekShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun FinTrekTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val semanticColors = if (darkTheme) DarkSemanticColors else LightSemanticColors

    CompositionLocalProvider(LocalFinTrekColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = FinTrekTypography,
            shapes = FinTrekShapes,
            content = content,
        )
    }
}
