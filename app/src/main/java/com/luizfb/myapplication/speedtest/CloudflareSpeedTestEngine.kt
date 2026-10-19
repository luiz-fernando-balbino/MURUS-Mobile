package com.luizfb.myapplication.speedtest

import com.luizfb.myapplication.network.HttpClients
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.ProducerScope
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.launch
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody
import okio.Buffer
import okio.BufferedSink
import java.io.IOException
import java.io.InterruptedIOException
import java.net.ConnectException
import java.net.NoRouteToHostException
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicLong
import java.util.concurrent.atomic.AtomicReference
import javax.net.ssl.SSLException
import kotlinx.coroutines.currentCoroutineContext
import kotlin.random.Random

/**
 * Teste de velocidade usando a infraestrutura pública da Cloudflare
 * (speed.cloudflare.com), com servidores próximos ao usuário via anycast.
 *
 * - Latência/jitter/perda: ICMP via [IcmpPinger]; se indisponível, requisições
 *   HTTP leves na conexão já aberta (descontando o tempo de processamento do servidor).
 * - Download/upload: várias conexões paralelas por um tempo fixo, ignorando o
 *   aquecimento inicial do TCP para que o resultado reflita a capacidade real.
 *
 * Toda a comunicação é HTTPS.
 */
class CloudflareSpeedTestEngine(
    baseClient: OkHttpClient = HttpClients.base,
    private val config: Config = Config(),
    private val icmpPinger: IcmpPinger = IcmpPinger(count = config.latencySamples),
) : SpeedTestEngine {

    data class Config(
        val host: String = "speed.cloudflare.com",
        val latencySamples: Int = 20,
        val connections: Int = 6,
        val downloadDurationMs: Long = 10_000,
        val uploadDurationMs: Long = 8_000,
        val warmupMs: Long = 1_500,
        val sampleIntervalMs: Long = 150,
        val downloadRequestBytes: Long = 25_000_000,
        val uploadRequestBytes: Long = 8_000_000,
    )

    private val client = baseClient.newBuilder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .writeTimeout(10, TimeUnit.SECONDS)
        .build()

    private val probeClient = client.newBuilder()
        .callTimeout(PROBE_TIMEOUT_MS, TimeUnit.MILLISECONDS)
        .build()

    private val baseUrl = "https://${config.host}"

    /** Bloco aleatório reutilizado pelo upload (evita alocar a cada requisição). */
    private val uploadPayload: ByteArray by lazy { Random.nextBytes(CHUNK_SIZE) }

    override fun run(): Flow<SpeedTestEvent> = channelFlow {
        try {
            send(SpeedTestEvent.PhaseStarted(TestPhase.CONNECTING))
            val location = connect()

            send(SpeedTestEvent.PhaseStarted(TestPhase.LATENCY))
            val latency = measureLatency()
            send(SpeedTestEvent.LatencyMeasured(latency))

            send(SpeedTestEvent.PhaseStarted(TestPhase.DOWNLOAD))
            val download = measureThroughput(TestPhase.DOWNLOAD, config.downloadDurationMs) { counter, deadline ->
                downloadWorker(counter, deadline)
            }
            send(SpeedTestEvent.ThroughputMeasured(TestPhase.DOWNLOAD, download))

            send(SpeedTestEvent.PhaseStarted(TestPhase.UPLOAD))
            val upload = measureThroughput(TestPhase.UPLOAD, config.uploadDurationMs) { counter, deadline ->
                uploadWorker(counter, deadline)
            }
            send(SpeedTestEvent.ThroughputMeasured(TestPhase.UPLOAD, upload))

            send(
                SpeedTestEvent.Completed(
                    SpeedTestResult(
                        downloadMbps = download,
                        uploadMbps = upload,
                        latency = latency,
                        serverLocation = location,
                        timestampMillis = System.currentTimeMillis(),
                    )
                )
            )
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            throw e.toSpeedTestException()
        }
    }.flowOn(Dispatchers.IO)

    // region Conexão inicial

    /** Abre a conexão TLS (reaproveitada depois) e descobre o datacenter que atende o teste. */
    private fun connect(): String? {
        val request = Request.Builder().url("$baseUrl/__down?bytes=0").build()
        client.newCall(request).execute().use { response ->
            if (!response.isSuccessful) throw SpeedTestException.ServerError(response.code)
            return response.header("cf-meta-colo")?.takeIf { it.isNotBlank() }
        }
    }

    // endregion

    // region Latência

    private suspend fun ProducerScope<SpeedTestEvent>.measureLatency(): LatencyStats {
        val total = config.latencySamples
        val icmp = icmpPinger.ping(config.host) { samples, seq ->
            send(
                SpeedTestEvent.LatencyProgress(
                    stats = LatencyMath.stats(samples, sent = seq.coerceAtLeast(samples.size)),
                    progress = (seq.toFloat() / total).coerceIn(0f, 1f),
                )
            )
        }
        if (icmp != null) return LatencyMath.stats(icmp.samplesMs, icmp.sent)
        return measureHttpLatency()
    }

    /** Alternativa ao ICMP: tempo de ida e volta de requisições vazias, descontando o processamento do servidor. */
    private suspend fun ProducerScope<SpeedTestEvent>.measureHttpLatency(): LatencyStats {
        val total = config.latencySamples
        val samples = ArrayList<Double>(total)
        var lastError: Throwable? = null
        for (i in 1..total) {
            currentCoroutineContext().ensureActive()
            val request = Request.Builder().url("$baseUrl/__down?bytes=0").build()
            try {
                val started = System.nanoTime()
                probeClient.newCall(request).execute().use { response ->
                    val elapsedMs = (System.nanoTime() - started) / 1_000_000.0
                    if (response.isSuccessful) {
                        val serverMs = parseServerTiming(response.header("Server-Timing"))
                        samples += (elapsedMs - serverMs).coerceAtLeast(0.1)
                    }
                }
            } catch (e: IOException) {
                lastError = e
            }
            send(SpeedTestEvent.LatencyProgress(LatencyMath.stats(samples, i), i.toFloat() / total))
            delay(HTTP_PROBE_INTERVAL_MS)
        }
        if (samples.isEmpty()) throw (lastError ?: SpeedTestException.Timeout()).toSpeedTestException()
        return LatencyMath.stats(samples, total)
    }

    // endregion

    // region Throughput

    private suspend fun ProducerScope<SpeedTestEvent>.measureThroughput(
        phase: TestPhase,
        durationMs: Long,
        worker: suspend (AtomicLong, Long) -> Unit,
    ): Double = coroutineScope {
        val counter = AtomicLong(0)
        val firstError = AtomicReference<Throwable?>(null)
        val start = System.nanoTime()
        val deadline = start + durationMs * 1_000_000

        val jobs = List(config.connections) {
            launch(Dispatchers.IO) {
                try {
                    worker(counter, deadline)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Throwable) {
                    firstError.compareAndSet(null, e)
                }
            }
        }

        val meter = ThroughputMeter(start, warmupNanos = config.warmupMs * 1_000_000)
        while (true) {
            delay(config.sampleIntervalMs)
            val now = System.nanoTime()
            val instantMbps = meter.add(now, counter.get())
            val progress = ((now - start).toFloat() / (deadline - start)).coerceIn(0f, 1f)
            send(SpeedTestEvent.ThroughputProgress(phase, instantMbps, progress))
            if (now >= deadline) break
            // Todas as conexões falharam: não adianta esperar o prazo.
            if (jobs.all { it.isCompleted } && firstError.get() != null) break
        }
        jobs.forEach { it.cancel() }

        if (counter.get() == 0L) {
            throw (firstError.get() ?: SpeedTestException.Timeout()).toSpeedTestException()
        }
        meter.averageMbps(System.nanoTime(), counter.get())
    }

    private suspend fun downloadWorker(counter: AtomicLong, deadline: Long) {
        val buffer = Buffer()
        val url = "$baseUrl/__down?bytes=${config.downloadRequestBytes}"
        while (System.nanoTime() < deadline) {
            currentCoroutineContext().ensureActive()
            val call = client.newCall(Request.Builder().url(url).build())
            call.execute().use { response ->
                if (!response.isSuccessful) throw SpeedTestException.ServerError(response.code)
                val source = response.body.source()
                while (System.nanoTime() < deadline) {
                    currentCoroutineContext().ensureActive()
                    val read = source.read(buffer, CHUNK_SIZE.toLong())
                    if (read == -1L) break
                    counter.addAndGet(read)
                    buffer.clear()
                }
                if (System.nanoTime() >= deadline) call.cancel()
            }
        }
    }

    private suspend fun uploadWorker(counter: AtomicLong, deadline: Long) {
        val url = "$baseUrl/__up"
        while (System.nanoTime() < deadline) {
            currentCoroutineContext().ensureActive()
            val body = DeadlineBody(config.uploadRequestBytes, deadline, counter)
            val call = client.newCall(Request.Builder().url(url).post(body).build())
            try {
                call.execute().use { response ->
                    if (!response.isSuccessful) throw SpeedTestException.ServerError(response.code)
                }
            } catch (_: DeadlineReached) {
                return
            } catch (e: IOException) {
                // O OkHttp pode embrulhar a exceção do corpo; o prazo encerrado não é erro.
                if (System.nanoTime() >= deadline) return
                throw e
            }
        }
    }

    /** Corpo de upload que contabiliza bytes enviados e para no fim do prazo. */
    private inner class DeadlineBody(
        private val length: Long,
        private val deadline: Long,
        private val counter: AtomicLong,
    ) : RequestBody() {
        override fun contentType() = OCTET_STREAM
        override fun contentLength() = length

        override fun writeTo(sink: BufferedSink) {
            var remaining = length
            while (remaining > 0) {
                if (System.nanoTime() >= deadline) throw DeadlineReached()
                val size = minOf(remaining, uploadPayload.size.toLong()).toInt()
                sink.write(uploadPayload, 0, size)
                counter.addAndGet(size.toLong())
                remaining -= size
            }
        }
    }

    private class DeadlineReached : IOException()

    // endregion

    private companion object {
        const val CHUNK_SIZE = 64 * 1024
        const val PROBE_TIMEOUT_MS = 2_000L
        const val HTTP_PROBE_INTERVAL_MS = 100L
        val OCTET_STREAM = "application/octet-stream".toMediaType()
        val SERVER_TIMING_DUR = Regex("""dur=([\d.]+)""")

        fun parseServerTiming(header: String?): Double =
            header?.let { SERVER_TIMING_DUR.find(it)?.groupValues?.get(1)?.toDoubleOrNull() } ?: 0.0
    }
}

