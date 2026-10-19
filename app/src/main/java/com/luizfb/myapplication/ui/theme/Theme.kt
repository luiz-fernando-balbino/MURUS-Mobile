package com.luizfb.myapplication.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

/** O MURUS usa sempre o esquema escuro (preto + azul), independente do tema do sistema. */
private val MurusColorScheme = darkColorScheme(
    primary = MurusBlue,
    onPrimary = MurusOnDark,
    primaryContainer = MurusBlueDeep,
    onPrimaryContainer = MurusOnDark,
    secondary = MurusCyan,
    onSecondary = MurusBlack,
    background = MurusBlack,
    onBackground = MurusOnDark,
    surface = MurusNight,
    onSurface = MurusOnDark,
    surfaceVariant = MurusNavy,
    onSurfaceVariant = MurusOnDarkMuted,
    outline = GlassStrokeLight,
    error = StatusBad,
    onError = MurusBlack,
)

@Composable
fun MurusTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = MurusColorScheme,
        typography = Typography,
        content = content
    )
}
