package ru.holodos.app.ui.theme

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val LeafGreen = Color(0xFF606D3D)
val LeafDark = Color(0xFF495832)
val SkyBlue = Color(0xFF526B6A)
val WarningOrange = Color(0xFF885120)
val DangerRed = Color(0xFFA2362B)
val Ink = Color(0xFF362E27)
val MutedInk = Color(0xFF706459)
val AppBackground = Color(0xFFFAF6EF)
val CardBackground = Color(0xFFFFFDF9)
val SoftGreen = Color(0xFFEBF0DF)

private val HolodColors = lightColorScheme(
    primary = Color(0xFF98412E),
    onPrimary = Color.White,
    primaryContainer = SoftGreen,
    onPrimaryContainer = LeafDark,
    secondary = LeafDark,
    secondaryContainer = Color(0xFFE2E9D1),
    onSecondaryContainer = Color(0xFF35452B),
    tertiaryContainer = Color(0xFFF7EAD5),
    onTertiaryContainer = WarningOrange,
    onSurfaceVariant = MutedInk,
    surfaceVariant = Color(0xFFF1EADF),
    surfaceContainerLowest = CardBackground,
    surfaceContainerLow = CardBackground,
    surfaceContainer = CardBackground,
    surfaceContainerHigh = CardBackground,
    surfaceContainerHighest = Color(0xFFF1EADF),
    outlineVariant = Color(0xFFDED5C7),
    surfaceTint = Color.Transparent,
    tertiary = WarningOrange,
    error = DangerRed,
    background = AppBackground,
    surface = CardBackground,
    onBackground = Ink,
    onSurface = Ink,
    outline = Color(0xFFB6A999),
)

@Composable
fun HolodOSTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HolodColors,
        typography = MaterialTheme.typography,
        shapes = androidx.compose.material3.Shapes(
            small = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(9f)),
            medium = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(13f)),
            large = androidx.compose.foundation.shape.RoundedCornerShape(androidx.compose.ui.unit.Dp(16f))
        ),
        content = { androidx.compose.material3.Surface(
            modifier = androidx.compose.ui.Modifier.fillMaxSize(), color = AppBackground, content = content
        ) },
    )
}

