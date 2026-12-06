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

/** Quanto das fotos e vídeos o Android deixa o app ver. */
enum class MediaAccess {
    FULL,
    /** Android 14+: o usuário liberou só algumas fotos; fotos novas não aparecem para o backup. */
    PARTIAL,
    NONE,
}

/** Por que um backup pedido ainda não começou. */
enum class WaitReason {
    /** "Somente no Wi-Fi" e o celular não está num Wi-Fi. */
    WIFI,
    /** A última tentativa falhou e uma nova está agendada. */
    RETRY,
    QUEUED,
}

/** O que o backup está fazendo agora, para a tela mostrar. */
sealed interface BackupStatus {
    data object Disabled : BackupStatus

    /** Enviando. [total] 0 = ainda contando. */
    data class Running(val done: Int, val total: Int, val fraction: Float) : BackupStatus {
        /** Progresso geral de 0f a 1f, ou `null` se ainda não dá para saber. */
        val progress: Float?
            get() = if (total <= 0) null else ((done + fraction.coerceIn(0f, 1f)) / total).coerceIn(0f, 1f)
    }

    data class Waiting(val reason: WaitReason) : BackupStatus

    /** Parado, com o resultado da última verificação. */
    data class Idle(val lastRunAt: Long, val lastUploaded: Int, val issue: BackupIssue?) : BackupStatus
}

/** Status do backup e acesso às fotos, como a tela mostra. */
data class BackupState(
    val status: BackupStatus = BackupStatus.Disabled,
    val access: MediaAccess = MediaAccess.FULL,
)

/** O que o WorkManager informa sobre o backup. */
data class WorkSnapshot(
    val running: Boolean = false,
    /** Um backup pedido (ao ligar ou "Fazer backup agora") ainda não começou. */
    val requestPending: Boolean = false,
    val done: Int = 0,
    val total: Int = 0,
    val fraction: Float = 0f,
) {
    companion object {
        const val KEY_DONE = "done"
        const val KEY_TOTAL = "total"
        const val KEY_FRACTION = "fraction"
    }
}

object BackupStatusResolver {
    /** Junta configurações, WorkManager e rede no status que a tela mostra. */
    fun resolve(settings: BackupSettings, work: WorkSnapshot, onUnmeteredNetwork: Boolean): BackupStatus = when {
        !settings.enabled -> BackupStatus.Disabled
        work.running -> BackupStatus.Running(work.done, work.total, work.fraction)
        work.requestPending -> BackupStatus.Waiting(
            when {
                settings.wifiOnly && !onUnmeteredNetwork -> WaitReason.WIFI
                settings.lastIssue != null -> WaitReason.RETRY
                else -> WaitReason.QUEUED
            }
        )
        else -> BackupStatus.Idle(settings.lastRunAt, settings.lastUploaded, settings.lastIssue)
    }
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