/**
 * Calcula a velocidade instantânea (janela deslizante de 1 s) e a média final
 * descartando o período de aquecimento do TCP.
 */
internal class ThroughputMeter(private val startNanos: Long, private val warmupNanos: Long) {
    private val window = ArrayDeque<Pair<Long, Long>>().apply { addLast(startNanos to 0L) }
    private var warmupMark: Pair<Long, Long>? = null

    /** Registra uma leitura acumulada e retorna a velocidade instantânea em Mbps. */
    fun add(nowNanos: Long, totalBytes: Long): Double {
        window.addLast(nowNanos to totalBytes)
        while (window.size > 2 && window.first().first < nowNanos - WINDOW_NANOS) window.removeFirst()
        if (warmupMark == null && nowNanos - startNanos >= warmupNanos) warmupMark = nowNanos to totalBytes
        val (t0, b0) = window.first()
        return mbps(totalBytes - b0, nowNanos - t0)
    }

    fun averageMbps(nowNanos: Long, totalBytes: Long): Double {
        val mark = warmupMark
        return if (mark != null && nowNanos > mark.first && totalBytes > mark.second) {
            mbps(totalBytes - mark.second, nowNanos - mark.first)
        } else {
            mbps(totalBytes, nowNanos - startNanos)
        }
    }

    companion object {
        private const val WINDOW_NANOS = 1_000_000_000L

        fun mbps(bytes: Long, nanos: Long): Double =
            if (nanos <= 0) 0.0 else bytes * 8.0 / (nanos / 1_000_000_000.0) / 1_000_000.0
    }
}

internal fun Throwable.toSpeedTestException(): SpeedTestException = when (this) {
    is SpeedTestException -> this
    is UnknownHostException -> SpeedTestException.NoInternet(this)
    is SocketTimeoutException -> SpeedTestException.Timeout(this)
    is InterruptedIOException -> SpeedTestException.Timeout(this)
    is SSLException, is ConnectException, is NoRouteToHostException -> SpeedTestException.ServerUnreachable(this)
    is IOException -> SpeedTestException.ServerUnreachable(this)
    else -> SpeedTestException.Unknown(this)
}
