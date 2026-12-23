package com.example.silence.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColorScheme = lightColorScheme(
    primary = Leaf,
    onPrimary = Color.White,
    primaryContainer = Sage,
    onPrimaryContainer = LeafDark,
    secondary = MutedInk,
    onSecondary = Color.White,
    background = Cream,
    onBackground = Ink,
    surface = CreamLight,
    onSurface = Ink,
    surfaceVariant = WarmGray,
    onSurfaceVariant = MutedInk,
    outline = Color(0xFF89907F),
    error = ErrorRed
)

@Composable
fun SilenceTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = LightColorScheme,
        typography = Typography,
        content = content
    )
}
