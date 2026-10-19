package com.luizfb.myapplication.network

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.wifi.WifiInfo
import android.net.wifi.WifiManager
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.core.content.ContextCompat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest

enum class NetworkType { NONE, WIFI, CELLULAR, ETHERNET, OTHER }

/**
 * Estado da rede padrão do dispositivo.
 *
 * @property networkId identifica a rede atual; muda quando o dispositivo troca de rede.
 * @property ssid nome do Wi-Fi, ou `null` quando indisponível (sem permissão de
 *   localização, localização desligada ou rede que não é Wi-Fi).
 */
data class NetworkStatus(
    val type: NetworkType,
    val networkId: Long? = null,
    val ssid: String? = null,
    val hasInternet: Boolean = false,
) {
    val isConnected: Boolean get() = type != NetworkType.NONE

    companion object {
        val Disconnected = NetworkStatus(NetworkType.NONE)
    }
}

/**
 * Observa a rede padrão via [ConnectivityManager.NetworkCallback].
 *
 * O nome do Wi-Fi (SSID) só é entregue pelo Android com permissão de
 * localização precisa; após concedê-la, chame [refresh] para registrar o
 * callback novamente e receber o SSID sem redação.
 */
class NetworkMonitor(context: Context) {

    private val appContext = context.applicationContext
    private val connectivityManager = appContext.getSystemService(ConnectivityManager::class.java)
    private val refreshTrigger = MutableStateFlow(0)

    fun hasLocationPermission(): Boolean =
        ContextCompat.checkSelfPermission(appContext, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED

    fun refresh() {
        refreshTrigger.value++
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val status: Flow<NetworkStatus> = refreshTrigger
        .flatMapLatest { observeDefaultNetwork() }
        .distinctUntilChanged()

    private fun observeDefaultNetwork(): Flow<NetworkStatus> = callbackFlow {
        val send: (NetworkStatus) -> Unit = { trySend(it) }
        val callback = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            StatusCallback(ConnectivityManager.NetworkCallback.FLAG_INCLUDE_LOCATION_INFO, send)
        } else {
            StatusCallback(send)
        }

        trySend(currentStatus())
        try {
            connectivityManager.registerDefaultNetworkCallback(callback)
        } catch (_: RuntimeException) {
            // Limite de callbacks do sistema atingido: segue apenas com o estado inicial.
        }
        awaitClose {
            runCatching { connectivityManager.unregisterNetworkCallback(callback) }
        }
    }.conflate()

    /** O construtor com flags (necessário para receber o SSID) só existe a partir do Android 12. */
    private inner class StatusCallback : ConnectivityManager.NetworkCallback {
        private val send: (NetworkStatus) -> Unit

        constructor(send: (NetworkStatus) -> Unit) : super() {
            this.send = send
        }

        @RequiresApi(Build.VERSION_CODES.S)
        constructor(flags: Int, send: (NetworkStatus) -> Unit) : super(flags) {
            this.send = send
        }

        override fun onCapabilitiesChanged(network: Network, caps: NetworkCapabilities) {
            send(buildStatus(network, caps))
        }

        override fun onLost(network: Network) {
            send(NetworkStatus.Disconnected)
        }

        override fun onUnavailable() {
            send(NetworkStatus.Disconnected)
        }
    }

    private fun currentStatus(): NetworkStatus {
        val network = connectivityManager.activeNetwork ?: return NetworkStatus.Disconnected
        val caps = connectivityManager.getNetworkCapabilities(network) ?: return NetworkStatus.Disconnected
        return buildStatus(network, caps)
    }

    private fun buildStatus(network: Network, caps: NetworkCapabilities): NetworkStatus {
        val type = when {
            caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) -> NetworkType.WIFI
            caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) -> NetworkType.CELLULAR
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) -> NetworkType.ETHERNET
            else -> NetworkType.OTHER
        }
        return NetworkStatus(
            type = type,
            networkId = network.networkHandle,
            ssid = if (type == NetworkType.WIFI) readSsid(caps) else null,
            hasInternet = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED),
        )
    }

    private fun readSsid(caps: NetworkCapabilities): String? {
        if (!hasLocationPermission()) return null
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            (caps.transportInfo as? WifiInfo)?.ssid
        } else {
            @Suppress("DEPRECATION")
            appContext.getSystemService(WifiManager::class.java)?.connectionInfo?.ssid
        }
        return sanitizeSsid(raw)
    }

    companion object {
        private const val UNKNOWN_SSID = "<unknown ssid>"

        /** Remove as aspas que o Android coloca no SSID e descarta valores redigidos. */
        fun sanitizeSsid(raw: String?): String? {
            if (raw.isNullOrBlank() || raw == UNKNOWN_SSID) return null
            val unquoted = raw.removeSurrounding("\"")
            return unquoted.takeIf { it.isNotBlank() && it != UNKNOWN_SSID }
        }
    }
}
