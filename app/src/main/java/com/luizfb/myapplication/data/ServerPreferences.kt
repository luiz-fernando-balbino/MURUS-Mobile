package com.luizfb.myapplication.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * DataStore de preferências do app MURUS.
 *
 * Guarda apenas o endereço do servidor doméstico (host:porta alcançado via
 * rede Tailscale). Nenhum dado sensível de autenticação é armazenado aqui
 * nesta versão inicial.
 */
private val Context.dataStore by preferencesDataStore(name = "murus_settings")

class ServerPreferences(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
    }

    /** Emite o endereço salvo do servidor (ex.: "http://100.64.10.5:3000"). */
    val serverUrlFlow: Flow<String> = context.dataStore.data.map { prefs ->
        prefs[Keys.SERVER_URL] ?: ""
    }

    suspend fun saveServerUrl(url: String) {
        context.dataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = url
        }
    }
}
