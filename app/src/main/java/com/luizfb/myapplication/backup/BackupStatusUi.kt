package com.luizfb.myapplication.backup

import android.text.format.DateUtils
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.R
import com.luizfb.myapplication.ui.components.ShapeSmall
import com.luizfb.myapplication.ui.theme.Hairline
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.StatusBad

/**
 * Status do backup: o que está acontecendo agora (barra de progresso quando
 * está enviando), o resultado da última verificação e avisos de acesso às fotos.
 */
@Composable
fun BackupStatusContent(state: BackupState) {
    val status = state.status
    if (status is BackupStatus.Disabled) return

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        when (status) {
            is BackupStatus.Running -> {
                Text(
                    text = if (status.total > 0) {
                        stringResource(R.string.backup_status_running, minOf(status.done + 1, status.total), status.total)
                    } else {
                        stringResource(R.string.backup_status_checking)
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = MurusOnDark,
                )
                val progress = status.progress
                if (progress != null) {
                    LinearProgressIndicator(
                        progress = { progress },
                        color = MurusBlue,
                        trackColor = Hairline,
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    LinearProgressIndicator(color = MurusBlue, trackColor = Hairline, modifier = Modifier.fillMaxWidth())
                }
            }
            is BackupStatus.Waiting -> Text(
                text = stringResource(
                    when (status.reason) {
                        WaitReason.WIFI -> R.string.backup_status_waiting_wifi
                        WaitReason.RETRY -> R.string.backup_status_retry
                        WaitReason.QUEUED -> R.string.backup_status_queued
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MurusOnDark,
            )
            is BackupStatus.Idle -> {
                val issue = status.issue
                Text(
                    text = when {
                        issue != null -> backupIssueText(issue)
                        status.lastRunAt == 0L -> stringResource(R.string.backup_status_never)
                        else -> {
                            val whenText = DateUtils.getRelativeTimeSpanString(
                                status.lastRunAt,
                                System.currentTimeMillis(),
                                DateUtils.MINUTE_IN_MILLIS,
                            ).toString()
                            if (status.lastUploaded > 0) {
                                stringResource(R.string.backup_status_uptodate_sent, whenText, status.lastUploaded)
                            } else {
                                stringResource(R.string.backup_status_uptodate, whenText)
                            }
                        }
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (issue != null) StatusBad else MurusOnDarkMuted,
                )
            }
            BackupStatus.Disabled -> Unit
        }

        when (state.access) {
            MediaAccess.PARTIAL -> Text(
                text = stringResource(R.string.backup_access_partial),
                style = MaterialTheme.typography.bodySmall,
                color = StatusBad,
            )
            MediaAccess.NONE -> Text(
                text = stringResource(R.string.backup_issue_permission),
                style = MaterialTheme.typography.bodySmall,
                color = StatusBad,
            )
            MediaAccess.FULL -> Unit
        }
    }
}

/** Cartão do status do backup, para telas que não são as configurações (ex.: Galeria). */
@Composable
fun BackupBanner(state: BackupState, modifier: Modifier = Modifier) {
    if (state.status is BackupStatus.Disabled) return
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(ShapeSmall)
            .border(1.dp, Hairline, ShapeSmall)
            .padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = stringResource(R.string.settings_backup_title),
            style = MaterialTheme.typography.titleSmall,
            color = MurusOnDark,
        )
        BackupStatusContent(state)
    }
}

@Composable
fun backupIssueText(issue: BackupIssue): String = stringResource(
    when (issue) {
        BackupIssue.UNAUTHORIZED -> R.string.server_error_unauthorized
        BackupIssue.INVALID_ADDRESS -> R.string.backup_issue_address
        BackupIssue.UNREACHABLE -> R.string.server_error_unreachable
        BackupIssue.STORAGE -> R.string.gallery_error_storage
        BackupIssue.RATE_LIMITED -> R.string.gallery_upload_error_rate_limited
        BackupIssue.HTTP -> R.string.backup_issue_http
        BackupIssue.PERMISSION -> R.string.backup_issue_permission
    }
)
