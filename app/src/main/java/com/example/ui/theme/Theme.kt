package com.example.ui.theme

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

object ThemeConfig {
    var isDarkTheme by mutableStateOf(true)
    val accentAmber: Color
        get() = if (isDarkTheme) AetherAmberDark else AetherAmberLight
}

private val DarkColorScheme = darkColorScheme(
    primary = TealDarkPrimary,
    onPrimary = TealDarkOnPrimary,
    primaryContainer = TealDarkPrimaryContainer,
    onPrimaryContainer = TealDarkOnPrimaryContainer,
    secondary = SlateDarkSecondary,
    onSecondary = SlateDarkOnSecondary,
    secondaryContainer = SlateDarkSecondaryContainer,
    onSecondaryContainer = SlateDarkOnSecondaryContainer,
    background = SlateDarkBackground,
    onBackground = SlateDarkOnBackground,
    surface = SlateDarkSurface,
    onSurface = SlateDarkOnSurface,
    surfaceVariant = SlateDarkSurfaceVariant,
    onSurfaceVariant = SlateDarkOnSurfaceVariant,
    surfaceContainerHigh = SlateDarkSurfaceHigh,
    outline = SlateDarkOutline,
    outlineVariant = SlateDarkOutlineVariant,
    error = SlateDarkError,
    onError = SlateDarkOnError,
    errorContainer = SlateDarkErrorContainer,
    onErrorContainer = SlateDarkOnErrorContainer
)

private val LightColorScheme = lightColorScheme(
    primary = TealLightPrimary,
    onPrimary = TealLightOnPrimary,
    primaryContainer = TealLightPrimaryContainer,
    onPrimaryContainer = TealLightOnPrimaryContainer,
    secondary = PaperLightSecondary,
    onSecondary = PaperLightOnSecondary,
    secondaryContainer = PaperLightSecondaryContainer,
    onSecondaryContainer = PaperLightOnSecondaryContainer,
    background = PaperLightBackground,
    onBackground = PaperLightOnBackground,
    surface = PaperLightSurface,
    onSurface = PaperLightOnSurface,
    surfaceVariant = PaperLightSurfaceVariant,
    onSurfaceVariant = PaperLightOnSurfaceVariant,
    surfaceContainerHigh = PaperLightSurfaceHigh,
    outline = PaperLightOutline,
    outlineVariant = PaperLightOutlineVariant,
    error = PaperLightError,
    onError = PaperLightOnError,
    errorContainer = PaperLightErrorContainer,
    onErrorContainer = PaperLightOnErrorContainer
)

fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}

@Composable
fun AetherTheme(
    darkTheme: Boolean = ThemeConfig.isDarkTheme,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkColorScheme else LightColorScheme
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            val controller = WindowCompat.getInsetsController(window, view)
            controller.isAppearanceLightStatusBars = !darkTheme
            controller.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    MaterialTheme(
        colorScheme = colorScheme,
        typography = Typography,
        content = content
    )
}
