package com.luizfb.myapplication

import android.app.Application
import android.content.Context
import coil3.ImageLoader
import coil3.disk.DiskCache
import coil3.network.okhttp.OkHttpNetworkFetcherFactory
import coil3.request.crossfade
import com.luizfb.myapplication.backup.BackupMonitor
import com.luizfb.myapplication.backup.BackupPreferences
import com.luizfb.myapplication.backup.BackupScheduler
import com.luizfb.myapplication.backup.MediaScanner
import com.luizfb.myapplication.backup.MediaStoreScanner
import com.luizfb.myapplication.data.ServerPreferences
import com.luizfb.myapplication.data.UserPreferencesRepository
import com.luizfb.myapplication.finance.data.RoomFinanceRepository
import com.luizfb.myapplication.finance.data.local.FinanceDatabase
import com.luizfb.myapplication.finance.domain.FinanceRepository
import com.luizfb.myapplication.finance.domain.model.Expense
import com.luizfb.myapplication.finance.domain.usecase.CloseInvoiceUseCase
import com.luizfb.myapplication.finance.domain.usecase.CreateOrUpdateExpenseUseCase
import com.luizfb.myapplication.finance.domain.usecase.DeleteExpenseUseCase
import com.luizfb.myapplication.finance.domain.usecase.DeleteMonthlyEntryUseCase
import com.luizfb.myapplication.finance.domain.usecase.ExtendRecurringEntriesUseCase
import com.luizfb.myapplication.finance.domain.usecase.GenerateFutureInstallmentsUseCase
import com.luizfb.myapplication.finance.domain.usecase.GetMonthlyFinancialSummaryUseCase
import com.luizfb.myapplication.finance.domain.usecase.GetSpendingHistoryUseCase
import com.luizfb.myapplication.finance.domain.usecase.ObserveFinancialEntitiesUseCase
import com.luizfb.myapplication.finance.domain.usecase.SaveFinancialEntityUseCase
import com.luizfb.myapplication.finance.domain.usecase.SaveMonthlyEntryUseCase
import com.luizfb.myapplication.finance.domain.usecase.SetEntityArchivedUseCase
import com.luizfb.myapplication.finance.domain.usecase.SetInvoicePaidUseCase
import com.luizfb.myapplication.finance.domain.usecase.SyncInvoiceCyclesUseCase
import com.luizfb.myapplication.finance.domain.usecase.ToggleExpensePaidUseCase
import com.luizfb.myapplication.gallery.MediaRemover
import com.luizfb.myapplication.gallery.MediaUploader
import com.luizfb.myapplication.gallery.RemoteMediaRemover
import com.luizfb.myapplication.gallery.RemoteMediaUploader
import com.luizfb.myapplication.network.MurusApiClient
import com.luizfb.myapplication.network.NetworkMonitor
import com.luizfb.myapplication.speedtest.CloudflareSpeedTestEngine
import com.luizfb.myapplication.speedtest.SpeedTestEngine
import okio.Path.Companion.toOkioPath

/**
 * Injeção de dependências manual: um único lugar cria as dependências
 * compartilhadas. Se o app crescer, dá para migrar para Hilt/Koin sem
 * alterar ViewModels, que já recebem tudo pelo construtor.
 */
class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val userPreferences by lazy { UserPreferencesRepository(appContext) }
    val serverPreferences by lazy { ServerPreferences(appContext) }
    val networkMonitor by lazy { NetworkMonitor(appContext) }
    val speedTestEngine: SpeedTestEngine by lazy { CloudflareSpeedTestEngine() }
    val finance by lazy { FinanceModule(appContext) }
    val mediaUploader: MediaUploader by lazy { RemoteMediaUploader(appContext) }
    val mediaRemover: MediaRemover by lazy { RemoteMediaRemover() }
    val backupPreferences by lazy { BackupPreferences(appContext) }
    val backupScheduler by lazy { BackupScheduler(appContext) }
    val backupMonitor by lazy { BackupMonitor(appContext, backupPreferences) }
    val mediaScanner: MediaScanner by lazy { MediaStoreScanner(appContext) }

    /**
     * Carregador de imagens da galeria. Os arquivos do servidor têm nome UUID
     * imutável, então o cache em disco nunca fica desatualizado.
     */
    val imageLoader: ImageLoader by lazy {
        ImageLoader.Builder(appContext)
            .components { add(OkHttpNetworkFetcherFactory(callFactory = { MurusApiClient.mediaClient })) }
            .diskCache {
                DiskCache.Builder()
                    .directory(appContext.cacheDir.resolve("murus_media").toOkioPath())
                    .maxSizePercent(0.05)
                    .build()
            }
            .crossfade(true)
            .build()
    }
}

/** Dependências do módulo financeiro, criadas só quando a aba é aberta. */
class FinanceModule(context: Context) {
    private val repository: FinanceRepository by lazy {
        RoomFinanceRepository(FinanceDatabase.create(context))
    }
    private val generateInstallments by lazy { GenerateFutureInstallmentsUseCase(repository) }

    val observeEntities by lazy { ObserveFinancialEntitiesUseCase(repository) }
    val monthlySummary by lazy { GetMonthlyFinancialSummaryUseCase(repository) }
    val spendingHistory by lazy { GetSpendingHistoryUseCase(repository) }
    val saveExpense by lazy { CreateOrUpdateExpenseUseCase(repository, generateInstallments) }
    val deleteExpense by lazy { DeleteExpenseUseCase(repository) }
    val toggleExpensePaid by lazy { ToggleExpensePaidUseCase(repository) }
    val setInvoicePaid by lazy { SetInvoicePaidUseCase(repository) }
    val syncInvoiceCycles by lazy { SyncInvoiceCyclesUseCase(repository, generateInstallments) }
    val closeInvoice by lazy { CloseInvoiceUseCase(repository, syncInvoiceCycles) }
    val saveEntity by lazy { SaveFinancialEntityUseCase(repository, generateInstallments) }
    val setEntityArchived by lazy { SetEntityArchivedUseCase(repository) }
    val saveMonthlyEntry by lazy { SaveMonthlyEntryUseCase(repository) }
    val deleteMonthlyEntry by lazy { DeleteMonthlyEntryUseCase(repository) }
    val extendRecurringEntries by lazy { ExtendRecurringEntriesUseCase(repository) }
    val getInstallmentGroup: suspend (String) -> List<Expense> = { repository.getInstallmentGroup(it) }
}

class MurusApplication : Application() {
    val container: AppContainer by lazy { AppContainer(this) }
}

val Context.appContainer: AppContainer
    get() = (applicationContext as MurusApplication).container
