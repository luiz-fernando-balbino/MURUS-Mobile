package com.luizfb.myapplication.ui.theme

import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember

private fun MurusColors.toColorScheme(): ColorScheme =
    if (isDark) {
        darkColorScheme(
            primary = blue,
            onPrimary = onBlue,
            primaryContainer = blueDeep,
            onPrimaryContainer = onBlue,
            secondary = accentText,
            onSecondary = background,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onBackground,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onBackgroundMuted,
            outline = hairlineStrong,
            outlineVariant = hairline,
            error = bad,
            onError = background,
        )
    } else {
        lightColorScheme(
            primary = blue,
            onPrimary = onBlue,
            primaryContainer = blueDeep,
            onPrimaryContainer = onBlue,
            secondary = accentText,
            onSecondary = onBlue,
            background = background,
            onBackground = onBackground,
            surface = surface,
            onSurface = onBackground,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = onBackgroundMuted,
            outline = hairlineStrong,
            outlineVariant = hairline,
            error = bad,
            onError = onBlue,
        )
    }

/**
 * Tema do MURUS. [darkTheme] vem da preferência do usuário (Sistema/Claro/Escuro,
 * já resolvida por [ThemeMode.isDark]); o padrão é o escuro original.
 */
@Composable
fun MurusTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    val colors = if (darkTheme) DarkMurusColors else LightMurusColors
    val scheme = remember(darkTheme) { colors.toColorScheme() }
    CompositionLocalProvider(LocalMurusColors provides colors) {
        MaterialTheme(
            colorScheme = scheme,
            typography = Typography,
            content = content
        )
    }
}
