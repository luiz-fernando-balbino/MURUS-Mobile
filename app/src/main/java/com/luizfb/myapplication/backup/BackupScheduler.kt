package com.luizfb.myapplication.backup

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import java.util.concurrent.TimeUnit

/**
 * Agenda o [BackupWorker] no WorkManager. O trabalho sobrevive ao fechamento
 * do app e ao reinício do celular; só roda com a rede escolhida e bateria ok.
 */
class BackupScheduler(context: Context) {
    private val workManager = WorkManager.getInstance(context.applicationContext)

    /** Liga a verificação periódica e já faz uma agora. */
    fun schedule(wifiOnly: Boolean) {
        val periodic = PeriodicWorkRequestBuilder<BackupWorker>(PERIOD_HOURS, TimeUnit.HOURS)
            .setConstraints(constraints(wifiOnly))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        // UPDATE: trocar Wi-Fi/dados móveis vale já, sem criar um segundo agendamento.
        workManager.enqueueUniquePeriodicWork(PERIODIC_NAME, ExistingPeriodicWorkPolicy.UPDATE, periodic)
        runNow(wifiOnly)
    }

    /** Uma verificação imediata (respeitando a rede escolhida). */
    fun runNow(wifiOnly: Boolean) {
        val once = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(constraints(wifiOnly))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .build()
        workManager.enqueueUniqueWork(NOW_NAME, ExistingWorkPolicy.REPLACE, once)
    }

    fun cancel() {
        workManager.cancelUniqueWork(PERIODIC_NAME)
        workManager.cancelUniqueWork(NOW_NAME)
    }

    private fun constraints(wifiOnly: Boolean) = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    private companion object {
        const val PERIODIC_NAME = "murus_backup_periodic"
        const val NOW_NAME = "murus_backup_now"
        const val PERIOD_HOURS = 1L
    }
}
