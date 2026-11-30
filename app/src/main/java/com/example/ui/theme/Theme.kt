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

private val LightColors = lightColorScheme(
    primary = ForestPrimary,
    onPrimary = Color.White,
    primaryContainer = ForestContainer,
    onPrimaryContainer = OnForestContainer,
    secondary = AmberSecondary,
    onSecondary = Color.White,
    secondaryContainer = AmberContainer,
    onSecondaryContainer = OnAmberContainer,
    tertiary = SlateTertiary,
    onTertiary = Color.White,
    tertiaryContainer = SlateContainer,
    onTertiaryContainer = OnSlateContainer,
    background = WarmIvoryBackground,
    onBackground = InkOnSurface,
    surface = WarmSurface,
    onSurface = InkOnSurface,
    surfaceVariant = WarmSurfaceVariant,
    onSurfaceVariant = InkMuted,
    outline = SubtleOutline,
    error = TerracottaError,
    onError = Color.White,
    errorContainer = TerracottaContainer,
    onErrorContainer = OnTerracottaContainer
)

private val DarkColors = darkColorScheme(
    primary = DarkForestPrimary,
    onPrimary = ForestPrimaryDark,
    primaryContainer = DarkForestContainer,
    onPrimaryContainer = ForestContainer,
    secondary = DarkAmberSecondary,
    onSecondary = Color(0xFF291600),
    secondaryContainer = DarkAmberContainer,
    onSecondaryContainer = AmberContainer,
    tertiary = Color(0xFF7DD3FC),
    onTertiary = Color(0xFF042733),
    tertiaryContainer = Color(0xFF133A48),
    onTertiaryContainer = SlateContainer,
    background = DarkBackground,
    onBackground = Color(0xFFECEAE3),
    surface = DarkSurface,
    onSurface = Color(0xFFECEAE3),
    surfaceVariant = DarkSurfaceVariant,
    onSurfaceVariant = Color(0xFFB5BEB8),
    outline = Color(0xFF39443E),
    error = Color(0xFFFCA5A5),
    onError = Color(0xFF450A0A),
    errorContainer = Color(0xFF7F1D1D),
    onErrorContainer = TerracottaContainer
)

val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun ShopLedgerTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = if (darkTheme) DarkColors else LightColors,
        typography = AppTypography,
        shapes = AppShapes,
        content = content
    )
}
