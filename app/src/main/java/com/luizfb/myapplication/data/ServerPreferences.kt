package com.luizfb.myapplication.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/**
 * Preferências do servidor MURUS.
 *
 * Guarda o endereço do servidor doméstico (host:porta alcançado via rede
 * Tailscale) e o token de acesso da API. O token fica criptografado com uma
 * chave do Android Keystore ([TokenCipher]); no DataStore só existe a cifra.
 */
class ServerPreferences(private val context: Context) {

    private object Keys {
        val SERVER_URL = stringPreferencesKey("server_url")
        val API_TOKEN_ENCRYPTED = stringPreferencesKey("api_token_enc")
    }

    /** Emite o endereço salvo do servidor (ex.: "http://100.64.10.5:3000"). */
    val serverUrlFlow: Flow<String> = context.murusDataStore.data.map { prefs ->
        prefs[Keys.SERVER_URL] ?: ""
    }

    /** Emite o token da API já decifrado, ou "" se não houver (ou não puder ser lido). */
    val apiTokenFlow: Flow<String> = context.murusDataStore.data
        .map { prefs -> prefs[Keys.API_TOKEN_ENCRYPTED]?.let(TokenCipher::decrypt) ?: "" }
        .flowOn(Dispatchers.Default)

    suspend fun saveServerUrl(url: String) {
        context.murusDataStore.edit { prefs ->
            prefs[Keys.SERVER_URL] = url
        }
    }

    /** Salva o token criptografado; um valor em branco apaga o token salvo. */
    suspend fun saveApiToken(token: String) {
        val trimmed = token.trim()
        val encrypted = if (trimmed.isEmpty()) {
            null
        } else {
            withContext(Dispatchers.Default) { TokenCipher.encrypt(trimmed) }
        }
        context.murusDataStore.edit { prefs ->
            if (encrypted == null) {
                prefs.remove(Keys.API_TOKEN_ENCRYPTED)
            } else {
                prefs[Keys.API_TOKEN_ENCRYPTED] = encrypted
            }
        }
    }
}
