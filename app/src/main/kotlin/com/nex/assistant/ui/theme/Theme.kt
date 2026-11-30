package com.nex.assistant.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val NexColorScheme = darkColorScheme(
    primary = NexCyan,
    onPrimary = NexBlack,
    secondary = NexPurple,
    onSecondary = NexBlack,
    background = NexBlack,
    onBackground = NexOnSurface,
    surface = NexSurface,
    onSurface = NexOnSurface,
    surfaceVariant = NexGraphite,
    onSurfaceVariant = NexOnSurfaceMuted,
    error = NexError,
    onError = NexBlack,
    outline = NexOnSurfaceMuted,
)

@Composable
fun NexTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = NexColorScheme,
        typography = NexTypography,
        content = content,
    )
}
