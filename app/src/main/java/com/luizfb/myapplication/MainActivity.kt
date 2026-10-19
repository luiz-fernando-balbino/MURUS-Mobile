package com.luizfb.myapplication

import android.graphics.Color
import android.os.Bundle
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import com.luizfb.myapplication.ui.navigation.MurusApp
import com.luizfb.myapplication.ui.theme.MurusTheme

/**
 * Herda de [AppCompatActivity] para que a troca de idioma por app
 * (AppCompatDelegate.setApplicationLocales) funcione também abaixo do Android 13.
 */
class MainActivity : AppCompatActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        setContent {
            MurusTheme {
                MurusApp()
            }
        }
    }
}
