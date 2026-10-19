package com.luizfb.myapplication.speedtest

import kotlin.math.floor
import kotlin.math.roundToInt

/** Classificação geral, da pior para a melhor (a ordem é usada nos cálculos). */
enum class Quality { POOR, FAIR, GOOD, EXCELLENT }

/** Atividades do dia a dia avaliadas no relatório. */
enum class Activity { BROWSING, VIDEO_STREAMING, VIDEO_CALLS, ONLINE_GAMING, LARGE_DOWNLOADS, UPLOADS_BACKUP }

/** Quão bem a conexão atende uma atividade. */
enum class Suitability { NOT_RECOMMENDED, LIMITED, GOOD, GREAT }

/** Observações e dicas que aparecem no relatório conforme o resultado. */
enum class Insight {
    HIGH_LATENCY,
    HIGH_JITTER,
    PACKET_LOSS,
    SLOW_DOWNLOAD,
    SLOW_UPLOAD,
    ALL_GOOD,
}

data class ActivityVerdict(val activity: Activity, val suitability: Suitability)

/**
 * Relatório pronto para a UI: só enums e números, sem texto —
 * cada idioma monta suas próprias frases a partir daqui.
 */
data class ConnectionReport(
    val quality: Quality,
    val activities: List<ActivityVerdict>,
    val insights: List<Insight>,
    /** Quantos vídeos 4K (~25 Mbps cada) cabem ao mesmo tempo. */
    val simultaneous4kStreams: Int,
    /** Quantos vídeos HD (~5 Mbps cada) cabem ao mesmo tempo. */
    val simultaneousHdStreams: Int,
    /** Tempo estimado para baixar 1 GB (ex.: um jogo ou filme), em segundos. */
    val secondsPerGigabyte: Int?,
)

/**
 * Transforma métricas técnicas em uma avaliação compreensível.
 *
 * Os limites seguem recomendações públicas usuais (Netflix/YouTube para
 * streaming, Zoom/Meet para chamadas, fabricantes de jogos para latência).
 */
object ConnectionReportAnalyzer {

    fun analyze(result: SpeedTestResult): ConnectionReport {
        val down = result.downloadMbps
        val up = result.uploadMbps
        val ping = result.latency.pingMs
        val jitter = result.latency.jitterMs
        val loss = result.latency.lossPercent

        val activities = listOf(
            ActivityVerdict(Activity.BROWSING, browsing(down, ping, loss)),
            ActivityVerdict(Activity.VIDEO_STREAMING, streaming(down, loss)),
            ActivityVerdict(Activity.VIDEO_CALLS, videoCalls(down, up, ping, jitter, loss)),
            ActivityVerdict(Activity.ONLINE_GAMING, gaming(ping, jitter, loss)),
            ActivityVerdict(Activity.LARGE_DOWNLOADS, tier(down, great = 100.0, good = 25.0, limited = 5.0)),
            ActivityVerdict(Activity.UPLOADS_BACKUP, tier(up, great = 50.0, good = 10.0, limited = 2.0)),
        )

        return ConnectionReport(
            quality = overallQuality(down, up, ping, jitter, loss),
            activities = activities,
            insights = insights(down, up, ping, jitter, loss),
            simultaneous4kStreams = floor(down / MBPS_PER_4K_STREAM).toInt(),
            simultaneousHdStreams = floor(down / MBPS_PER_HD_STREAM).toInt(),
            secondsPerGigabyte = if (down > 0.0) (8_000.0 / down).roundToInt().coerceAtLeast(1) else null,
        )
    }

