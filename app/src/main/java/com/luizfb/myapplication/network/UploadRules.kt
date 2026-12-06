package com.luizfb.myapplication.network

/** Por que um arquivo não foi enviado. A UI traduz cada caso. */
sealed interface UploadFailure {
    /** Formato que o servidor não aceita (checado no app, sem gastar rede). */
    data object UnsupportedFormat : UploadFailure
    /** Não foi possível abrir ou ler o arquivo escolhido. */
    data object Unreadable : UploadFailure
    data object InvalidAddress : UploadFailure
    data object Unauthorized : UploadFailure
    data object TooLarge : UploadFailure
    /** O servidor recusou o conteúdo (extensão ou assinatura do arquivo). */
    data object Rejected : UploadFailure
    data object RateLimited : UploadFailure
    data object StorageUnavailable : UploadFailure
    data object Unreachable : UploadFailure
    data class Http(val code: Int) : UploadFailure
}

sealed interface UploadResult {
    data object Success : UploadResult
    data class Failure(val reason: UploadFailure) : UploadResult
}

/**
 * Regras de upload espelhadas do backend (`media.utils.ts`): mesmas extensões
 * aceitas. O servidor continua sendo a autoridade (confere extensão, tipo e
 * assinatura do arquivo); aqui só evitamos enviar o que será recusado.
 */
object UploadRules {

    /** Extensões aceitas pelo servidor (minúsculas, sem ponto). */
    val allowedExtensions: Set<String> = setOf(
        "jpg", "jpeg", "png", "webp", "gif", "heic", "heif",
        "mp4", "m4v", "mov", "webm",
    )

    private val extensionByMime: Map<String, String> = mapOf(
        "image/jpeg" to "jpg",
        "image/png" to "png",
        "image/webp" to "webp",
        "image/gif" to "gif",
        "image/heic" to "heic",
        "image/heif" to "heif",
        "video/mp4" to "mp4",
        "video/x-m4v" to "m4v",
        "video/quicktime" to "mov",
        "video/webm" to "webm",
    )

    /**
     * Nome a enviar no multipart, sempre com extensão aceita, ou `null` se o
     * formato não é suportado. Usa o nome original quando a extensão é válida;
     * senão deduz do tipo MIME. O servidor ignora o nome e gera um UUID, então
     * só a extensão importa; o resto é descartado para não vazar o nome do arquivo.
     */
    fun uploadFileName(displayName: String?, mimeType: String?): String? {
        val fromName = displayName
            ?.substringAfterLast('.', missingDelimiterValue = "")
            ?.lowercase()
            ?.takeIf { it in allowedExtensions }
        val extension = fromName ?: extensionByMime[mimeType?.lowercase()?.substringBefore(';')?.trim()]
            ?: return null
        return "media.$extension"
    }

    /** Content-Type do multipart: o real quando é imagem/vídeo, senão o genérico que o servidor aceita. */
    fun contentType(mimeType: String?): String {
        val mime = mimeType?.lowercase()?.substringBefore(';')?.trim().orEmpty()
        return if (mime.startsWith("image/") || mime.startsWith("video/")) mime else "application/octet-stream"
    }

    /** Traduz o código HTTP de `POST /media/upload` (diferente de 2xx) para o motivo da falha. */
    fun failureForHttp(code: Int): UploadFailure = when (code) {
        401 -> UploadFailure.Unauthorized
        413 -> UploadFailure.TooLarge
        400, 415 -> UploadFailure.Rejected
        429 -> UploadFailure.RateLimited
        503 -> UploadFailure.StorageUnavailable
        else -> UploadFailure.Http(code)
    }
}
