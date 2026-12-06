package com.luizfb.myapplication.gallery

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.luizfb.myapplication.network.MurusApiClient
import com.luizfb.myapplication.network.UploadFailure
import com.luizfb.myapplication.network.UploadResult
import com.luizfb.myapplication.network.UploadRules

/** Envia um arquivo escolhido pelo usuário. Interface para permitir testes sem rede nem Android. */
interface MediaUploader {
    /**
     * @param uri identificador do arquivo (um `content://` do seletor de fotos)
     * @param onProgress fração enviada, de 0f a 1f (ou -1f se o tamanho é desconhecido)
     */
    suspend fun upload(config: ServerConfig, uri: String, onProgress: (Float) -> Unit): UploadResult
}

class RemoteMediaUploader(context: Context) : MediaUploader {
    private val resolver = context.applicationContext.contentResolver

    override suspend fun upload(config: ServerConfig, uri: String, onProgress: (Float) -> Unit): UploadResult {
        val parsed = Uri.parse(uri)
        val mimeType = runCatching { resolver.getType(parsed) }.getOrNull()
        val (displayName, size) = queryNameAndSize(parsed)

        // Formato não suportado: nem abre a rede.
        val fileName = UploadRules.uploadFileName(displayName, mimeType)
            ?: return UploadResult.Failure(UploadFailure.UnsupportedFormat)

        return MurusApiClient.uploadMedia(
            baseUrl = config.baseUrl,
            token = config.token,
            fileName = fileName,
            mimeType = UploadRules.contentType(mimeType),
            length = size,
            openStream = { resolver.openInputStream(parsed) },
            onProgress = { sent -> onProgress(if (size > 0) (sent.toFloat() / size).coerceIn(0f, 1f) else -1f) },
        )
    }

    private fun queryNameAndSize(uri: Uri): Pair<String?, Long> = runCatching {
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)
            ?.use { cursor ->
                if (!cursor.moveToFirst()) return@use null to -1L
                val name = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME).takeIf { it >= 0 }
                    ?.let(cursor::getString)
                val size = cursor.getColumnIndex(OpenableColumns.SIZE).takeIf { it >= 0 && !cursor.isNull(it) }
                    ?.let(cursor::getLong) ?: -1L
                name to size
            }
    }.getOrNull() ?: (null to -1L)
}
