package com.luizfb.myapplication

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.collectAsState
import com.luizfb.myapplication.data.ThemeMode
import com.luizfb.myapplication.ui.navigation.MurusApp
import com.luizfb.myapplication.ui.theme.MurusTheme
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking

/**
 * Herda de [AppCompatActivity] para que a troca de idioma por app
 * (AppCompatDelegate.setApplicationLocales) funcione também abaixo do Android 13.
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val themeFlow = appContainer.userPreferences.settings.map { it.themeMode }
        // Leitura única e rápida do DataStore para abrir já no tema certo (sem piscar).
        val initialMode = runBlocking { themeFlow.first() }
        setContent {
            val mode by themeFlow.collectAsState(initial = initialMode)
            val dark = mode.isDark(isSystemInDarkTheme())

            // Ícones da status bar e da barra de gestos acompanham o tema.
            DisposableEffect(dark) {
                val style = if (dark) {
                    SystemBarStyle.dark(Color.TRANSPARENT)
                } else {
                    SystemBarStyle.light(Color.TRANSPARENT, Color.TRANSPARENT)
                }
                enableEdgeToEdge(statusBarStyle = style, navigationBarStyle = style)
                onDispose {}
            }

            MurusTheme(darkTheme = dark) {
                MurusApp()
            }
        }
    }
}
