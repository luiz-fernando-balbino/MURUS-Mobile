package com.luizfb.myapplication

import android.app.Application
import android.content.Context
import com.luizfb.myapplication.data.ServerPreferences
import com.luizfb.myapplication.data.UserPreferencesRepository
import com.luizfb.myapplication.network.NetworkMonitor
import com.luizfb.myapplication.speedtest.CloudflareSpeedTestEngine
import com.luizfb.myapplication.speedtest.SpeedTestEngine

/**
 * Injeção de dependências manual: um único lugar cria as dependências
 * compartilhadas. Se o app crescer, dá para migrar para Hilt/Koin sem
 * alterar ViewModels, que já recebem tudo pelo construtor.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val userPreferences by lazy { UserPreferencesRepository(appContext) }
    val serverPreferences by lazy { ServerPreferences(appContext) }
    val networkMonitor by lazy { NetworkMonitor(appContext) }
    val speedTestEngine: SpeedTestEngine by lazy { CloudflareSpeedTestEngine() }
}

class MurusApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as MurusApplication).container
