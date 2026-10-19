package com.luizfb.myapplication.speedtest

import com.luizfb.myapplication.data.GaugeScale
import com.luizfb.myapplication.data.SpeedUnit
import com.luizfb.myapplication.network.NetworkMonitor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class LatencyMathTest {

    @Test
    fun `median handles odd and even sizes`() {
        assertEquals(20.0, LatencyMath.median(listOf(30.0, 10.0, 20.0)), 0.0)
        assertEquals(15.0, LatencyMath.median(listOf(10.0, 20.0)), 0.0)
        assertEquals(0.0, LatencyMath.median(emptyList()), 0.0)
    }

    @Test
    fun `jitter is mean absolute difference between consecutive samples`() {
        // |12-10| + |9-12| + |15-9| = 2 + 3 + 6 = 11 → 11 / 3
        assertEquals(11.0 / 3, LatencyMath.jitter(listOf(10.0, 12.0, 9.0, 15.0)), 1e-9)
        assertEquals(0.0, LatencyMath.jitter(listOf(10.0)), 0.0)
    }

    @Test
    fun `loss percent`() {
        assertEquals(5.0, LatencyMath.lossPercent(sent = 20, received = 19), 1e-9)
        assertEquals(0.0, LatencyMath.lossPercent(sent = 0, received = 0), 0.0)
    }
}

class ThroughputMeterTest {

    @Test
    fun `mbps conversion`() {
        // 12.5 MB em 1 s = 100 Mbps
        assertEquals(100.0, ThroughputMeter.mbps(12_500_000, 1_000_000_000), 1e-9)
    }

    @Test
    fun `average ignores warmup period`() {
        val second = 1_000_000_000L
        val meter = ThroughputMeter(startNanos = 0, warmupNanos = second)
        meter.add(second / 2, 100_000) // slow start
        meter.add(second, 1_000_000) // fim do aquecimento
        meter.add(3 * second, 26_000_000) // 25 MB em 2 s = 100 Mbps
        assertEquals(100.0, meter.averageMbps(3 * second, 26_000_000), 1e-9)
    }
}

class SpeedUnitTest {

    @Test
    fun `converts from mbps`() {
        assertEquals(100.0, SpeedUnit.MBPS.fromMbps(100.0), 0.0)
        assertEquals(12.5, SpeedUnit.MEGABYTES_PER_SECOND.fromMbps(100.0), 0.0)
        assertEquals(12_500.0, SpeedUnit.KILOBYTES_PER_SECOND.fromMbps(100.0), 0.0)
    }

    @Test
    fun `unknown storage values fall back to defaults`() {
        assertEquals(SpeedUnit.DEFAULT, SpeedUnit.fromStorage("bogus"))
        assertEquals(GaugeScale.DEFAULT, GaugeScale.fromStorage(42))
        assertEquals(GaugeScale.S1000, GaugeScale.fromStorage(1000))
    }
}

class SsidTest {

    @Test
    fun `strips quotes and rejects redacted values`() {
        assertEquals("Casa 5G", NetworkMonitor.sanitizeSsid("\"Casa 5G\""))
        assertNull(NetworkMonitor.sanitizeSsid("<unknown ssid>"))
        assertNull(NetworkMonitor.sanitizeSsid(null))
        assertNull(NetworkMonitor.sanitizeSsid("\"\""))
    }
}

class ConnectionReportAnalyzerTest {

    private fun result(down: Double, up: Double, ping: Double, jitter: Double, loss: Double) = SpeedTestResult(
        downloadMbps = down,
        uploadMbps = up,
        latency = LatencyStats(ping, jitter, loss),
        serverLocation = "GRU",
        timestampMillis = 0,
    )

    @Test
    fun `fast fiber is excellent and everything is great`() {
        val report = ConnectionReportAnalyzer.analyze(result(500.0, 250.0, 8.0, 2.0, 0.0))
        assertEquals(Quality.EXCELLENT, report.quality)
        assertTrue(report.activities.all { it.suitability == Suitability.GREAT })
        assertEquals(listOf(Insight.ALL_GOOD), report.insights)
        assertEquals(20, report.simultaneous4kStreams)
        assertEquals(16, report.secondsPerGigabyte)
    }

    @Test
    fun `high packet loss caps quality even with high speed`() {
        val report = ConnectionReportAnalyzer.analyze(result(500.0, 250.0, 10.0, 3.0, 8.0))
        assertTrue(report.quality <= Quality.FAIR)
        assertTrue(Insight.PACKET_LOSS in report.insights)
    }

    @Test
    fun `slow connection is poor with tips`() {
        val report = ConnectionReportAnalyzer.analyze(result(2.0, 0.5, 180.0, 60.0, 3.0))
        assertEquals(Quality.POOR, report.quality)
        assertEquals(0, report.simultaneous4kStreams)
        assertTrue(Insight.SLOW_DOWNLOAD in report.insights)
        assertTrue(Insight.HIGH_LATENCY in report.insights)
        val gaming = report.activities.first { it.activity == Activity.ONLINE_GAMING }
        assertEquals(Suitability.NOT_RECOMMENDED, gaming.suitability)
    }
}
