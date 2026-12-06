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
import androidx.work.workDataOf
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
        // REPLACE: a regra de rede nova também vale para um pedido que estava esperando.
        runNow(wifiOnly, replace = true)
    }

    /**
     * Uma verificação imediata (respeitando a rede escolhida). O usuário pediu,
     * então o resultado sempre é avisado, mesmo quando não há nada novo.
     *
     * @param replace `false` (padrão): se já há uma em andamento ou esperando, deixa como está
     *   em vez de interromper um envio no meio.
     */
    fun runNow(wifiOnly: Boolean, replace: Boolean = false) {
        val once = OneTimeWorkRequestBuilder<BackupWorker>()
            .setConstraints(constraints(wifiOnly))
            .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
            .setInputData(workDataOf(BackupWorker.KEY_MANUAL to true))
            .build()
        workManager.enqueueUniqueWork(
            NOW_NAME,
            if (replace) ExistingWorkPolicy.REPLACE else ExistingWorkPolicy.KEEP,
            once,
        )
    }

    fun cancel() {
        workManager.cancelUniqueWork(PERIODIC_NAME)
        workManager.cancelUniqueWork(NOW_NAME)
    }

    private fun constraints(wifiOnly: Boolean) = Constraints.Builder()
        .setRequiredNetworkType(if (wifiOnly) NetworkType.UNMETERED else NetworkType.CONNECTED)
        .setRequiresBatteryNotLow(true)
        .build()

    companion object {
        const val PERIODIC_NAME = "murus_backup_periodic"
        const val NOW_NAME = "murus_backup_now"
        private const val PERIOD_HOURS = 1L
    }
}
