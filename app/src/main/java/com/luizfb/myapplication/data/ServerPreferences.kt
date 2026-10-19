package com.luizfb.myapplication.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Preferências do servidor MURUS.
 *
 * Guarda apenas o endereço do servidor doméstico (host:porta alcançado via
 * rede Tailscale). Nenhum dado sensível de autenticação é armazenado aqui
 * nesta versão inicial.
 */
class ServerPreferences(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
    }

    /** Emite o endereço salvo do servidor (ex.: "http://100.64.10.5:3000"). */
    val serverUrlFlow: Flow<String> = context.murusDataStore.data.map { prefs ->
        prefs[Keys.SERVER_URL] ?: ""
    }

    suspend fun saveServerUrl(url: String) {
        context.murusDataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = url
        }
    }
}
