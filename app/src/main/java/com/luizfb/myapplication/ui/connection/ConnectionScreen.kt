package com.luizfb.myapplication.ui.connection

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luizfb.myapplication.R
import com.luizfb.myapplication.data.SpeedUnit
import com.luizfb.myapplication.network.NetworkStatus
import com.luizfb.myapplication.network.NetworkType
import com.luizfb.myapplication.speedtest.TestPhase
import com.luizfb.myapplication.ui.components.GlassBackground
import com.luizfb.myapplication.ui.components.GlassButton
import com.luizfb.myapplication.ui.components.GlassButtonStyle
import com.luizfb.myapplication.ui.components.GlassShapeLarge
import com.luizfb.myapplication.ui.components.GlassSurface
import com.luizfb.myapplication.ui.components.MurusIcons
import com.luizfb.myapplication.ui.components.SlotIcon
import com.luizfb.myapplication.ui.components.SpeedFormat
import com.luizfb.myapplication.ui.components.bottomScrim
import com.luizfb.myapplication.ui.components.Speedometer
import com.luizfb.myapplication.ui.components.currentLocale
import com.luizfb.myapplication.ui.components.glass
import com.luizfb.myapplication.ui.components.labelRes
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.MurusTheme
import com.luizfb.myapplication.ui.theme.StatusBad
import com.luizfb.myapplication.ui.theme.StatusLimited

@Composable
fun ConnectionScreen(viewModel: ConnectionViewModel, contentPadding: PaddingValues) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { viewModel.refreshLocationPermission() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.refreshLocationPermission() }

    ConnectionScreenContent(
        state = state,
        contentPadding = contentPadding,
        onStartTest = viewModel::startTest,
        onCancelTest = viewModel::cancelTest,
        onDismissError = viewModel::dismissError,
        onRequestLocation = { permissionLauncher.launch(Manifest.permission.ACCESS_FINE_LOCATION) },
    )
}

@Composable
private fun ConnectionScreenContent(
    state: ConnectionUiState,
    contentPadding: PaddingValues,
    onStartTest: () -> Unit,
    onCancelTest: () -> Unit,
    onDismissError: () -> Unit,
    onRequestLocation: () -> Unit,
) {
    val test = state.test
    val unit = state.settings.speedUnit
    val locale = currentLocale()

    Box(Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .statusBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(top = 12.dp, bottom = contentPadding.calculateBottomPadding() + BUTTON_AREA),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            NetworkHeader(
                network = state.network,
                hasLocationPermission = state.hasLocationPermission,
                onRequestLocation = onRequestLocation,
            )

            PhaseIndicator(test)

            val gaugeValue = unit.fromMbps(test.gaugeMbps)
            val gaugeMax = unit.fromMbps(state.settings.gaugeScale.maxMbps.toDouble())
            val unitLabel = stringResource(unit.labelRes)
            val valueText = SpeedFormat.speed(gaugeValue, locale)
            Speedometer(
                value = gaugeValue,
                maxValue = gaugeMax,
                locale = locale,
                accessibilityLabel = stringResource(R.string.gauge_a11y, valueText, unitLabel),
                modifier = Modifier.widthIn(max = 360.dp).fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(valueText, style = MaterialTheme.typography.displayLarge, color = MurusOnDark)
                    Text(unitLabel, style = MaterialTheme.typography.titleMedium, color = MurusCyan)
                }
            }

            LatencyRow(test)
            ThroughputRow(test, unit, locale)

            AnimatedVisibility(
                visible = test.error != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                test.error?.let { ErrorCard(it, onRetry = onStartTest, onDismiss = onDismissError) }
            }

            AnimatedVisibility(
                visible = test.report != null && !test.running,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically(),
            ) {
                val report = test.report
                val result = test.result
                if (report != null && result != null) {
                    ConnectionReportSection(report = report, result = result, unit = unit, locale = locale)
                }
            }
        }

        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(contentPadding.calculateBottomPadding() + BUTTON_AREA)
                .bottomScrim()
        )

        TestButton(
            test = test,
            canTest = state.network.isConnected,
            onStart = onStartTest,
            onCancel = onCancelTest,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + 12.dp),
        )
    }
}

private val BUTTON_AREA = 96.dp

