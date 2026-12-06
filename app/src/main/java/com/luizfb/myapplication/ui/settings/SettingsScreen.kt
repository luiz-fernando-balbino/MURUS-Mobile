package com.luizfb.myapplication.ui.settings

import com.luizfb.myapplication.ui.components.ShapeSmall
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.DrawableRes
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.runtime.setValue
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luizfb.myapplication.BuildConfig
import com.luizfb.myapplication.R
import com.luizfb.myapplication.backup.BackupState
import com.luizfb.myapplication.backup.BackupStatus
import com.luizfb.myapplication.backup.BackupStatusContent
import com.luizfb.myapplication.backup.MediaAccess
import com.luizfb.myapplication.backup.BackupPermissions
import com.luizfb.myapplication.backup.BackupSettings
import com.luizfb.myapplication.data.GaugeScale
import com.luizfb.myapplication.data.SpeedUnit
import com.luizfb.myapplication.data.ThemeMode
import com.luizfb.myapplication.locale.AppLanguage
import com.luizfb.myapplication.network.ConnectionResult
import com.luizfb.myapplication.ui.components.AppBackground
import com.luizfb.myapplication.ui.components.MurusButton
import com.luizfb.myapplication.ui.components.MurusButtonStyle
import com.luizfb.myapplication.ui.components.ShapeLarge
import com.luizfb.myapplication.ui.components.Panel
import com.luizfb.myapplication.ui.components.MurusIcons
import com.luizfb.myapplication.ui.components.SlotIcon
import com.luizfb.myapplication.ui.components.panel
import com.luizfb.myapplication.ui.components.labelRes
import com.luizfb.myapplication.ui.theme.HairlineStrong
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusOnBlue
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.MurusTheme
import com.luizfb.myapplication.ui.theme.StatusBad

@Composable
fun SettingsScreen(viewModel: SettingsViewModel, contentPadding: PaddingValues) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current

    // Pede acesso às fotos (e à notificação do backup) antes de ligar o backup.
    val permissionLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { result ->
        val granted = BackupPermissions.hasMediaAccess { permission ->
            result[permission] == true ||
                ContextCompat.checkSelfPermission(context, permission) == PackageManager.PERMISSION_GRANTED
        }
        if (granted) viewModel.setBackupEnabled(true) else viewModel.onBackupPermissionDenied()
    }

    SettingsScreenContent(
        state = state,
        contentPadding = contentPadding,
        onLanguage = viewModel::setLanguage,
        onTheme = viewModel::setThemeMode,
        onUnit = viewModel::setSpeedUnit,
        onScale = viewModel::setGaugeScale,
        onServerUrlChange = viewModel::onServerUrlChange,
        onApiTokenChange = viewModel::onApiTokenChange,
        onTestServer = viewModel::testServer,
        onBackupEnabled = { enabled ->
            if (enabled) {
                val permissions = BackupPermissions.media(Build.VERSION.SDK_INT) +
                    BackupPermissions.notifications(Build.VERSION.SDK_INT)
                permissionLauncher.launch(permissions.toTypedArray())
            } else {
                viewModel.setBackupEnabled(false)
            }
        },
        onBackupWifiOnly = viewModel::setBackupWifiOnly,
        onBackupIncludeExisting = viewModel::setBackupIncludeExisting,
        onBackupNow = viewModel::backupNow,
        onOpenAppSettings = {
            // Acesso parcial só se corrige nas configurações do Android (o diálogo não reaparece).
            context.startActivity(
                Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", context.packageName, null))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
        },
    )
}

