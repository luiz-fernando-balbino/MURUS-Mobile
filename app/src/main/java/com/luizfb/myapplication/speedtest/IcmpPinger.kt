package com.luizfb.myapplication.speedtest

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException
import java.util.Locale

/**
 * Mede latência e perda de pacotes reais (ICMP) usando o binário `ping` do sistema,
 * disponível sem root na grande maioria dos dispositivos Android.
 *
 * Apenas argumentos fixos e um host interno são passados ao processo — nenhum
 * dado do usuário chega à linha de comando.
 */
class IcmpPinger(
    private val count: Int = 20,
    private val intervalSeconds: Double = 0.2,
) {

    data class Result(val samplesMs: List<Double>, val sent: Int, val received: Int)

    /**
     * @param onSample chamado a cada resposta recebida, com todas as amostras até o momento.
     * @return `null` quando o ICMP não está disponível ou foi bloqueado pela rede
     *   (nesse caso o motor usa o método HTTP como alternativa).
     */
    suspend fun ping(host: String, onSample: suspend (samples: List<Double>, seq: Int) -> Unit): Result? {
        val process = try {
            ProcessBuilder(
                "ping", "-n",
                "-c", count.toString(),
                "-i", String.format(Locale.US, "%.1f", intervalSeconds),
                "-W", "2",
                host,
            ).redirectErrorStream(true).start()
        } catch (_: IOException) {
            return null
        } catch (_: SecurityException) {
            return null
        }

        val samples = ArrayList<Double>(count)
        var transmitted: Int? = null
        var received: Int? = null
        var lastSeq = 0
        val maxDurationMs = (count * intervalSeconds * 1000).toLong() + 6_000

        try {
            withTimeoutOrNull(maxDurationMs) {
                coroutineScope {
                    val lines = Channel<String>(Channel.UNLIMITED)
                    launch(Dispatchers.IO) {
                        try {
                            process.inputStream.bufferedReader().useLines { seq -> seq.forEach { lines.trySend(it) } }
                        } catch (_: IOException) {
                            // Processo encerrado durante a leitura.
                        } finally {
                            lines.close()
                        }
                    }
                    try {
                        for (line in lines) {
                            val rtt = TIME_REGEX.find(line)?.groupValues?.get(1)?.toDoubleOrNull()
                            if (rtt != null) {
                                lastSeq = SEQ_REGEX.find(line)?.groupValues?.get(1)?.toIntOrNull() ?: (lastSeq + 1)
                                samples += rtt
                                onSample(samples.toList(), lastSeq)
                                continue
                            }
                            SUMMARY_REGEX.find(line)?.let { match ->
                                transmitted = match.groupValues[1].toIntOrNull()
                                received = match.groupValues[2].toIntOrNull()
                            }
                        }
                    } finally {
                        // Garante que o leitor bloqueado seja liberado ao cancelar.
                        process.destroy()
                    }
                }
            }
        } finally {
            process.destroy()
        }

        val sent = transmitted ?: return null
        val got = received ?: samples.size
        // Nenhuma resposta: ICMP provavelmente bloqueado no caminho, não é perda real.
        if (sent == 0 || got == 0 || samples.isEmpty()) return null
        return Result(samples, sent, got)
    }

    private companion object {
        val TIME_REGEX = Regex("""time[=<]([\d.]+)\s*ms""")
        val SEQ_REGEX = Regex("""icmp_seq=(\d+)""")
        val SUMMARY_REGEX = Regex("""(\d+) packets transmitted, (\d+) (?:packets )?received""")
    }
}
