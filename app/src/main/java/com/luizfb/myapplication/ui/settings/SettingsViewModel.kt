package com.luizfb.myapplication.ui.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luizfb.myapplication.backup.BackupMonitor
import com.luizfb.myapplication.backup.BackupPreferences
import com.luizfb.myapplication.backup.BackupScheduler
import com.luizfb.myapplication.backup.BackupSettings
import com.luizfb.myapplication.backup.BackupState
import com.luizfb.myapplication.data.GaugeScale
import com.luizfb.myapplication.data.ServerPreferences
import com.luizfb.myapplication.data.SpeedUnit
import com.luizfb.myapplication.data.ThemeMode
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
    val apiToken: String = "",
    val serverStatus: ServerStatus = ServerStatus.Idle,
    val backup: BackupSettings = BackupSettings(),
    /** Status ao vivo do backup (enviando, esperando, última verificação, acesso às fotos). */
    val backupState: BackupState = BackupState(),
    /** O usuário recusou o acesso às fotos ao tentar ligar o backup. */
    val backupPermissionDenied: Boolean = false,
)

class SettingsViewModel(
    private val userPreferences: UserPreferencesRepository,
    private val serverPreferences: ServerPreferences,
    private val backupPreferences: BackupPreferences,
    private val backupScheduler: BackupScheduler,
    private val backupMonitor: BackupMonitor,
) : ViewModel() {

    private val language = MutableStateFlow(AppLanguageManager.current())
    private val serverUrl = MutableStateFlow("")
    private val apiToken = MutableStateFlow("")
    private val serverStatus = MutableStateFlow<ServerStatus>(ServerStatus.Idle)
    private val backupPermissionDenied = MutableStateFlow(false)

    val uiState: StateFlow<SettingsUiState> = combine(
        userPreferences.settings,
        language,
        combine(serverUrl, apiToken, ::Pair),
        serverStatus,
        combine(backupPreferences.settings, backupMonitor.state, backupPermissionDenied, ::Triple),
    ) { settings, language, (url, token), status, (backup, backupState, denied) ->
        SettingsUiState(settings, language, url, token, status, backup, backupState, denied)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    init {
        viewModelScope.launch {
            val saved = serverPreferences.serverUrlFlow.first()
            if (serverUrl.value.isBlank()) serverUrl.value = saved
        }
        viewModelScope.launch {
            val savedToken = serverPreferences.apiTokenFlow.first()
            if (apiToken.value.isBlank()) apiToken.value = savedToken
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

    fun setThemeMode(mode: ThemeMode) {
        viewModelScope.launch { userPreferences.setThemeMode(mode) }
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

    fun onApiTokenChange(value: String) {
        // Tokens não têm espaços nem quebras de linha (ajuda ao colar).
        apiToken.value = value.filterNot(Char::isWhitespace).take(MAX_TOKEN_LENGTH)
        serverStatus.value = ServerStatus.Idle
    }

    fun testServer() {
        if (serverStatus.value == ServerStatus.Testing) return
        val url = serverUrl.value
        val token = apiToken.value
        viewModelScope.launch {
            serverStatus.value = ServerStatus.Testing
            val result = MurusApiClient.testConnection(url, token)
            serverStatus.value = ServerStatus.Done(result)
            // Servidor alcançado e token aceito: guarda os dois. Com o disco
            // indisponível a configuração continua correta, então também salva.
            if (result is ConnectionResult.Success || result == ConnectionResult.StorageUnavailable) {
                MurusApiClient.normalize(url)?.let { serverPreferences.saveServerUrl(it) }
                serverPreferences.saveApiToken(token)
            }
        }
    }

    /** Liga/desliga o backup. Ao ligar, a tela já deve ter obtido a permissão de mídia. */
    fun setBackupEnabled(enabled: Boolean) {
        backupPermissionDenied.value = false
        viewModelScope.launch {
            backupPreferences.setEnabled(enabled)
            if (enabled) backupScheduler.schedule(backupPreferences.current().wifiOnly) else backupScheduler.cancel()
        }
    }

    fun onBackupPermissionDenied() {
        backupPermissionDenied.value = true
    }

    fun setBackupWifiOnly(value: Boolean) {
        viewModelScope.launch {
            backupPreferences.setWifiOnly(value)
            // Reagenda para a nova regra de rede valer já.
            if (backupPreferences.current().enabled) backupScheduler.schedule(value)
        }
    }

    fun setBackupIncludeExisting(value: Boolean) {
        viewModelScope.launch { backupPreferences.setIncludeExisting(value) }
    }

    fun backupNow() {
        viewModelScope.launch {
            val backup = backupPreferences.current()
            if (backup.enabled) backupScheduler.runNow(backup.wifiOnly)
        }
    }

    private companion object {
        const val MAX_URL_LENGTH = 256
        const val MAX_TOKEN_LENGTH = 512
    }
}
