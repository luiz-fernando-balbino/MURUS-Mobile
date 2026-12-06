package com.luizfb.myapplication.network

import okhttp3.MediaType.Companion.toMediaTypeOrNull
import okhttp3.RequestBody
import okio.BufferedSink
import okio.source
import java.io.IOException
import java.io.InputStream

/** O arquivo escolhido não pôde ser aberto (apagado, sem permissão…). */
internal class UnreadableSourceException : IOException("Arquivo ilegível")

/**
 * Corpo de requisição que lê o arquivo em blocos e informa o progresso.
 * Uso único: o stream é aberto uma vez por envio.
 */
internal class StreamingRequestBody(
    private val mimeType: String,
    private val length: Long,
    private val openStream: () -> InputStream?,
    private val onProgress: (Long) -> Unit,
) : RequestBody() {

    override fun contentType() = mimeType.toMediaTypeOrNull()

    override fun contentLength(): Long = length

    override fun isOneShot(): Boolean = true

    override fun writeTo(sink: BufferedSink) {
        val stream = try {
            openStream()
        } catch (_: Exception) {
            null
        } ?: throw UnreadableSourceException()

        stream.source().use { source ->
            var sent = 0L
            var lastReport = 0L
            while (true) {
                val read = source.read(sink.buffer, SEGMENT_BYTES)
                if (read == -1L) break
                sink.emitCompleteSegments()
                sent += read
                // Evita inundar a UI: informa a cada ~256 KiB.
                if (sent - lastReport >= REPORT_STEP_BYTES) {
                    lastReport = sent
                    onProgress(sent)
                }
            }
            onProgress(sent)
        }
    }

    private companion object {
        const val SEGMENT_BYTES = 8_192L
        const val REPORT_STEP_BYTES = 256L * 1024
    }
}
