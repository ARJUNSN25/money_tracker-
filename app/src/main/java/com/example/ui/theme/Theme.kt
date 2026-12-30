package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val LightColorScheme = lightColorScheme(
    primary = EmeraldPrimary,
    onPrimary = EmeraldOnPrimary,
    primaryContainer = EmeraldContainer,
    onPrimaryContainer = EmeraldOnContainer,
    secondary = TerracottaSecondary,
    onSecondary = TerracottaOnSecondary,
    secondaryContainer = TerracottaContainer,
    onSecondaryContainer = TerracottaOnContainer,
    tertiary = GoldTertiary,
    onTertiary = GoldOnTertiary,
    tertiaryContainer = GoldContainer,
    onTertiaryContainer = GoldOnContainer,
    background = WarmIvory,
    onBackground = DeepInk,
    surface = PureWhite,
    onSurface = DeepInk,
    surfaceVariant = SoftSand,
    onSurfaceVariant = MutedSlate,
    surfaceContainerLowest = PureWhite,
    surfaceContainerLow = Color(0xFFF6F2EB),
    surfaceContainer = SoftSand,
    surfaceContainerHigh = WarmSandDeep,
    surfaceContainerHighest = Color(0xFFDDD2C2),
    outline = WarmOutline,
    outlineVariant = WarmOutlineVariant,
    error = ErrorCrimson,
    onError = PureWhite,
    errorContainer = ErrorContainerLight,
    onErrorContainer = ErrorOnContainerLight,
)

private val DarkColorScheme = darkColorScheme(
    primary = EmeraldDarkPrimary,
    onPrimary = EmeraldDarkOnPrimary,
    primaryContainer = EmeraldDarkContainer,
    onPrimaryContainer = EmeraldDarkOnContainer,
    secondary = TerracottaDarkSecondary,
    onSecondary = TerracottaDarkOnSecondary,
    secondaryContainer = TerracottaDarkContainer,
    onSecondaryContainer = TerracottaDarkOnContainer,
    tertiary = GoldDarkTertiary,
    onTertiary = GoldDarkOnTertiary,
    tertiaryContainer = GoldDarkContainer,
    onTertiaryContainer = GoldDarkOnContainer,
    background = DarkCanvas,
    onBackground = SoftCream,
    surface = DarkSurface,
    onSurface = SoftCream,
    surfaceVariant = DarkSurfaceHigh,
    onSurfaceVariant = MutedCream,
    surfaceContainerLowest = Color(0xFF0E1412),
    surfaceContainerLow = Color(0xFF17201D),
    surfaceContainer = DarkSurface,
    surfaceContainerHigh = DarkSurfaceHigh,
    surfaceContainerHighest = Color(0xFF2D3C37),
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    error = ErrorDark,
    onError = ErrorDarkOn,
    errorContainer = ErrorDarkContainer,
    onErrorContainer = ErrorDarkOnContainer,
)

val AppShapes = Shapes(
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MoneyTrackTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = AppTypography,
        shapes = AppShapes,
        content = content,
    )
}