@Composable
private fun NetworkHeader(
    network: NetworkStatus,
    hasLocationPermission: Boolean,
    onRequestLocation: () -> Unit,
) {
    GlassSurface(modifier = Modifier.fillMaxWidth(), shape = GlassShapeLarge) {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SlotIcon(MurusIcons.Wifi, tint = MurusCyan, modifier = Modifier.padding(end = 10.dp))
                StatusDot(connected = network.isConnected)
                Spacer(Modifier.size(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        text = stringResource(network.type.labelRes()).uppercase(currentLocale()),
                        style = MaterialTheme.typography.labelSmall,
                        color = MurusOnDarkMuted,
                    )
                    Text(
                        text = network.displayName(),
                        style = MaterialTheme.typography.headlineSmall,
                        color = MurusOnDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            val hint = when {
                network.type == NetworkType.WIFI && !hasLocationPermission -> null
                network.type == NetworkType.WIFI && network.ssid == null -> R.string.network_location_off_hint
                network.type == NetworkType.CELLULAR -> R.string.network_cellular_warning
                network.isConnected && !network.hasInternet -> R.string.network_no_internet_hint
                else -> null
            }
            hint?.let {
                Text(
                    text = stringResource(it),
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (it == R.string.network_cellular_warning) StatusLimited else MurusOnDarkMuted,
                    modifier = Modifier.padding(top = 8.dp),
                )
            }

            if (network.type == NetworkType.WIFI && !hasLocationPermission) {
                Text(
                    text = stringResource(R.string.network_show_name),
                    style = MaterialTheme.typography.labelLarge,
                    color = MurusCyan,
                    modifier = Modifier
                        .padding(top = 10.dp)
                        .clip(CircleShape)
                        .clickable(role = Role.Button, onClick = onRequestLocation)
                        .padding(vertical = 4.dp),
                )
                Text(
                    text = stringResource(R.string.permission_location_rationale),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MurusOnDarkMuted,
                )
            }
        }
    }
}

@Composable
private fun NetworkStatus.displayName(): String = when {
    type == NetworkType.WIFI -> ssid ?: stringResource(R.string.network_wifi_name_hidden)
    else -> stringResource(type.labelRes())
}

private fun NetworkType.labelRes(): Int = when (this) {
    NetworkType.WIFI -> R.string.network_wifi
    NetworkType.CELLULAR -> R.string.network_cellular
    NetworkType.ETHERNET -> R.string.network_ethernet
    NetworkType.OTHER -> R.string.network_other
    NetworkType.NONE -> R.string.network_none
}

@Composable
private fun StatusDot(connected: Boolean) {
    val color = if (connected) MurusCyan else StatusBad
    Box(
        Modifier
            .size(10.dp)
            .drawBehind {
                drawCircle(color.copy(alpha = 0.3f), radius = size.minDimension)
                drawCircle(color)
            }
    )
}

@Composable
private fun PhaseIndicator(test: TestState) {
    val label = when {
        test.running -> when (test.phase) {
            TestPhase.CONNECTING, null -> R.string.phase_connecting
            TestPhase.LATENCY -> R.string.phase_latency
            TestPhase.DOWNLOAD -> R.string.phase_download
            TestPhase.UPLOAD -> R.string.phase_upload
        }
        test.result != null -> R.string.phase_done
        else -> R.string.phase_idle
    }
    val progress by animateFloatAsState(if (test.running) test.phaseProgress else 0f, label = "phaseProgress")

    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Crossfade(targetState = label, label = "phaseLabel") { res ->
            Text(
                text = stringResource(res),
                style = MaterialTheme.typography.titleMedium,
                color = if (test.running) MurusCyan else MurusOnDarkMuted,
                textAlign = TextAlign.Center,
            )
        }
        Box(
            Modifier
                .padding(top = 8.dp)
                .size(width = 140.dp, height = 3.dp)
                .drawBehind {
                    val radius = CornerRadius(size.height)
                    drawRoundRect(Color.White.copy(alpha = if (test.running) 0.1f else 0f), cornerRadius = radius)
                    drawRoundRect(
                        brush = Brush.horizontalGradient(listOf(MurusBlue, MurusCyan)),
                        size = Size(size.width * progress, size.height),
                        cornerRadius = radius,
                    )
                }
        )
    }
}