@Composable
private fun SettingsScreenContent(
    state: SettingsUiState,
    contentPadding: PaddingValues,
    onLanguage: (AppLanguage) -> Unit,
    onTheme: (ThemeMode) -> Unit,
    onUnit: (SpeedUnit) -> Unit,
    onScale: (GaugeScale) -> Unit,
    onServerUrlChange: (String) -> Unit,
    onApiTokenChange: (String) -> Unit,
    onTestServer: () -> Unit,
    onBackupEnabled: (Boolean) -> Unit,
    onBackupWifiOnly: (Boolean) -> Unit,
    onBackupIncludeExisting: (Boolean) -> Unit,
    onBackupNow: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .statusBarsPadding()
            .padding(horizontal = 20.dp)
            .padding(top = 16.dp, bottom = contentPadding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MurusOnDark,
            modifier = Modifier.semantics { heading() },
        )

        SettingsSection(
            title = R.string.settings_theme_title,
            description = R.string.settings_theme_desc,
            iconRes = null,
        ) {
            SegmentedOptions(
                options = ThemeMode.entries,
                selected = state.settings.themeMode,
                label = { stringResource(it.labelRes()) },
                onSelect = onTheme,
            )
        }

        SettingsSection(
            title = R.string.settings_language_title,
            description = R.string.settings_language_desc,
            iconRes = MurusIcons.SettingsLanguage,
        ) {
            Column(Modifier.selectableGroup()) {
                AppLanguage.entries.forEach { language ->
                    RadioRow(
                        label = stringResource(language.labelRes()),
                        selected = state.language == language,
                        onClick = { onLanguage(language) },
                    )
                }
            }
        }

        SettingsSection(
            title = R.string.settings_unit_title,
            description = R.string.settings_unit_desc,
            iconRes = MurusIcons.SettingsUnit,
        ) {
            SegmentedOptions(
                options = SpeedUnit.entries,
                selected = state.settings.speedUnit,
                label = { stringResource(it.labelRes) },
                onSelect = onUnit,
            )
        }

        SettingsSection(
            title = R.string.settings_scale_title,
            description = R.string.settings_scale_desc,
            iconRes = MurusIcons.SettingsScale,
        ) {
            SegmentedOptions(
                options = GaugeScale.entries,
                selected = state.settings.gaugeScale,
                label = { stringResource(R.string.scale_option, it.maxMbps) },
                onSelect = onScale,
            )
        }

        SettingsSection(
            title = R.string.settings_server_title,
            description = R.string.settings_server_desc,
            iconRes = MurusIcons.SettingsServer,
        ) {
            ServerSection(state, onServerUrlChange, onApiTokenChange, onTestServer)
        }

        SettingsSection(
            title = R.string.settings_backup_title,
            description = R.string.settings_backup_desc,
            iconRes = null,
        ) {
            BackupSection(
                backup = state.backup,
                backupState = state.backupState,
                permissionDenied = state.backupPermissionDenied,
                onEnabled = onBackupEnabled,
                onWifiOnly = onBackupWifiOnly,
                onIncludeExisting = onBackupIncludeExisting,
                onBackupNow = onBackupNow,
                onOpenAppSettings = onOpenAppSettings,
            )
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
                style = MaterialTheme.typography.labelSmall,
                color = MurusOnDarkMuted,
            )
            Text(
                stringResource(R.string.settings_speedtest_provider),
                style = MaterialTheme.typography.labelSmall,
                color = MurusOnDarkMuted,
                textAlign = TextAlign.Center,
            )
        }
    }
}

@StringRes
private fun ThemeMode.labelRes(): Int = when (this) {
    ThemeMode.SYSTEM -> R.string.theme_system
    ThemeMode.LIGHT -> R.string.theme_light
    ThemeMode.DARK -> R.string.theme_dark
}

@StringRes
private fun AppLanguage.labelRes(): Int = when (this) {
    AppLanguage.SYSTEM -> R.string.language_system
    AppLanguage.PORTUGUESE -> R.string.language_pt
    AppLanguage.ENGLISH -> R.string.language_en
    AppLanguage.SPANISH -> R.string.language_es
}

