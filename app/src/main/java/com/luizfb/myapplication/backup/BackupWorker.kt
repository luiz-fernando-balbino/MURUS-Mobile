package com.luizfb.myapplication.backup

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import androidx.annotation.StringRes
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.work.CoroutineWorker
import androidx.work.ForegroundInfo
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.luizfb.myapplication.MainActivity
import com.luizfb.myapplication.R
import com.luizfb.myapplication.appContainer
import com.luizfb.myapplication.gallery.ServerConfig
import kotlinx.coroutines.flow.first

/**
 * Faz o backup em segundo plano. Só vira serviço em primeiro plano (com
 * notificação) quando há mesmo algo a enviar: verificações sem novidade
 * são silenciosas, a menos que o usuário as tenha pedido ("Fazer backup agora").
 */
class BackupWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    private val manual = inputData.getBoolean(KEY_MANUAL, false)

    override suspend fun doWork(): Result {
        val container = applicationContext.appContainer
        val preferences = container.backupPreferences
        val before = preferences.current()

        if (!before.enabled) return Result.success()

        val hasAccess = BackupPermissions.hasMediaAccess {
            ContextCompat.checkSelfPermission(applicationContext, it) == PackageManager.PERMISSION_GRANTED
        }
        if (!hasAccess) {
            finish(preferences, before, uploaded = 0, skipped = 0, issue = BackupIssue.PERMISSION, retry = false)
            return Result.success()
        }

        val config = ServerConfig(
            baseUrl = container.serverPreferences.serverUrlFlow.first(),
            token = container.serverPreferences.apiTokenFlow.first(),
        )
        if (!config.isConfigured) {
            finish(preferences, before, uploaded = 0, skipped = 0, issue = BackupIssue.INVALID_ADDRESS, retry = false)
            return Result.success()
        }

        val runner = BackupRunner(container.mediaScanner, container.mediaUploader, preferences)
        var foreground = false
        var lastDone = -1
        var lastFraction = -1f
        val outcome = runner.run(config) { done, total, fraction ->
            // Evita gravar o progresso a cada bloco enviado: só quando muda de arquivo ou ~2%.
            val changedFile = done != lastDone
            if (changedFile || fraction - lastFraction >= PROGRESS_STEP || fraction < lastFraction) {
                lastDone = done
                lastFraction = fraction
                runCatching {
                    setProgressAsync(
                        workDataOf(
                            WorkSnapshot.KEY_DONE to done,
                            WorkSnapshot.KEY_TOTAL to total,
                            WorkSnapshot.KEY_FRACTION to fraction,
                        )
                    )
                }
                if (!foreground || changedFile) {
                    foreground = true
                    // Pode ser recusado (Android 12+ restringe serviços iniciados em segundo plano):
                    // sem notificação o envio continua, só com o limite de tempo normal do WorkManager.
                    runCatching { setForegroundAsync(foregroundInfo(done, total)) }
                }
            }
        }

        val interrupted = outcome as? BackupOutcome.Interrupted
        finish(preferences, before, outcome.uploaded, outcome.skipped, interrupted?.issue, interrupted?.retry == true)
        return if (interrupted?.retry == true) Result.retry() else Result.success()
    }

    /** Grava o resultado e avisa o usuário quando faz sentido. */
    private suspend fun finish(
        preferences: BackupPreferences,
        before: BackupSettings,
        uploaded: Int,
        skipped: Int,
        issue: BackupIssue?,
        retry: Boolean,
    ) {
        preferences.recordRun(System.currentTimeMillis(), uploaded, issue)

        // Problema que precisa de ação (token, endereço, permissão) avisa uma vez; os
        // passageiros (rede fora, servidor ocupado) só avisam se o usuário pediu o backup.
        val newBlockingIssue = issue != null && !retry && issue != before.lastIssue
        when {
            issue != null && (manual || newBlockingIssue) ->
                notifyResult(R.string.backup_result_title_stopped, issueText(issue))
            issue == null && uploaded > 0 ->
                notifyResult(
                    R.string.backup_result_title_done,
                    applicationContext.resources.getQuantityString(R.plurals.backup_result_text, uploaded, uploaded),
                )
            issue == null && manual ->
                notifyResult(R.string.backup_result_title_checked, applicationContext.getString(R.string.backup_result_nothing))
        }
    }

    private fun issueText(issue: BackupIssue): String = applicationContext.getString(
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

    private fun notifyResult(@StringRes title: Int, text: String) {
        val manager = NotificationManagerCompat.from(applicationContext)
        if (!manager.areNotificationsEnabled()) return
        ensureChannel(RESULT_CHANNEL_ID, R.string.backup_result_channel, NotificationManager.IMPORTANCE_DEFAULT)
        val open = PendingIntent.getActivity(
            applicationContext,
            0,
            Intent(applicationContext, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(applicationContext, RESULT_CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload_done)
            .setContentTitle(applicationContext.getString(title))
            .setContentText(text)
            .setStyle(NotificationCompat.BigTextStyle().bigText(text))
            .setContentIntent(open)
            .setAutoCancel(true)
            .build()
        // Pode faltar a permissão de notificação (negada depois): sem ela, só não avisa.
        runCatching { manager.notify(RESULT_NOTIFICATION_ID, notification) }
    }

    private fun foregroundInfo(done: Int, total: Int): ForegroundInfo =
        ForegroundInfo(
            NOTIFICATION_ID,
            notification(done, total),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC,
        )

    private fun notification(done: Int, total: Int): Notification {
        ensureChannel(CHANNEL_ID, R.string.backup_notification_channel, NotificationManager.IMPORTANCE_LOW)
        val builder = NotificationCompat.Builder(applicationContext, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.stat_sys_upload)
            .setContentTitle(applicationContext.getString(R.string.backup_notification_title))
            .setContentText(applicationContext.getString(R.string.backup_notification_text, done + 1, total))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
        if (total > 0) builder.setProgress(total, done, false) else builder.setProgress(0, 0, true)
        return builder.build()
    }

    private fun ensureChannel(id: String, @StringRes name: Int, importance: Int) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = applicationContext.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(id, applicationContext.getString(name), importance))
    }

    companion object {
        /** `true` quando o usuário pediu o backup (ao ligar ou "Fazer backup agora"). */
        const val KEY_MANUAL = "manual"
        private const val PROGRESS_STEP = 0.02f
        private const val CHANNEL_ID = "murus_backup"
        private const val RESULT_CHANNEL_ID = "murus_backup_result"
        private const val NOTIFICATION_ID = 4101
        private const val RESULT_NOTIFICATION_ID = 4102
    }
}
