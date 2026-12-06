package com.luizfb.myapplication.backup

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import com.luizfb.myapplication.R
import com.luizfb.myapplication.appContainer
import com.luizfb.myapplication.gallery.ServerConfig
import kotlinx.coroutines.flow.first

/**
 * Faz o backup em segundo plano. Só vira serviço em primeiro plano (com
 * notificação) quando há mesmo algo a enviar: verificações sem novidade
 * são silenciosas.
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        val preferences = container.backupPreferences

        if (!preferences.current().enabled) return Result.success()

        val hasAccess = BackupPermissions.hasMediaAccess {
            ContextCompat.checkSelfPermission(applicationContext, it) == PackageManager.PERMISSION_GRANTED
        }
        if (!hasAccess) {
            preferences.recordRun(System.currentTimeMillis(), 0, BackupIssue.PERMISSION)
            return Result.success()
        }

        val config = ServerConfig(
            baseUrl = container.serverPreferences.serverUrlFlow.first(),
            token = container.serverPreferences.apiTokenFlow.first(),
        )
        if (!config.isConfigured) {
            preferences.recordRun(System.currentTimeMillis(), 0, BackupIssue.INVALID_ADDRESS)
            return Result.success()
        }

        val runner = BackupRunner(container.mediaScanner, container.mediaUploader, preferences)
        var foreground = false
        var lastShown = -1
        val outcome = runner.run(config) { uploaded, _ ->
            if (!foreground || uploaded != lastShown) {
                lastShown = uploaded
                foreground = true
                // Pode ser recusado (Android 12+ restringe serviços iniciados em segundo plano):
                // sem notificação o envio continua, só com o limite de tempo normal do WorkManager.
                runCatching { setForegroundAsync(foregroundInfo(uploaded)) }
            }
        }

        val issue = (outcome as? BackupOutcome.Interrupted)?.issue
        preferences.recordRun(System.currentTimeMillis(), outcome.uploaded, issue)
        return when {
            outcome is BackupOutcome.Interrupted && outcome.retry -> Result.retry()
            else -> Result.success()
        }
    }

    private fun foregroundInfo(uploaded: Int): ForegroundInfo =
        ForegroundInfo(
            NOTIFICATION_ID,
            notification(uploaded),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )

    private fun notification(uploaded: Int): Notification {
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            manager.createNotificationChannel(
                NotificationChannel(
                    CHANNEL_ID,
                    applicationContext.getString(R.string.backup_notification_channel),
                    NotificationManager.IMPORTANCE_LOW,
                )
            )
        }
        return NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(applicationContext.getString(R.string.backup_notification_title))
            .setContentText(applicationContext.getString(R.string.backup_notification_text, uploaded))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setProgress(0, 0, true)
            .build()
    }

    private companion object {
        const val CHANNEL_ID = "murus_backup"
        const val NOTIFICATION_ID = 4101
    }
}
