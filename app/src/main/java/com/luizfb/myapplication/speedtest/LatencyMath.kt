package com.luizfb.myapplication.speedtest

import kotlin.math.abs

/** Cálculos puros de latência, separados para facilitar testes unitários. */
object LatencyMath {

    fun median(samples: List<Double>): Double {
        if (samples.isEmpty()) return 0.0
        val sorted = samples.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 0) (sorted[mid - 1] + sorted[mid]) / 2.0 else sorted[mid]
    }

    /** Jitter como média das diferenças absolutas entre amostras consecutivas (RFC 3550, simplificado). */
    fun jitter(samples: List<Double>): Double {
        if (samples.size < 2) return 0.0
        var sum = 0.0
        for (i in 1 until samples.size) sum += abs(samples[i] - samples[i - 1])
        return sum / (samples.size - 1)
    }

    fun lossPercent(sent: Int, received: Int): Double {
        if (sent <= 0) return 0.0
        return ((sent - received).coerceAtLeast(0) * 100.0) / sent
    }

    fun stats(samples: List<Double>, sent: Int): LatencyStats = LatencyStats(
        pingMs = median(samples),
        jitterMs = jitter(samples),
        lossPercent = lossPercent(sent, samples.size),
    )
}
