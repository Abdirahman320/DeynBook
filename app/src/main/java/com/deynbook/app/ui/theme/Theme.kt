package com.deynbook.app.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

private val LightColors = lightColorScheme(
    primary = Color(0xFF0B5D4E),
    onPrimary = Color.White,
    primaryContainer = Color(0xFFCBEBE1),
    onPrimaryContainer = Color(0xFF06382F),
)

private val DarkColors = darkColorScheme(
    primary = Color(0xFF8FD5C3),
    onPrimary = Color(0xFF00382D),
    primaryContainer = Color(0xFF0B5D4E),
    onPrimaryContainer = Color(0xFFCBEBE1),
)

@Composable
fun DeynBookTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = if (isSystemInDarkTheme()) DarkColors else LightColors,
        content = content,
    )
}
