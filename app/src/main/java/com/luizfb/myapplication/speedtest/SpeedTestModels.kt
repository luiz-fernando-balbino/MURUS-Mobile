package com.luizfb.myapplication.speedtest

import kotlinx.coroutines.flow.Flow

/** Etapas do teste, na ordem em que acontecem. */
enum class TestPhase { CONNECTING, LATENCY, DOWNLOAD, UPLOAD }

/**
 * Métricas de latência.
 *
 * @property pingMs tempo de ida e volta (mediana das amostras).
 * @property jitterMs variação média entre amostras consecutivas.
 * @property lossPercent pacotes perdidos (0–100).
 */
data class LatencyStats(
    val pingMs: Double,
    val jitterMs: Double,
    val lossPercent: Double,
)

data class SpeedTestResult(
    val downloadMbps: Double,
    val uploadMbps: Double,
    val latency: LatencyStats,
    /** Código do datacenter que atendeu o teste (ex.: "GRU"), quando informado. */
    val serverLocation: String?,
    val timestampMillis: Long,
)

/** Eventos emitidos durante a execução, consumidos pela UI para animar o velocímetro. */
sealed interface SpeedTestEvent {
    data class PhaseStarted(val phase: TestPhase) : SpeedTestEvent

    /** Estatísticas parciais enquanto as amostras de latência chegam. */
    data class LatencyProgress(val stats: LatencyStats, val progress: Float) : SpeedTestEvent

    data class LatencyMeasured(val stats: LatencyStats) : SpeedTestEvent

    /** Velocidade instantânea durante download ou upload. */
    data class ThroughputProgress(val phase: TestPhase, val mbps: Double, val progress: Float) : SpeedTestEvent

    data class ThroughputMeasured(val phase: TestPhase, val mbps: Double) : SpeedTestEvent

    data class Completed(val result: SpeedTestResult) : SpeedTestEvent
}

/** Falhas tipadas; a UI escolhe a mensagem traduzida para cada uma. */
sealed class SpeedTestException(cause: Throwable? = null) : Exception(cause) {
    /** Sem rede ou sem acesso à internet (DNS falhou etc.). */
    class NoInternet(cause: Throwable? = null) : SpeedTestException(cause)

    /** O servidor não respondeu a tempo. */
    class Timeout(cause: Throwable? = null) : SpeedTestException(cause)

    /** Não foi possível estabelecer conexão segura com o servidor de teste. */
    class ServerUnreachable(cause: Throwable? = null) : SpeedTestException(cause)

    /** O servidor respondeu com erro HTTP. */
    class ServerError(val httpCode: Int) : SpeedTestException()

    /** A rede mudou durante o teste (ex.: Wi-Fi caiu e o celular foi para dados móveis). */
    class NetworkChanged : SpeedTestException()

    class Unknown(cause: Throwable? = null) : SpeedTestException(cause)
}

/** Contrato do motor de teste. Permite trocar o provedor (Cloudflare, servidor MURUS…) sem tocar na UI. */
interface SpeedTestEngine {
    /**
     * Executa o teste completo. O fluxo é frio: o teste começa na coleta e é
     * interrompido quando a coleta é cancelada. Falhas são lançadas como [SpeedTestException].
     */
    fun run(): Flow<SpeedTestEvent>
}
