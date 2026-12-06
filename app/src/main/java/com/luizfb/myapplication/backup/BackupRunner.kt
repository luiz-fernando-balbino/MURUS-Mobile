package com.luizfb.myapplication.backup

import com.luizfb.myapplication.gallery.MediaUploader
import com.luizfb.myapplication.gallery.ServerConfig
import com.luizfb.myapplication.network.UploadFailure
import com.luizfb.myapplication.network.UploadResult

/** Lista as fotos e vídeos do celular em ordem de inclusão. Interface para testar sem Android. */
interface MediaScanner {
    /** Até [limit] candidatos posteriores a [after], do mais antigo para o mais novo. */
    suspend fun nextBatch(after: Watermark, limit: Int): List<BackupCandidate>

    /** Quantos candidatos há depois de [after] (para mostrar "3 de 12"). */
    suspend fun count(after: Watermark): Int
}

/** Onde a marca d'água fica guardada entre execuções. */
interface WatermarkStore {
    suspend fun watermark(): Watermark
    suspend fun saveWatermark(watermark: Watermark)
}

sealed interface BackupOutcome {
    val uploaded: Int
    val skipped: Int

    /** Não há mais nada novo para enviar. */
    data class Completed(override val uploaded: Int, override val skipped: Int) : BackupOutcome

    /**
     * Parou antes do fim. [retry] indica se vale tentar de novo mais tarde
     * (rede fora, servidor ocupado) ou se precisa de ação do usuário (token).
     */
    data class Interrupted(
        override val uploaded: Int,
        override val skipped: Int,
        val issue: BackupIssue,
        val retry: Boolean,
    ) : BackupOutcome
}

/**
 * Envia, um a um e em ordem, o que ainda não foi enviado.
 *
 * - Sucesso: a marca d'água avança e é gravada na hora (um corte de energia
 *   no meio não repete o arquivo).
 * - Problema do arquivo (formato, tamanho, ilegível): é pulado para sempre;
 *   se ficasse parado, travaria todos os seguintes.
 * - Problema geral (rede, token, disco, limite): para sem avançar a marca,
 *   então o mesmo arquivo é tentado de novo na próxima execução.
 */
class BackupRunner(
    private val scanner: MediaScanner,
    private val uploader: MediaUploader,
    private val store: WatermarkStore,
    private val batchSize: Int = BATCH_SIZE,
) {

    /**
     * @param onProgress arquivos já tratados, total previsto e fração do arquivo atual
     *   (-1f se desconhecida). Chamado com `done = 0` logo no início, quando há o que enviar.
     */
    suspend fun run(
        config: ServerConfig,
        onProgress: (done: Int, total: Int, fraction: Float) -> Unit = { _, _, _ -> },
    ): BackupOutcome {
        var watermark = store.watermark()
        var uploaded = 0
        var skipped = 0

        val planned = scanner.count(watermark)
        if (planned == 0) return BackupOutcome.Completed(0, 0)
        // Fotos que chegam durante o envio fazem o total real passar do previsto.
        fun total() = maxOf(planned, uploaded + skipped + 1)

        while (true) {
            val batch = scanner.nextBatch(watermark, batchSize).filter { watermark.isBefore(it) }
            if (batch.isEmpty()) return BackupOutcome.Completed(uploaded, skipped)

            for (candidate in batch) {
                onProgress(uploaded + skipped, total(), 0f)
                val result = uploader.upload(config, candidate.uri) { onProgress(uploaded + skipped, total(), it) }
                when {
                    result is UploadResult.Success -> uploaded++
                    result is UploadResult.Failure && result.reason.isFileProblem -> skipped++
                    result is UploadResult.Failure -> {
                        val (issue, retry) = result.reason.toIssue()
                        return BackupOutcome.Interrupted(uploaded, skipped, issue, retry)
                    }
                }
                watermark = Watermark(candidate.dateAdded, candidate.id)
                store.saveWatermark(watermark)
            }
        }
    }

    companion object {
        const val BATCH_SIZE = 50

        /** Falhas que são do arquivo e não do envio em geral: pular e seguir. */
        val UploadFailure.isFileProblem: Boolean
            get() = when (this) {
                UploadFailure.UnsupportedFormat, UploadFailure.Unreadable,
                UploadFailure.TooLarge, UploadFailure.Rejected -> true
                else -> false
            }

        /** Motivo da parada e se vale tentar de novo sem ação do usuário. */
        fun UploadFailure.toIssue(): Pair<BackupIssue, Boolean> = when (this) {
            UploadFailure.Unauthorized -> BackupIssue.UNAUTHORIZED to false
            UploadFailure.InvalidAddress -> BackupIssue.INVALID_ADDRESS to false
            UploadFailure.Unreachable -> BackupIssue.UNREACHABLE to true
            UploadFailure.StorageUnavailable -> BackupIssue.STORAGE to true
            UploadFailure.RateLimited -> BackupIssue.RATE_LIMITED to true
            else -> BackupIssue.HTTP to true
        }
    }
}
