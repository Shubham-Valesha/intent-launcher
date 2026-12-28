package com.intentlauncher.app.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/**
 * Intent Launcher ships dark-only in 0.1: a distraction-free surface should look
 * identical every time the phone unlocks. Dynamic colour is intentionally off.
 */
private val IntentDarkColors = darkColorScheme(
    primary = Accent,
    onPrimary = AccentInk,
    primaryContainer = Accent,
    onPrimaryContainer = AccentInk,
    secondary = Mist,
    onSecondary = Ink,
    background = Ink,
    onBackground = Mist,
    surface = InkSurface,
    onSurface = Mist,
    surfaceVariant = InkSurfaceVariant,
    onSurfaceVariant = Ash,
    outline = Stroke,
    outlineVariant = Stroke,
    error = Alert,
    onError = InkDeep,
)

@Composable
fun IntentLauncherTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = IntentDarkColors,
        typography = IntentTypography,
        content = {
            CompositionLocalProvider(LocalContentColor provides IntentDarkColors.onBackground) { content() }
        },
    )
}
