package com.omari.sitereport.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightSiteReportColorScheme = lightColorScheme(
    primary = BlueprintNavy,
    onPrimary = Color.White,
    primaryContainer = BlueprintNavyContainer,
    onPrimaryContainer = OnBlueprintNavyContainer,
    secondary = SafetyAmber,
    onSecondary = Color.White,
    secondaryContainer = SafetyAmberContainer,
    onSecondaryContainer = OnSafetyAmberContainer,
    tertiary = DraftingTeal,
    onTertiary = Color.White,
    tertiaryContainer = DraftingTealContainer,
    onTertiaryContainer = OnDraftingTealContainer,
    background = AlabasterSurface,
    onBackground = CharcoalInk,
    surface = DraftingPaper,
    onSurface = CharcoalInk,
    surfaceVariant = StoneSurfaceVariant,
    onSurfaceVariant = SlateSecondaryInk,
    surfaceContainerLowest = DraftingPaper,
    surfaceContainerLow = Color(0xFFFAF8F4),
    surfaceContainer = Color(0xFFF2EFE8),
    surfaceContainerHigh = StoneSurfaceVariant,
    outline = WarmOutline,
    outlineVariant = SubtleOutlineVariant,
    error = SeverityCritical,
    onError = Color.White,
    errorContainer = SeverityCriticalContainer,
    onErrorContainer = Color(0xFF5B120B)
)

private val DarkSiteReportColorScheme = darkColorScheme(
    primary = DarkPrimarySky,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = Color(0xFFDCEBFF),
    secondary = DarkAmber,
    onSecondary = Color(0xFF3E1902),
    secondaryContainer = DarkAmberContainer,
    onSecondaryContainer = Color(0xFFFFDEC8),
    tertiary = Color(0xFF6CD6A4),
    onTertiary = Color(0xFF063420),
    tertiaryContainer = Color(0xFF1A4F38),
    onTertiaryContainer = Color(0xFFD1F5E3),
    background = DarkBlueprintBg,
    onBackground = DarkInk,
    surface = DarkBlueprintSurface,
    onSurface = DarkInk,
    surfaceVariant = DarkBlueprintSurfaceVariant,
    onSurfaceVariant = DarkSecondaryInk,
    surfaceContainerLowest = DarkBlueprintBg,
    surfaceContainerLow = Color(0xFF141C26),
    surfaceContainer = DarkBlueprintSurface,
    surfaceContainerHigh = DarkBlueprintSurfaceVariant,
    outline = DarkOutline,
    outlineVariant = Color(0xFF2C394A),
    error = Color(0xFFFF8A80),
    onError = Color(0xFF5D0E08),
    errorContainer = Color(0xFF6B1810),
    onErrorContainer = Color(0xFFFFDAD6)
)

val SiteReportShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(26.dp)
)

@Composable
fun SiteReportTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkSiteReportColorScheme else LightSiteReportColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = SiteReportTypography,
        shapes = SiteReportShapes,
        content = content
    )
}
