package com.luizfb.myapplication.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.MultipartBody
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import org.json.JSONObject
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
    /** O servidor respondeu, mas recusou o token (ausente ou errado). */
    data object Unauthorized : ConnectionResult
    /** Servidor e token ok, mas o disco de mídias está indisponível (health "degraded"). */
    data object StorageUnavailable : ConnectionResult
    data class HttpError(val httpCode: Int) : ConnectionResult
    data object Unreachable : ConnectionResult
}

/** Resultado de [MurusApiClient.listMedia]. */
sealed interface MediaListResult {
    data class Success(val page: MediaPage) : MediaListResult
    data class Failure(val reason: ConnectionResult) : MediaListResult
    /** O servidor respondeu 200, mas num formato que o app não entende. */
    data object MalformedResponse : MediaListResult
}

/** Resultado de [MurusApiClient.deleteMedia]. */
sealed interface DeleteResult {
    data object Success : DeleteResult
    data class Failure(val reason: ConnectionResult) : DeleteResult
}

/**
 * Cliente HTTP do backend MURUS (NestJS 0.2.0+).
 *
 * Todas as rotas, exceto GET /health, exigem `Authorization: Bearer <token>`.
 * A comunicação ocorre dentro da rede privada (Tailscale), por isso os
 * timeouts são curtos: uma resposta lenta já indica servidor inacessível.
 */
object MurusApiClient {

    private val client: OkHttpClient by lazy {
        HttpClients.base.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(8, TimeUnit.SECONDS)
            // O Node fecha conexões ociosas após 5 s (keepAliveTimeout). Sem
            // isto, a próxima chamada reaproveitaria uma conexão já fechada e
            // falharia como "servidor inacessível". O OkHttp só repete em
            // falhas de conexão (antes de receber resposta), nunca após um erro HTTP.
            .retryOnConnectionFailure(true)
            .build()
    }

    /**
     * Cliente para baixar arquivos de mídia (fotos e vídeos), com tempo de
     * leitura maior que o das chamadas de API. Usado pelo carregador de imagens.
     */
    val mediaClient: OkHttpClient by lazy {
        HttpClients.base.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
    }

    /** Remove espaços e barras finais; retorna `null` se não for uma URL http(s) válida. */
    fun normalize(baseUrl: String): String? {
        val trimmed = baseUrl.trim().trimEnd('/')
        val url = trimmed.toHttpUrlOrNull() ?: return null
        return if (url.scheme == "http" || url.scheme == "https") trimmed else null
    }

    /**
     * Cria uma requisição autenticada para uma rota do servidor. Use também
     * para baixar arquivos: `authorizedRequest(base, item.url, token)`.
     */
    fun authorizedRequest(normalizedBaseUrl: String, path: String, token: String): Request =
        Request.Builder()
            .url(normalizedBaseUrl + path)
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer ${token.trim()}") }
            .get()
            .build()

