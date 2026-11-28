package com.luizfb.myapplication

import android.app.Application
import android.content.Context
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
import com.luizfb.myapplication.network.NetworkMonitor
import com.luizfb.myapplication.speedtest.CloudflareSpeedTestEngine
import com.luizfb.myapplication.speedtest.SpeedTestEngine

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