    private fun overallQuality(down: Double, up: Double, ping: Double, jitter: Double, loss: Double): Quality {
        val scores = listOf(
            WeightedScore(scoreHigherIsBetter(down, 100.0, 25.0, 5.0), 0.35),
            WeightedScore(scoreHigherIsBetter(up, 50.0, 10.0, 2.0), 0.20),
            WeightedScore(scoreLowerIsBetter(ping, 30.0, 60.0, 120.0), 0.20),
            WeightedScore(scoreLowerIsBetter(jitter, 10.0, 25.0, 50.0), 0.10),
            WeightedScore(scoreLowerIsBetter(loss, 0.5, 1.5, 5.0), 0.15),
        )
        val weighted = scores.sumOf { it.score.ordinal * it.weight }
        var quality = Quality.entries[weighted.roundToInt().coerceIn(0, Quality.entries.lastIndex)]
        // Um único ponto muito ruim (ex.: perda alta) já compromete o uso, mesmo com boa velocidade.
        if (scores.any { it.score == Quality.POOR } && quality > Quality.FAIR) quality = Quality.FAIR
        return quality
    }

    private fun insights(down: Double, up: Double, ping: Double, jitter: Double, loss: Double): List<Insight> {
        val list = buildList {
            if (loss >= 1.5) add(Insight.PACKET_LOSS)
            if (ping >= 100) add(Insight.HIGH_LATENCY)
            if (jitter >= 30) add(Insight.HIGH_JITTER)
            if (down < 10) add(Insight.SLOW_DOWNLOAD)
            if (up < 3) add(Insight.SLOW_UPLOAD)
        }
        return list.ifEmpty { listOf(Insight.ALL_GOOD) }
    }

    private fun browsing(down: Double, ping: Double, loss: Double) = when {
        down >= 10 && ping < 100 && loss < 2 -> Suitability.GREAT
        down >= 3 && ping < 200 && loss < 5 -> Suitability.GOOD
        down >= 1 -> Suitability.LIMITED
        else -> Suitability.NOT_RECOMMENDED
    }

    private fun streaming(down: Double, loss: Double) = when {
        down >= MBPS_PER_4K_STREAM && loss < 2 -> Suitability.GREAT
        down >= MBPS_PER_HD_STREAM && loss < 5 -> Suitability.GOOD
        down >= 3 -> Suitability.LIMITED
        else -> Suitability.NOT_RECOMMENDED
    }

    private fun videoCalls(down: Double, up: Double, ping: Double, jitter: Double, loss: Double) = when {
        down >= 4 && up >= 3 && ping < 100 && jitter < 30 && loss < 1.5 -> Suitability.GREAT
        down >= 2 && up >= 1.5 && ping < 150 && jitter < 50 && loss < 3 -> Suitability.GOOD
        up >= 0.6 && ping < 300 && loss < 8 -> Suitability.LIMITED
        else -> Suitability.NOT_RECOMMENDED
    }

    private fun gaming(ping: Double, jitter: Double, loss: Double) = when {
        ping < 40 && jitter < 15 && loss < 1 -> Suitability.GREAT
        ping < 80 && jitter < 30 && loss < 2.5 -> Suitability.GOOD
        ping < 150 && loss < 5 -> Suitability.LIMITED
        else -> Suitability.NOT_RECOMMENDED
    }

    private fun tier(value: Double, great: Double, good: Double, limited: Double) = when {
        value >= great -> Suitability.GREAT
        value >= good -> Suitability.GOOD
        value >= limited -> Suitability.LIMITED
        else -> Suitability.NOT_RECOMMENDED
    }

    private fun scoreHigherIsBetter(value: Double, excellent: Double, good: Double, fair: Double) = when {
        value >= excellent -> Quality.EXCELLENT
        value >= good -> Quality.GOOD
        value >= fair -> Quality.FAIR
        else -> Quality.POOR
    }

    private fun scoreLowerIsBetter(value: Double, excellent: Double, good: Double, fair: Double) = when {
        value < excellent -> Quality.EXCELLENT
        value < good -> Quality.GOOD
        value < fair -> Quality.FAIR
        else -> Quality.POOR
    }

    private data class WeightedScore(val score: Quality, val weight: Double)

    private const val MBPS_PER_4K_STREAM = 25.0
    private const val MBPS_PER_HD_STREAM = 5.0
}