    /**
     * Testa servidor e token:
     * 1. GET /health (público): o servidor está no ar e o disco montado?
     * 2. GET /media/list?limit=1 com o token: o token é aceito?
     *
     * @param baseUrl endereço completo do servidor, ex.: "http://100.64.10.5:3000"
     */
    suspend fun testConnection(baseUrl: String, token: String): ConnectionResult =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) return@withContext ConnectionResult.EmptyAddress
            val base = normalize(baseUrl) ?: return@withContext ConnectionResult.InvalidAddress

            try {
                val storageOk = client.newCall(Request.Builder().url("$base/health").get().build())
                    .execute()
                    .use { response ->
                        if (!response.isSuccessful) {
                            return@withContext ConnectionResult.HttpError(response.code)
                        }
                        readStorageOk(response)
                    }

                client.newCall(authorizedRequest(base, "/media/list?limit=1", token))
                    .execute()
                    .use { response ->
                        when {
                            response.code == 401 -> ConnectionResult.Unauthorized
                            !response.isSuccessful -> ConnectionResult.HttpError(response.code)
                            !storageOk -> ConnectionResult.StorageUnavailable
                            else -> ConnectionResult.Success(response.code)
                        }
                    }
            } catch (_: IOException) {
                ConnectionResult.Unreachable
            }
        }

    /**
     * Lista as mídias, mais recentes primeiro (GET /media/list).
     *
     * @param limit itens por página (o servidor aceita até 500)
     * @param type filtra por tipo; `null` traz imagens e vídeos
     */
    suspend fun listMedia(
        baseUrl: String,
        token: String,
        limit: Int = DEFAULT_PAGE_SIZE,
        offset: Int = 0,
        type: MediaType? = null,
    ): MediaListResult = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext MediaListResult.Failure(ConnectionResult.EmptyAddress)
        val base = normalize(baseUrl)
            ?: return@withContext MediaListResult.Failure(ConnectionResult.InvalidAddress)

        val query = buildString {
            append("/media/list?limit=").append(limit.coerceIn(1, MAX_PAGE_SIZE))
            append("&offset=").append(offset.coerceAtLeast(0))
            if (type != null) append("&type=").append(type.apiValue)
        }

        try {
            client.newCall(authorizedRequest(base, query, token)).execute().use { response ->
                when {
                    response.code == 401 -> MediaListResult.Failure(ConnectionResult.Unauthorized)
                    response.code == 503 -> MediaListResult.Failure(ConnectionResult.StorageUnavailable)
                    !response.isSuccessful -> MediaListResult.Failure(ConnectionResult.HttpError(response.code))
                    else -> try {
                        MediaListResult.Success(MediaJson.parsePage(response.body.string()))
                    } catch (_: MalformedMediaResponse) {
                        MediaListResult.MalformedResponse
                    }
                }
            }
        } catch (_: IOException) {
            MediaListResult.Failure(ConnectionResult.Unreachable)
        }
    }

    /**
     * Apaga uma mídia do servidor, de forma definitiva (DELETE /media/file/ANO/MES/arquivo).
     *
     * @param mediaPath o `url` do item da listagem, ex.: "/media/file/2026/12/<uuid>.jpg"
     */
    suspend fun deleteMedia(baseUrl: String, token: String, mediaPath: String): DeleteResult =
        withContext(Dispatchers.IO) {
            if (baseUrl.isBlank()) return@withContext DeleteResult.Failure(ConnectionResult.EmptyAddress)
            val base = normalize(baseUrl)
                ?: return@withContext DeleteResult.Failure(ConnectionResult.InvalidAddress)
            // Só rotas de arquivo de mídia: nunca monta um DELETE para outro caminho do servidor.
            if (!mediaPath.startsWith(MEDIA_FILE_PREFIX) || ".." in mediaPath) {
                return@withContext DeleteResult.Failure(ConnectionResult.HttpError(400))
            }

            val request = authorizedRequest(base, mediaPath, token).newBuilder().delete().build()
            try {
                client.newCall(request).execute().use { response ->
                    when {
                        // 404: já não existe, que é o resultado que o usuário queria.
                        response.isSuccessful || response.code == 404 -> DeleteResult.Success
                        response.code == 401 -> DeleteResult.Failure(ConnectionResult.Unauthorized)
                        response.code == 503 -> DeleteResult.Failure(ConnectionResult.StorageUnavailable)
                        else -> DeleteResult.Failure(ConnectionResult.HttpError(response.code))
                    }
                }
            } catch (_: IOException) {
                DeleteResult.Failure(ConnectionResult.Unreachable)
            }
        }

    /**
     * Envia um arquivo (POST /media/upload, multipart, campo `file`).
     *
     * O conteúdo é lido por [openStream] em streaming (nada fica inteiro na RAM)
     * e não há nova tentativa automática: repetir um upload parcial duplicaria
     * o arquivo no servidor.
     *
     * @param fileName nome com extensão aceita (veja [UploadRules.uploadFileName])
     * @param length tamanho em bytes, ou -1 se desconhecido
     * @param onProgress bytes enviados até agora (chamado fora da thread principal)
     */
    suspend fun uploadMedia(
        baseUrl: String,
        token: String,
        fileName: String,
        mimeType: String,
        length: Long,
        openStream: () -> java.io.InputStream?,
        onProgress: (Long) -> Unit = {},
    ): UploadResult = withContext(Dispatchers.IO) {
        if (baseUrl.isBlank()) return@withContext UploadResult.Failure(UploadFailure.InvalidAddress)
        val base = normalize(baseUrl)
            ?: return@withContext UploadResult.Failure(UploadFailure.InvalidAddress)

        val body = StreamingRequestBody(mimeType, length, openStream, onProgress)
        val multipart = MultipartBody.Builder()
            .setType(MultipartBody.FORM)
            .addFormDataPart("file", fileName, body)
            .build()
        val request = Request.Builder()
            .url("$base/media/upload")
            .apply { if (token.isNotBlank()) header("Authorization", "Bearer ${token.trim()}") }
            .post(multipart)
            .build()

        try {
            uploadClient.newCall(request).execute().use { response ->
                if (response.isSuccessful) UploadResult.Success
                else UploadResult.Failure(UploadRules.failureForHttp(response.code))
            }
        } catch (_: UnreadableSourceException) {
            UploadResult.Failure(UploadFailure.Unreadable)
        } catch (_: IOException) {
            UploadResult.Failure(UploadFailure.Unreachable)
        }
    }

    /** Cliente de upload: o servidor só responde depois de gravar e validar o arquivo inteiro. */
    private val uploadClient: OkHttpClient by lazy {
        HttpClients.base.newBuilder()
            .connectTimeout(5, TimeUnit.SECONDS)
            .writeTimeout(60, TimeUnit.SECONDS)
            .readTimeout(120, TimeUnit.SECONDS)
            .retryOnConnectionFailure(false)
            .build()
    }

    /** Lê `{"storage":"ok"}` do /health; na dúvida, considera o disco disponível. */
    private fun readStorageOk(response: Response): Boolean = runCatching {
        JSONObject(response.body.string()).optString("storage", "ok") == "ok"
    }.getOrDefault(true)

    private const val MEDIA_FILE_PREFIX = "/media/file/"

    const val DEFAULT_PAGE_SIZE = 100
    const val MAX_PAGE_SIZE = 500
}
