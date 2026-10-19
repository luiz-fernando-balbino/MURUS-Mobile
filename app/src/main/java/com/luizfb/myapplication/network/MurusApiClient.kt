package com.luizfb.myapplication.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Resultado de uma tentativa de comunicação com o servidor MURUS.
 *
 * Não carrega texto: a UI traduz cada caso para o idioma atual.
 */
sealed interface ConnectionResult {
    data class Success(val httpCode: Int) : ConnectionResult
    data object EmptyAddress : ConnectionResult
    data object InvalidAddress : ConnectionResult
    data class HttpError(val httpCode: Int) : ConnectionResult
    data object Unreachable : ConnectionResult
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

    private val client: OkHttpClient by lazy {
        HttpClients.base.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            .build()
    }

    /** Remove espaços e barras finais; retorna `null` se não for uma URL http(s) válida. */
    fun normalize(baseUrl: String): String? {
        val trimmed = baseUrl.trim().trimEnd('/')
        val url = trimmed.toHttpUrlOrNull() ?: return null
        return if (url.scheme == "http" || url.scheme == "https") trimmed else null
    }

    /**
     * Testa a conexão com o servidor chamando GET {baseUrl}/media/list.
     *
     * @param baseUrl endereço completo do servidor, ex.: "http://100.64.10.5:3000"
     */
    suspend fun testConnection(baseUrl: String): ConnectionResult = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext ConnectionResult.EmptyAddress
        val normalizedUrl = normalize(baseUrl) ?: return@withContext ConnectionResult.InvalidAddress

        val request = Request.Builder()
            .url("$normalizedUrl/media/list")
            .get()
            .build()

        try {
            client.newCall(request).execute().use { response ->
                if (response.isSuccessful) {
                    ConnectionResult.Success(response.code)
                } else {
                    ConnectionResult.HttpError(response.code)
                }
            }
        } catch (_: IOException) {
            ConnectionResult.Unreachable
        }
    }
}
