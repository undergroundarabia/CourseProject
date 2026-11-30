package ru.holodos.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val LeafGreen = Color(0xFF58CC02)
val LeafDark = Color(0xFF3F9B00)
val SkyBlue = Color(0xFF1CB0F6)
val WarningOrange = Color(0xFFFF9600)
val DangerRed = Color(0xFFFF4B4B)
val Ink = Color(0xFF2B2F33)
val MutedInk = Color(0xFF6F7780)
val AppBackground = Color(0xFFF7FAF5)
val CardBackground = Color(0xFFFFFFFF)
val SoftGreen = Color(0xFFEAF8DF)

private val HolodColors = lightColorScheme(
    primary = LeafGreen,
    onPrimary = Color.White,
    primaryContainer = SoftGreen,
    onPrimaryContainer = LeafDark,
    secondary = SkyBlue,
    tertiary = WarningOrange,
    error = DangerRed,
    background = AppBackground,
    surface = CardBackground,
    onBackground = Ink,
    onSurface = Ink,
    outline = Color(0xFFD8DEE3),
)

@Composable
fun HolodOSTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = HolodColors,
        typography = MaterialTheme.typography,
        content = content,
    )
}

