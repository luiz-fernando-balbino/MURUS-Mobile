package com.luizfb.myapplication.ui.connection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luizfb.myapplication.data.ServerPreferences
import com.luizfb.myapplication.network.ConnectionResult
import com.luizfb.myapplication.network.MurusApiClient
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Estado da tentativa de conexão exibido na tela. */
sealed class ConnectionStatus {
    data object Idle : ConnectionStatus()
    data object Testing : ConnectionStatus()
    data class Connected(val message: String) : ConnectionStatus()
    data class Error(val message: String) : ConnectionStatus()
}

class ConnectionViewModel(
    private val serverPreferences: ServerPreferences
) : ViewModel() {

    private val _serverUrl = MutableStateFlow("")
    val serverUrl: StateFlow<String> = _serverUrl.asStateFlow()

    private val _status = MutableStateFlow<ConnectionStatus>(ConnectionStatus.Idle)
    val status: StateFlow<ConnectionStatus> = _status.asStateFlow()

    init {
        viewModelScope.launch {
            serverPreferences.serverUrlFlow.collect { saved ->
                if (saved.isNotBlank() && _serverUrl.value.isBlank()) {
                    _serverUrl.value = saved
                }
            }
        }
    }

    fun onServerUrlChange(newValue: String) {
        _serverUrl.value = newValue
        // Qualquer edição invalida o resultado do teste anterior.
        if (_status.value !is ConnectionStatus.Idle) {
            _status.value = ConnectionStatus.Idle
        }
    }

    fun testConnection() {
        val url = _serverUrl.value
        viewModelScope.launch {
            _status.value = ConnectionStatus.Testing
            when (val result = MurusApiClient.testConnection(url)) {
                is ConnectionResult.Success -> {
                    _status.value = ConnectionStatus.Connected(result.message)
                    serverPreferences.saveServerUrl(url.trim().trimEnd('/'))
                }
                is ConnectionResult.Failure -> {
                    _status.value = ConnectionStatus.Error(result.message)
                }
            }
        }
    }
}
