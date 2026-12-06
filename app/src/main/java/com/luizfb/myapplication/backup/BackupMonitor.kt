package com.luizfb.myapplication.backup

import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import androidx.core.content.ContextCompat
import androidx.work.WorkInfo
import androidx.work.WorkManager
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map

/**
 * Acompanha o backup ao vivo: junta o que o WorkManager informa (rodando,
 * esperando, progresso), as configurações salvas, a rede e a permissão de fotos.
 * Só consome recursos enquanto alguma tela está observando.
 */
class BackupMonitor(context: Context, preferences: BackupPreferences) {
    private val appContext = context.applicationContext
    private val workManager = WorkManager.getInstance(appContext)

    private data class Environment(val access: MediaAccess, val unmetered: Boolean)

    /** Permissão e rede mudam fora do app (configurações do Android, Wi-Fi): reconfere a cada poucos segundos. */
    private val environment: Flow<Environment> = flow {
        while (true) {
            emit(Environment(mediaAccess(), onUnmeteredNetwork()))
            delay(ENVIRONMENT_POLL_MS)
        }
    }.distinctUntilChanged()

    private val work: Flow<WorkSnapshot> = combine(
        workManager.getWorkInfosForUniqueWorkFlow(BackupScheduler.NOW_NAME),
        workManager.getWorkInfosForUniqueWorkFlow(BackupScheduler.PERIODIC_NAME),
    ) { now, periodic ->
        val all = now + periodic
        val running = all.firstOrNull { it.state == WorkInfo.State.RUNNING }
        WorkSnapshot(
            running = running != null,
            // Só o pedido avulso conta: a verificação periódica fica "na fila" o tempo todo.
            requestPending = now.any { it.state == WorkInfo.State.ENQUEUED || it.state == WorkInfo.State.BLOCKED },
            done = running?.progress?.getInt(WorkSnapshot.KEY_DONE, 0) ?: 0,
            total = running?.progress?.getInt(WorkSnapshot.KEY_TOTAL, 0) ?: 0,
            fraction = running?.progress?.getFloat(WorkSnapshot.KEY_FRACTION, 0f) ?: 0f,
        )
    }.distinctUntilChanged()

    val state: Flow<BackupState> = combine(preferences.settings, work, environment) { settings, work, env ->
        BackupState(
            status = BackupStatusResolver.resolve(settings, work, env.unmetered),
            access = env.access,
        )
    }.distinctUntilChanged()

    private fun mediaAccess(): MediaAccess = BackupPermissions.accessLevel {
        ContextCompat.checkSelfPermission(appContext, it) == PackageManager.PERMISSION_GRANTED
    }

    private fun onUnmeteredNetwork(): Boolean {
        val manager = appContext.getSystemService(ConnectivityManager::class.java) ?: return false
        val capabilities = manager.getNetworkCapabilities(manager.activeNetwork) ?: return false
        return capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_METERED)
    }

    private companion object {
        const val ENVIRONMENT_POLL_MS = 3_000L
    }
}
