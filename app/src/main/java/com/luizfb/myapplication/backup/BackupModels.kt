package com.luizfb.myapplication.backup

/**
 * Marca d'água do backup: tudo que o MediaStore registrou até aqui já foi
 * tratado. Uma única marca (em vez de uma lista de arquivos enviados) não
 * cresce com a biblioteca e evita enviar o mesmo arquivo duas vezes.
 *
 * A ordem é a do MediaStore: data de inclusão e, em empate, o `_ID`.
 */
data class Watermark(val dateAdded: Long, val id: Long) {

    /** `true` se [candidate] é posterior à marca (ainda não foi tratado). */
    fun isBefore(candidate: BackupCandidate): Boolean =
        candidate.dateAdded > dateAdded || (candidate.dateAdded == dateAdded && candidate.id > id)

    companion object {
        /** Antes de tudo: o backup inclui os arquivos que já existem no celular. */
        val START = Watermark(0L, 0L)

        /**
         * Marca inicial ao ligar o backup pela primeira vez. Sem "incluir
         * existentes", só entra o que for adicionado de agora em diante.
         */
        fun initial(includeExisting: Boolean, nowSeconds: Long): Watermark =
            if (includeExisting) START else Watermark(nowSeconds, Long.MAX_VALUE)
    }
}

/** Foto ou vídeo do celular candidato ao backup. */
data class BackupCandidate(
    val id: Long,
    /** Segundos desde 1970, como no MediaStore (`DATE_ADDED`). */
    val dateAdded: Long,
    /** `content://` do arquivo. */
    val uri: String,
)

/** Motivo pelo qual o último backup parou antes do fim. A UI traduz cada caso. */
enum class BackupIssue {
    UNAUTHORIZED,
    INVALID_ADDRESS,
    UNREACHABLE,
    STORAGE,
    RATE_LIMITED,
    HTTP,
    PERMISSION,
}

data class BackupSettings(
    val enabled: Boolean = false,
    /** Só envia em redes sem franquia (Wi-Fi). Ligado por padrão: vídeos são pesados. */
    val wifiOnly: Boolean = true,
    /** Vale só na primeira vez que o backup é ligado (veja [Watermark.initial]). */
    val includeExisting: Boolean = false,
    /** O backup já foi ligado alguma vez: existe uma marca d'água. */
    val started: Boolean = false,
    /** Epoch em milissegundos da última verificação; 0 = nunca. */
    val lastRunAt: Long = 0L,
    val lastUploaded: Int = 0,
    val lastIssue: BackupIssue? = null,
)
