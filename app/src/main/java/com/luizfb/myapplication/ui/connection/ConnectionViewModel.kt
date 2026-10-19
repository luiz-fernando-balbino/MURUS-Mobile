package com.luizfb.myapplication.ui.connection

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.luizfb.myapplication.data.UserPreferencesRepository
import com.luizfb.myapplication.data.UserSettings
import com.luizfb.myapplication.network.NetworkMonitor
import com.luizfb.myapplication.network.NetworkStatus
import com.luizfb.myapplication.speedtest.ConnectionReport
import com.luizfb.myapplication.speedtest.ConnectionReportAnalyzer
import com.luizfb.myapplication.speedtest.LatencyStats
import com.luizfb.myapplication.speedtest.SpeedTestEngine
import com.luizfb.myapplication.speedtest.SpeedTestEvent
import com.luizfb.myapplication.speedtest.SpeedTestException
import com.luizfb.myapplication.speedtest.SpeedTestResult
import com.luizfb.myapplication.speedtest.TestPhase
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Erros apresentados na tela; cada um tem mensagem e orientação traduzidas. */
enum class TestError { NO_CONNECTION, NO_INTERNET, TIMEOUT, SERVER_UNREACHABLE, SERVER_ERROR, NETWORK_CHANGED, UNKNOWN }

data class TestState(
    val running: Boolean = false,
    val phase: TestPhase? = null,
    /** Valor mostrado pelo ponteiro, sempre em Mbps. */
    val gaugeMbps: Double = 0.0,
    val phaseProgress: Float = 0f,
    val latency: LatencyStats? = null,
    val downloadMbps: Double? = null,
    val uploadMbps: Double? = null,
    val result: SpeedTestResult? = null,
    val report: ConnectionReport? = null,
    val error: TestError? = null,
)

data class ConnectionUiState(
    val network: NetworkStatus = NetworkStatus.Disconnected,
    val hasLocationPermission: Boolean = false,
    val settings: UserSettings = UserSettings(),
    val test: TestState = TestState(),
)

class ConnectionViewModel(
    private val engine: SpeedTestEngine,
    private val networkMonitor: NetworkMonitor,
    userPreferences: UserPreferencesRepository,
) : ViewModel() {

    private val testState = MutableStateFlow(TestState())
    private val locationPermission = MutableStateFlow(networkMonitor.hasLocationPermission())
    private var testJob: Job? = null

    private val network: StateFlow<NetworkStatus> = networkMonitor.status
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), NetworkStatus.Disconnected)

    val uiState: StateFlow<ConnectionUiState> = combine(
        network,
        locationPermission,
        userPreferences.settings,
        testState,
    ) { network, permission, settings, test ->
        ConnectionUiState(network, permission, settings, test)
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ConnectionUiState())

    fun startTest() {
        if (testJob?.isActive == true) return
        val startNetwork = network.value
        if (!startNetwork.isConnected) {
            testState.value = TestState(error = TestError.NO_CONNECTION)
            return
        }

        testJob = viewModelScope.launch {
            testState.value = TestState(running = true, phase = TestPhase.CONNECTING)
            try {
                coroutineScope {
                    // Se o aparelho trocar de rede no meio do teste, o resultado não vale mais.
                    val watcher = launch {
                        network.first { it.networkId != startNetwork.networkId }
                        throw SpeedTestException.NetworkChanged()
                    }
                    try {
                        engine.run().collect(::reduce)
                    } finally {
                        watcher.cancel()
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: SpeedTestException) {
                testState.update { it.copy(running = false, phase = null, gaugeMbps = 0.0, error = e.toTestError()) }
            } catch (_: Exception) {
                testState.update { it.copy(running = false, phase = null, gaugeMbps = 0.0, error = TestError.UNKNOWN) }
            }
        }
    }

    fun cancelTest() {
        testJob?.cancel()
        testJob = null
        testState.value = TestState()
    }

    fun dismissError() {
        testState.update { it.copy(error = null) }
    }

    /** Chamado após o pedido de permissão e ao voltar para o app (o usuário pode tê-la mudado nas configurações). */
    fun refreshLocationPermission() {
        val granted = networkMonitor.hasLocationPermission()
        if (granted != locationPermission.value) {
            locationPermission.value = granted
            networkMonitor.refresh()
        }
    }

    private fun reduce(event: SpeedTestEvent) {
        testState.update { state ->
            when (event) {
                is SpeedTestEvent.PhaseStarted ->
                    state.copy(phase = event.phase, gaugeMbps = 0.0, phaseProgress = 0f)

                is SpeedTestEvent.LatencyProgress ->
                    state.copy(latency = event.stats, phaseProgress = event.progress)

                is SpeedTestEvent.LatencyMeasured ->
                    state.copy(latency = event.stats, phaseProgress = 1f)

                is SpeedTestEvent.ThroughputProgress ->
                    state.copy(gaugeMbps = event.mbps, phaseProgress = event.progress)

                is SpeedTestEvent.ThroughputMeasured -> when (event.phase) {
                    TestPhase.DOWNLOAD -> state.copy(downloadMbps = event.mbps, gaugeMbps = event.mbps)
                    else -> state.copy(uploadMbps = event.mbps, gaugeMbps = event.mbps)
                }

                is SpeedTestEvent.Completed -> state.copy(
                    running = false,
                    phase = null,
                    gaugeMbps = event.result.downloadMbps,
                    phaseProgress = 1f,
                    latency = event.result.latency,
                    downloadMbps = event.result.downloadMbps,
                    uploadMbps = event.result.uploadMbps,
                    result = event.result,
                    report = ConnectionReportAnalyzer.analyze(event.result),
                )
            }
        }
    }

    private fun SpeedTestException.toTestError(): TestError = when (this) {
        is SpeedTestException.NoInternet -> TestError.NO_INTERNET
        is SpeedTestException.Timeout -> TestError.TIMEOUT
        is SpeedTestException.ServerUnreachable -> TestError.SERVER_UNREACHABLE
        is SpeedTestException.ServerError -> TestError.SERVER_ERROR
        is SpeedTestException.NetworkChanged ->
            if (network.value.isConnected) TestError.NETWORK_CHANGED else TestError.NO_CONNECTION
        is SpeedTestException.Unknown -> TestError.UNKNOWN
    }
}