@Composable
private fun LatencyRow(test: TestState) {
    val locale = currentLocale()
    val latency = test.latency
    val ms = stringResource(R.string.unit_ms)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricCard(
            label = stringResource(R.string.metric_ping),
            value = latency?.let { SpeedFormat.number(it.pingMs, 0, locale) },
            unit = ms,
            iconRes = MurusIcons.MetricPing,
            active = test.running && test.phase == TestPhase.LATENCY,
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            label = stringResource(R.string.metric_jitter),
            value = latency?.let { SpeedFormat.number(it.jitterMs, 0, locale) },
            unit = ms,
            iconRes = MurusIcons.MetricJitter,
            active = test.running && test.phase == TestPhase.LATENCY,
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            label = stringResource(R.string.metric_loss),
            value = latency?.let { SpeedFormat.number(it.lossPercent, if (it.lossPercent % 1.0 == 0.0) 0 else 1, locale) },
            unit = stringResource(R.string.unit_percent),
            iconRes = MurusIcons.MetricLoss,
            active = test.running && test.phase == TestPhase.LATENCY,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun ThroughputRow(test: TestState, unit: SpeedUnit, locale: java.util.Locale) {
    val unitLabel = stringResource(unit.labelRes)
    val liveDownload = if (test.running && test.phase == TestPhase.DOWNLOAD) test.gaugeMbps else test.downloadMbps
    val liveUpload = if (test.running && test.phase == TestPhase.UPLOAD) test.gaugeMbps else test.uploadMbps
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        MetricCard(
            label = stringResource(R.string.metric_download),
            value = liveDownload?.let { SpeedFormat.speed(unit.fromMbps(it), locale) },
            unit = unitLabel,
            iconRes = MurusIcons.MetricDownload,
            active = test.running && test.phase == TestPhase.DOWNLOAD,
            modifier = Modifier.weight(1f),
        )
        MetricCard(
            label = stringResource(R.string.metric_upload),
            value = liveUpload?.let { SpeedFormat.speed(unit.fromMbps(it), locale) },
            unit = unitLabel,
            iconRes = MurusIcons.MetricUpload,
            active = test.running && test.phase == TestPhase.UPLOAD,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun MetricCard(
    label: String,
    value: String?,
    unit: String,
    iconRes: Int?,
    active: Boolean,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .glass(tint = if (active) MurusBlue else Color.Transparent, strong = active)
            .padding(horizontal = 14.dp, vertical = 12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            SlotIcon(iconRes, tint = MurusOnDarkMuted, size = 14.dp, modifier = Modifier.padding(end = 6.dp))
            Text(label.uppercase(currentLocale()), style = MaterialTheme.typography.labelSmall, color = MurusOnDarkMuted)
        }
        Row(verticalAlignment = Alignment.Bottom, modifier = Modifier.padding(top = 4.dp)) {
            Text(
                text = value ?: stringResource(R.string.metric_placeholder),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                color = if (active) MurusCyan else MurusOnDark,
                maxLines = 1,
            )
            if (value != null) {
                Text(
                    text = " $unit",
                    style = MaterialTheme.typography.labelSmall,
                    color = MurusOnDarkMuted,
                    modifier = Modifier.padding(bottom = 2.dp),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun TestButton(
    test: TestState,
    canTest: Boolean,
    onStart: () -> Unit,
    onCancel: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (test.running) {
        GlassButton(
            text = stringResource(R.string.action_cancel),
            onClick = onCancel,
            iconRes = MurusIcons.ActionCancel,
            style = GlassButtonStyle.SECONDARY,
            modifier = modifier.widthIn(min = 180.dp),
        )
    } else {
        GlassButton(
            text = stringResource(if (test.result != null) R.string.action_test_again else R.string.action_test),
            onClick = onStart,
            iconRes = MurusIcons.ActionTest,
            enabled = canTest,
            modifier = modifier.widthIn(min = 180.dp),
        )
    }
}

@Composable
private fun ErrorCard(error: TestError, onRetry: () -> Unit, onDismiss: () -> Unit) {
    val (title, message) = when (error) {
        TestError.NO_CONNECTION -> R.string.error_no_connection_title to R.string.error_no_connection_message
        TestError.NO_INTERNET -> R.string.error_no_internet_title to R.string.error_no_internet_message
        TestError.TIMEOUT -> R.string.error_timeout_title to R.string.error_timeout_message
        TestError.SERVER_UNREACHABLE -> R.string.error_server_unreachable_title to R.string.error_server_unreachable_message
        TestError.SERVER_ERROR -> R.string.error_server_error_title to R.string.error_server_error_message
        TestError.NETWORK_CHANGED -> R.string.error_network_changed_title to R.string.error_network_changed_message
        TestError.UNKNOWN -> R.string.error_unknown_title to R.string.error_unknown_message
    }
    GlassSurface(modifier = Modifier.fillMaxWidth(), tint = StatusBad) {
        Column(Modifier.padding(18.dp)) {
            Text(stringResource(title), style = MaterialTheme.typography.titleMedium, color = StatusBad)
            Text(
                stringResource(message),
                style = MaterialTheme.typography.bodyMedium,
                color = MurusOnDark,
                modifier = Modifier.padding(top = 6.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(16.dp, Alignment.End),
            ) {
                TextAction(stringResource(R.string.action_dismiss), MurusOnDarkMuted, onDismiss)
                if (error != TestError.NO_CONNECTION) {
                    TextAction(stringResource(R.string.action_retry), MurusCyan, onRetry)
                }
            }
        }
    }
}

@Composable
internal fun TextAction(text: String, color: Color, onClick: () -> Unit) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = color,
        modifier = Modifier
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 6.dp),
    )
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, heightDp = 900)
@Composable
private fun ConnectionScreenPreview() {
    MurusTheme {
        GlassBackground {
            ConnectionScreenContent(
                state = ConnectionUiState(
                    network = NetworkStatus(NetworkType.WIFI, networkId = 1, ssid = "MURUS_5G", hasInternet = true),
                    hasLocationPermission = true,
                    test = TestState(running = true, phase = TestPhase.DOWNLOAD, gaugeMbps = 312.0, phaseProgress = 0.4f),
                ),
                contentPadding = PaddingValues(bottom = 80.dp),
                onStartTest = {},
                onCancelTest = {},
                onDismissError = {},
                onRequestLocation = {},
            )
        }
    }
}

