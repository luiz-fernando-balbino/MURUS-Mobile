package com.luizfb.myapplication.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luizfb.myapplication.data.GaugeScale
import com.luizfb.myapplication.data.ServerPreferences
import com.luizfb.myapplication.data.SpeedUnit
import com.luizfb.myapplication.data.UserPreferencesRepository
import com.luizfb.myapplication.data.UserSettings
import com.luizfb.myapplication.locale.AppLanguage
import com.luizfb.myapplication.locale.AppLanguageManager
import com.luizfb.myapplication.network.ConnectionResult
import com.luizfb.myapplication.network.MurusApiClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** Estado da verificação do servidor MURUS (Tailscale). */
sealed interface ServerStatus {
    data object Idle : ServerStatus
    data object Testing : ServerStatus
    data class Done(val result: ConnectionResult) : ServerStatus
}

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val language: AppLanguage = AppLanguage.SYSTEM,
    val serverUrl: String = "",
    val serverStatus: ServerStatus = ServerStatus.Idle,
)

class SettingsViewModel(
    private val userPreferences: UserPreferencesRepository,
    private val serverPreferences: ServerPreferences,
) : ViewModel() {

    private val language = MutableStateFlow(AppLanguageManager.current())
    private val serverUrl = MutableStateFlow("")
    private val serverStatus = MutableStateFlow<ServerStatus>(ServerStatus.Idle)

    val uiState: StateFlow<SettingsUiState> = combine(
        userPreferences.settings,
        language,
        serverUrl,
        serverStatus,
    ) { settings, language, url, status ->
        SettingsUiState(settings, language, url, status)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        viewModelScope.launch {
            val saved = serverPreferences.serverUrlFlow.first()
            if (serverUrl.value.isBlank()) serverUrl.value = saved
        }
    }

    fun setLanguage(value: AppLanguage) {
        if (value == language.value) return
        language.value = value
        AppLanguageManager.apply(value)
    }

    fun setSpeedUnit(unit: SpeedUnit) {
        viewModelScope.launch { userPreferences.setSpeedUnit(unit) }
    }

    fun setGaugeScale(scale: GaugeScale) {
        viewModelScope.launch { userPreferences.setGaugeScale(scale) }
    }

    fun onServerUrlChange(value: String) {
        // Limite defensivo: um endereço host:porta nunca precisa disso tudo.
        serverUrl.value = value.take(MAX_URL_LENGTH)
        // Qualquer edição invalida o resultado do teste anterior.
        serverStatus.value = ServerStatus.Idle
    }

    fun testServer() {
        if (serverStatus.value == ServerStatus.Testing) return
        val url = serverUrl.value
        viewModelScope.launch {
            serverStatus.value = ServerStatus.Testing
            val result = MurusApiClient.testConnection(url)
            serverStatus.value = ServerStatus.Done(result)
            if (result is ConnectionResult.Success) {
                MurusApiClient.normalize(url)?.let { serverPreferences.saveServerUrl(it) }
            }
        }
    }

    private companion object {
        const val MAX_URL_LENGTH = 256
    }
}