@Composable
private fun SettingsSection(
    @StringRes title: Int,
    @StringRes description: Int,
    @DrawableRes iconRes: Int?,
    content: @Composable () -> Unit,
) {
    Panel(modifier = Modifier.fillMaxWidth(), shape = ShapeLarge) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SlotIcon(iconRes, tint = MurusCyan, modifier = Modifier.padding(end = 10.dp))
                Column {
                    Text(
                        stringResource(title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MurusOnDark,
                        modifier = Modifier.semantics { heading() },
                    )
                    Text(stringResource(description), style = MaterialTheme.typography.bodyMedium, color = MurusOnDarkMuted)
                }
            }
            content()
        }
    }
}

@Composable
private fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    val blue = MurusBlue
    val ringColor = if (selected) blue else HairlineStrong
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(20.dp)
                .drawBehind {
                    drawCircle(ringColor, style = Stroke(1.5.dp.toPx()))
                    if (selected) drawCircle(blue, radius = size.minDimension / 4f)
                }
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (selected) MurusOnDark else MurusOnDarkMuted,
            modifier = Modifier.padding(start = 14.dp),
        )
    }
}

/** Seletor segmentado; a opção ativa ganha contorno e fundo azul discretos. */
@Composable
private fun <T> SegmentedOptions(
    options: List<T>,
    selected: T,
    label: @Composable (T) -> String,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .panel(shape = ShapeSmall)
            .padding(4.dp)
            .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        options.forEach { option ->
            val isSelected = option == selected
            Box(
                modifier = Modifier
                    .weight(1f)
                    .heightIn(min = 44.dp)
                    .then(
                        if (isSelected) Modifier.panel(shape = ShapeSmall, accent = MurusBlue)
                        else Modifier.clip(ShapeSmall)
                    )
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(option) }),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label(option),
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) MurusOnDark else MurusOnDarkMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ServerSection(
    state: SettingsUiState,
    onUrlChange: (String) -> Unit,
    onTokenChange: (String) -> Unit,
    onTest: () -> Unit,
) {
    OutlinedTextField(
        value = state.serverUrl,
        onValueChange = onUrlChange,
        label = { Text(stringResource(R.string.server_address_label)) },
        placeholder = { Text(stringResource(R.string.server_address_placeholder)) },
        supportingText = { Text(stringResource(R.string.server_address_hint)) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Uri,
            imeAction = ImeAction.Done,
            autoCorrectEnabled = false,
        ),
        keyboardActions = KeyboardActions(onDone = { onTest() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MurusCyan,
            unfocusedBorderColor = HairlineStrong,
            focusedLabelColor = MurusCyan,
            cursorColor = MurusCyan,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )

    var tokenVisible by rememberSaveable { mutableStateOf(false) }
    OutlinedTextField(
        value = state.apiToken,
        onValueChange = onTokenChange,
        label = { Text(stringResource(R.string.server_token_label)) },
        supportingText = { Text(stringResource(R.string.server_token_hint)) },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        visualTransformation = if (tokenVisible) VisualTransformation.None else PasswordVisualTransformation(),
        trailingIcon = {
            TextButton(onClick = { tokenVisible = !tokenVisible }) {
                Text(
                    stringResource(if (tokenVisible) R.string.server_token_hide else R.string.server_token_show),
                    color = MurusCyan,
                )
            }
        },
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Password,
            imeAction = ImeAction.Done,
            autoCorrectEnabled = false,
        ),
        keyboardActions = KeyboardActions(onDone = { onTest() }),
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MurusCyan,
            unfocusedBorderColor = HairlineStrong,
            focusedLabelColor = MurusCyan,
            cursorColor = MurusCyan,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
        ),
        modifier = Modifier.fillMaxWidth(),
    )

    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        MurusButton(
            text = stringResource(R.string.server_test),
            onClick = onTest,
            style = MurusButtonStyle.SECONDARY,
            enabled = state.serverUrl.isNotBlank() && state.serverStatus != ServerStatus.Testing,
        )
        if (state.serverStatus == ServerStatus.Testing) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = MurusCyan)
        }
    }

    val status = state.serverStatus
    if (status is ServerStatus.Done) {
        val (text, color) = when (val result = status.result) {
            is ConnectionResult.Success -> stringResource(R.string.server_success, result.httpCode) to MurusCyan
            ConnectionResult.EmptyAddress -> stringResource(R.string.server_error_empty) to StatusBad
            ConnectionResult.InvalidAddress -> stringResource(R.string.server_error_invalid) to StatusBad
            ConnectionResult.Unauthorized -> stringResource(R.string.server_error_unauthorized) to StatusBad
            ConnectionResult.StorageUnavailable -> stringResource(R.string.server_warning_storage) to StatusBad
            is ConnectionResult.HttpError -> stringResource(R.string.server_error_http, result.httpCode) to StatusBad
            ConnectionResult.Unreachable -> stringResource(R.string.server_error_unreachable) to StatusBad
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

@Composable
private fun BackupSection(
    backup: BackupSettings,
    backupState: BackupState,
    permissionDenied: Boolean,
    onEnabled: (Boolean) -> Unit,
    onWifiOnly: (Boolean) -> Unit,
    onIncludeExisting: (Boolean) -> Unit,
    onBackupNow: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    SwitchRow(
        label = stringResource(R.string.backup_enable),
        checked = backup.enabled,
        onChange = onEnabled,
    )
    SwitchRow(
        label = stringResource(R.string.backup_wifi_only),
        checked = backup.wifiOnly,
        onChange = onWifiOnly,
    )
    // Só faz sentido antes do primeiro backup: depois, a marca d'água já existe.
    if (!backup.started) {
        SwitchRow(
            label = stringResource(R.string.backup_include_existing),
            hint = stringResource(R.string.backup_include_existing_hint),
            checked = backup.includeExisting,
            onChange = onIncludeExisting,
        )
    }

    if (permissionDenied) {
        Text(
            stringResource(R.string.backup_permission_denied),
            style = MaterialTheme.typography.bodyMedium,
            color = StatusBad,
        )
    }

    if (backup.enabled) {
        BackupStatusContent(backupState)
        if (backupState.access != MediaAccess.FULL) {
            MurusButton(
                text = stringResource(R.string.backup_open_app_settings),
                onClick = onOpenAppSettings,
                style = MurusButtonStyle.SECONDARY,
            )
        }
        MurusButton(
            text = stringResource(R.string.backup_now),
            onClick = onBackupNow,
            style = MurusButtonStyle.SECONDARY,
            enabled = backupState.status !is BackupStatus.Running,
        )
    }
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit, hint: String? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .toggleable(value = checked, role = Role.Switch, onValueChange = onChange)
            .heightIn(min = 48.dp)
            .padding(horizontal = 8.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyLarge,
                color = if (checked) MurusOnDark else MurusOnDarkMuted,
            )
            if (hint != null) {
                Text(text = hint, style = MaterialTheme.typography.bodySmall, color = MurusOnDarkMuted)
            }
        }
        // O toque é tratado pela linha inteira (toggleable); o Switch é só visual.
        Switch(
            checked = checked,
            onCheckedChange = null,
            colors = SwitchDefaults.colors(
                checkedTrackColor = MurusBlue,
                checkedThumbColor = MurusOnBlue,
                uncheckedTrackColor = Color.Transparent,
                uncheckedBorderColor = HairlineStrong,
                uncheckedThumbColor = MurusOnDarkMuted,
            ),
        )
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF000000, heightDp = 1000)
@Composable
private fun SettingsScreenPreview() {
    MurusTheme {
        AppBackground {
            SettingsScreenContent(
                state = SettingsUiState(),
                contentPadding = PaddingValues(bottom = 80.dp),
                onLanguage = {},
                onTheme = {},
                onUnit = {},
                onScale = {},
                onServerUrlChange = {},
                onApiTokenChange = {},
                onTestServer = {},
                onBackupEnabled = {},
                onBackupWifiOnly = {},
                onBackupIncludeExisting = {},
                onBackupNow = {},
                onOpenAppSettings = {},
            )
        }
    }
}
