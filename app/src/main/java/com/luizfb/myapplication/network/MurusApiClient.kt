package com.luizfb.myapplication.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** Resultado de uma tentativa de comunicação com o servidor MURUS. */
sealed class ConnectionResult {
    data class Success(val message: String) : ConnectionResult()
    data class Failure(val message: String) : ConnectionResult()
}

/**
 * Cliente HTTP minimalista para o backend MURUS (NestJS).
 *
 * Nesta versão inicial o único objetivo é validar que o dispositivo
 * consegue alcançar a API através do túnel Tailscale, chamando a rota
 * de listagem de mídia (GET /media/list). O parsing completo do payload
 * fica para uma próxima etapa, quando a tela de galeria for implementada.
 *
 * Timeouts curtos fazem sentido aqui: a comunicação ocorre dentro de uma
 * rede privada (Tailscale), não pela internet pública, então uma resposta
 * lenta já é um bom indício de que o servidor está inacessível.
 */
object MurusApiClient {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(8, TimeUnit.SECONDS)
        .build()

    /**
     * Testa a conexão com o servidor chamando GET {baseUrl}/media/list.
     *
     * @param baseUrl endereço completo do servidor, ex.: "http://100.64.10.5:3000"
     */
    suspend fun testConnection(baseUrl: String): ConnectionResult = withContext(Dispatchers.IO) {
        val normalizedUrl = baseUrl.trim().trimEnd('/')
        if (normalizedUrl.isEmpty()) {
            return@withContext ConnectionResult.Failure("Informe o endereço do servidor.")
        }

        val request = try {
            Request.Builder()
                .url("$normalizedUrl/media/list")
                .get()
                .build()
        } catch (e: IllegalArgumentException) {
            return@withContext ConnectionResult.Failure("Endereço inválido: ${e.message}")
        }

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    ConnectionResult.Success("Conectado ao MURUS (HTTP ${response.code}).")
                } else {
                    ConnectionResult.Failure("Servidor respondeu com erro HTTP ${response.code}.")
                }
            }
        } catch (e: IOException) {
            ConnectionResult.Failure(
                "Não foi possível alcançar o servidor. Verifique se o Tailscale " +
                    "está ativo neste dispositivo e no servidor, e se o endereço " +
                    "está correto. (${e.javaClass.simpleName})"
            )
        }
    }
}
