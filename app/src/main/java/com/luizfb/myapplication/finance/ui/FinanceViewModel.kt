package com.luizfb.myapplication.finance.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.luizfb.myapplication.FinanceModule
import com.luizfb.myapplication.finance.domain.BillingCalculator
import com.luizfb.myapplication.finance.domain.MoneyParser
import com.luizfb.myapplication.finance.domain.model.AmountMode
import com.luizfb.myapplication.finance.domain.model.ExpenseDraft
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryDraft
import com.luizfb.myapplication.finance.domain.usecase.CreateOrUpdateExpenseUseCase
import com.luizfb.myapplication.finance.domain.usecase.ExpenseError
import com.luizfb.myapplication.finance.domain.usecase.GenerateFutureInstallmentsUseCase
import com.luizfb.myapplication.finance.domain.usecase.MonthlyEntryError
import com.luizfb.myapplication.finance.domain.usecase.MonthlySummary
import com.luizfb.myapplication.finance.domain.usecase.SaveMonthlyEntryResult
import com.luizfb.myapplication.finance.domain.usecase.SaveMonthlyEntryUseCase
import com.luizfb.myapplication.finance.domain.usecase.SaveEntityResult
import com.luizfb.myapplication.finance.domain.usecase.SaveExpenseResult
import com.luizfb.myapplication.finance.domain.usecase.SaveFinancialEntityUseCase
import com.luizfb.myapplication.finance.domain.usecase.SpendingHistory
import com.luizfb.myapplication.finance.domain.usecase.TodayProvider
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.text.DecimalFormatSymbols
import java.time.YearMonth

/**
 * ViewModel da tela de Finanças no padrão MVI: a UI envia [FinanceIntent]s e
 * observa um único [FinanceUiState] imutável. Regras de negócio ficam nos
 * casos de uso; aqui só há orquestração e estado de formulário.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class FinanceViewModel(
    private val finance: FinanceModule,
    private val todayProvider: TodayProvider = TodayProvider.System,
) : ViewModel() {

    private val currentMonth = YearMonth.from(todayProvider.today())
    private val month = MutableStateFlow(currentMonth)
    private val forms = MutableStateFlow(Forms())

    /** Estado dos formulários e mensagens, separado dos dados vindos do banco. */
    private data class Forms(
        val expenseEditor: ExpenseEditorState? = null,
        val entitiesSheetVisible: Boolean = false,
        val entityEditor: EntityEditorState? = null,
        val entryEditor: MonthlyEntryEditorState? = null,
        val message: FinanceMessage? = null,
    )

    private val entities: StateFlow<List<FinancialEntity>> = finance.observeEntities()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val summary = month.flatMapLatest { selected ->
        finance.monthlySummary(selected).map<_, SummaryState> { SummaryState.Loaded(it) }
            .onStart { emit(SummaryState.Loading) }
    }

    private sealed interface SummaryState {
        data object Loading : SummaryState
        data class Loaded(val value: MonthlySummary) : SummaryState
    }

    /** Janela do gráfico aberto (`null` = fechado) e a barra selecionada. */
    private data class ChartWindow(val center: YearMonth, val selected: YearMonth)

    private val chartWindow = MutableStateFlow<ChartWindow?>(null)

    private val chart = chartWindow.flatMapLatest { window ->
        if (window == null) {
            flowOf(null)
        } else {
            finance.spendingHistory(window.center)
                .map<SpendingHistory, SpendingHistory?> { it }
                .onStart { emit(null) }
                .map { SpendingChartState(window.center, window.selected, it) }
        }
    }

    val uiState: StateFlow<FinanceUiState> = combine(month, summary, entities, forms, chart) { month, summary, entities, forms, chart ->
        FinanceUiState(
            month = month,
            currentMonth = currentMonth,
            summary = (summary as? SummaryState.Loaded)?.value,
            entities = entities,
            expenseEditor = forms.expenseEditor,
            entitiesSheetVisible = forms.entitiesSheetVisible,
            entityEditor = forms.entityEditor,
            entryEditor = forms.entryEditor,
            chart = chart,
            message = forms.message,
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), FinanceUiState(currentMonth, currentMonth))

    init {
        // Consolida faturas cujo corte já passou e projeta os ciclos futuros.
        launchSafely { finance.syncInvoiceCycles() }
        // Mantém salários e outros lançamentos recorrentes projetados à frente.
        launchSafely { finance.extendRecurringEntries() }
    }

    fun onIntent(intent: FinanceIntent) {
        when (intent) {
            FinanceIntent.PreviousMonth -> month.update { it.minusMonths(1) }
            FinanceIntent.NextMonth -> month.update { it.plusMonths(1) }
            FinanceIntent.CurrentMonth -> month.value = currentMonth

            is FinanceIntent.SetExpensePaid -> launchSafely { finance.toggleExpensePaid(intent.expenseId, intent.paid) }
            is FinanceIntent.SetInvoicePaid ->
                launchSafely { finance.setInvoicePaid(intent.institutionId, month.value, intent.paid) }
            is FinanceIntent.CloseInvoice -> launchSafely { finance.closeInvoice(intent.institutionId, month.value) }
            FinanceIntent.MessageShown -> forms.update { it.copy(message = null) }

            FinanceIntent.NewExpense -> openNewExpense()
            is FinanceIntent.EditExpense -> openExistingExpense(intent.groupId)
            is FinanceIntent.DescriptionChanged -> updateEditor { it.copy(description = intent.value.take(MAX_INPUT)) }
            is FinanceIntent.AmountChanged -> updateEditor { it.copy(amountText = intent.value.take(MAX_AMOUNT_INPUT)) }
            is FinanceIntent.AmountModeChanged -> updateEditor { it.copy(amountMode = intent.mode) }
            is FinanceIntent.DateChanged -> updateEditor { it.copy(purchaseDate = intent.date) }
            is FinanceIntent.InstitutionChanged -> updateEditor { it.copy(institutionId = intent.id) }
            is FinanceIntent.PersonChanged -> updateEditor { it.copy(personId = intent.id) }
            is FinanceIntent.TotalInstallmentsChanged -> updateEditor {
                val total = intent.value.coerceIn(1, CreateOrUpdateExpenseUseCase.MAX_INSTALLMENTS)
                it.copy(totalInstallments = total, firstInstallment = it.firstInstallment.coerceAtMost(total))
            }
            is FinanceIntent.FirstInstallmentChanged -> updateEditor {
                it.copy(firstInstallment = intent.value.coerceIn(1, it.totalInstallments))
            }
            FinanceIntent.SaveExpense -> saveExpense()
            FinanceIntent.RequestDeleteExpense -> updateEditor { it.copy(confirmDelete = true) }
            FinanceIntent.CancelDeleteExpense -> updateEditor { it.copy(confirmDelete = false) }
            FinanceIntent.ConfirmDeleteExpense -> deleteExpense()
            FinanceIntent.DismissExpenseEditor -> forms.update { it.copy(expenseEditor = null) }

            is FinanceIntent.NewEntry -> forms.update {
                it.copy(entryEditor = withDerived(MonthlyEntryEditorState(kind = intent.kind, month = month.value)))
            }
            is FinanceIntent.EditEntry -> forms.update {
                val entry = intent.entry
                val editor = MonthlyEntryEditorState(
                    editing = entry,
                    kind = entry.kind,
                    description = entry.description,
                    amountText = formatPlainAmount(entry.amountCents),
                    month = entry.month,
                    repeatMonthly = entry.isRecurring,
                )
                it.copy(entryEditor = withDerived(editor))
            }
            is FinanceIntent.EntryKindChanged -> updateEntryEditor { it.copy(kind = intent.kind) }
            is FinanceIntent.EntryDescriptionChanged -> updateEntryEditor { it.copy(description = intent.value.take(MAX_INPUT)) }
            is FinanceIntent.EntryAmountChanged -> updateEntryEditor { it.copy(amountText = intent.value.take(MAX_AMOUNT_INPUT)) }
            is FinanceIntent.EntryRepeatChanged -> updateEntryEditor { it.copy(repeatMonthly = intent.repeat) }
            FinanceIntent.SaveEntry -> saveEntry()
            FinanceIntent.RequestDeleteEntry -> updateEntryEditor { it.copy(confirmDelete = true) }
            FinanceIntent.CancelDeleteEntry -> updateEntryEditor { it.copy(confirmDelete = false) }
            FinanceIntent.ConfirmDeleteEntry -> deleteEntry()
            FinanceIntent.DismissEntryEditor -> forms.update { it.copy(entryEditor = null) }

            FinanceIntent.ShowChart -> chartWindow.value = ChartWindow(month.value, month.value)
            FinanceIntent.HideChart -> chartWindow.value = null
            FinanceIntent.ChartPrevious -> chartWindow.update { it?.copy(center = it.center.minusMonths(CHART_STEP)) }
            FinanceIntent.ChartNext -> chartWindow.update { it?.copy(center = it.center.plusMonths(CHART_STEP)) }
            is FinanceIntent.ChartSelect -> chartWindow.update { it?.copy(selected = intent.month) }
            is FinanceIntent.OpenMonth -> {
                month.value = intent.month
                chartWindow.value = null
            }

            FinanceIntent.ShowEntities -> forms.update { it.copy(entitiesSheetVisible = true) }
            FinanceIntent.HideEntities -> forms.update { it.copy(entitiesSheetVisible = false, entityEditor = null) }
            is FinanceIntent.EditEntity -> forms.update { it.copy(entityEditor = intent.entity.toEditorState()) }
            is FinanceIntent.EntityNameChanged -> updateEntityEditor { it.copy(name = intent.value.take(MAX_INPUT)) }
            is FinanceIntent.EntityKindChanged -> updateEntityEditor { it.copy(kind = intent.kind) }
            is FinanceIntent.EntityColorChanged -> updateEntityEditor { it.copy(colorIndex = intent.index) }
            is FinanceIntent.ClosingDayChanged -> updateEntityEditor { it.copy(closingDayText = intent.value.filter(Char::isDigit).take(2)) }
            is FinanceIntent.DueDayChanged -> updateEntityEditor { it.copy(dueDayText = intent.value.filter(Char::isDigit).take(2)) }
            FinanceIntent.SaveEntity -> saveEntity()
            is FinanceIntent.SetEntityArchived -> launchSafely { finance.setEntityArchived(intent.id, intent.archived) }
            FinanceIntent.DismissEntityEditor -> forms.update { it.copy(entityEditor = null) }
        }
    }

    // region Gasto

    private fun openNewExpense() {
        val state = uiState.value
        val editor = ExpenseEditorState(
            purchaseDate = todayProvider.today(),
            institutionId = state.payers.firstOrNull()?.id,
        )
        forms.update { it.copy(expenseEditor = withDerived(editor)) }
    }

    private fun openExistingExpense(groupId: String) = launchSafely {
        val installments = finance.getInstallmentGroup(groupId)
        val first = installments.firstOrNull() ?: return@launchSafely
        val editor = ExpenseEditorState(
            groupId = groupId,
            description = first.description,
            amountText = formatPlainAmount(first.totalAmountCents),
            amountMode = AmountMode.TOTAL,
            purchaseDate = first.purchaseDate,
            institutionId = first.institutionId,
            personId = first.personId,
            firstInstallment = first.currentInstallment,
            totalInstallments = first.totalInstallments,
        )
        forms.update { it.copy(expenseEditor = withDerived(editor)) }
    }

    private fun saveExpense() {
        val editor = forms.value.expenseEditor ?: return
        if (editor.saving) return
        val checked = withDerived(editor).copy(showErrors = true)
        if (checked.errors.isNotEmpty()) {
            forms.update { it.copy(expenseEditor = checked) }
            return
        }
        forms.update { it.copy(expenseEditor = checked.copy(saving = true)) }
        launchSafely(onError = { updateEditor { it.copy(saving = false) } }) {
            when (val result = finance.saveExpense(checked.toDraft())) {
                is SaveExpenseResult.Saved -> forms.update {
                    it.copy(expenseEditor = null, message = FinanceMessage.EXPENSE_SAVED)
                }
                is SaveExpenseResult.Invalid -> updateEditor {
                    it.copy(saving = false, errors = result.errors, showErrors = true)
                }
            }
        }
    }

    private fun deleteExpense() {
        val groupId = forms.value.expenseEditor?.groupId ?: return
        launchSafely {
            finance.deleteExpense(groupId)
            forms.update { it.copy(expenseEditor = null, message = FinanceMessage.EXPENSE_DELETED) }
        }
    }

    private fun updateEditor(transform: (ExpenseEditorState) -> ExpenseEditorState) {
        forms.update { current ->
            val editor = current.expenseEditor ?: return@update current
            current.copy(expenseEditor = withDerived(transform(editor)))
        }
    }

    /** Recalcula validação e prévia do parcelamento a cada alteração. */
    private fun withDerived(editor: ExpenseEditorState): ExpenseEditorState {
        val amount = MoneyParser.parseCents(editor.amountText)
        val draft = editor.toDraft()
        val errors = CreateOrUpdateExpenseUseCase.validate(draft).toMutableSet()
        if (amount == null) errors += ExpenseError.AMOUNT_INVALID

        val institution = entities.value.firstOrNull { it.id == editor.institutionId }
        val preview = if (amount != null && amount > 0 && institution != null && editor.totalInstallments >= 1) {
            val installment = when (editor.amountMode) {
                AmountMode.TOTAL -> GenerateFutureInstallmentsUseCase.split(amount, editor.totalInstallments).last()
                AmountMode.PER_INSTALLMENT -> amount
            }
            val firstBilling = BillingCalculator.billingMonth(institution, editor.purchaseDate)
            InstallmentPreview(
                firstInstallment = editor.firstInstallment,
                totalInstallments = editor.totalInstallments,
                installmentCents = installment,
                firstMonth = firstBilling.plusMonths((editor.firstInstallment - 1).toLong()),
                lastMonth = firstBilling.plusMonths((editor.totalInstallments - 1).toLong()),
            )
        } else {
            null
        }
        return editor.copy(errors = errors, preview = preview)
    }

    private fun ExpenseEditorState.toDraft() = ExpenseDraft(
        groupId = groupId,
        description = description,
        amountCents = MoneyParser.parseCents(amountText) ?: 0L,
        amountMode = amountMode,
        purchaseDate = purchaseDate,
        institutionId = institutionId,
        personId = personId,
        firstInstallment = firstInstallment,
        totalInstallments = totalInstallments,
    )

    private fun formatPlainAmount(cents: Long): String {
        val separator = DecimalFormatSymbols.getInstance().decimalSeparator
        return "${cents / 100}$separator${(cents % 100).toString().padStart(2, '0')}"
    }

    // endregion

    // region Renda e investimento

    private fun saveEntry() {
        val editor = forms.value.entryEditor ?: return
        if (editor.saving) return
        val checked = withDerived(editor).copy(showErrors = true)
        if (checked.errors.isNotEmpty()) {
            forms.update { it.copy(entryEditor = checked) }
            return
        }
        forms.update { it.copy(entryEditor = checked.copy(saving = true)) }
        launchSafely(onError = { updateEntryEditor { it.copy(saving = false) } }) {
            when (val result = finance.saveMonthlyEntry(checked.toDraft())) {
                is SaveMonthlyEntryResult.Saved -> forms.update {
                    it.copy(entryEditor = null, message = FinanceMessage.ENTRY_SAVED)
                }
                is SaveMonthlyEntryResult.Invalid -> updateEntryEditor {
                    it.copy(saving = false, errors = result.errors, showErrors = true)
                }
            }
        }
    }

    private fun deleteEntry() {
        val entry = forms.value.entryEditor?.editing ?: return
        launchSafely {
            finance.deleteMonthlyEntry(entry)
            forms.update { it.copy(entryEditor = null, message = FinanceMessage.ENTRY_DELETED) }
        }
    }

    private fun updateEntryEditor(transform: (MonthlyEntryEditorState) -> MonthlyEntryEditorState) {
        forms.update { current ->
            val editor = current.entryEditor ?: return@update current
            current.copy(entryEditor = withDerived(transform(editor)))
        }
    }

    private fun withDerived(editor: MonthlyEntryEditorState): MonthlyEntryEditorState {
        val errors = SaveMonthlyEntryUseCase.validate(editor.toDraft()).toMutableSet()
        if (MoneyParser.parseCents(editor.amountText) == null) errors += MonthlyEntryError.AMOUNT_INVALID
        return editor.copy(errors = errors)
    }

    private fun MonthlyEntryEditorState.toDraft() = MonthlyEntryDraft(
        editing = editing,
        description = description,
        amountCents = MoneyParser.parseCents(amountText) ?: 0L,
        kind = kind,
        month = month,
        repeatMonthly = repeatMonthly,
    )

    // endregion

    // region Instituições

    private fun FinancialEntity?.toEditorState() = if (this == null) {
        // Nova pessoa já começa com uma cor que ninguém usa.
        EntityEditorState(colorIndex = SaveFinancialEntityUseCase.suggestColor(entities.value))
    } else {
        EntityEditorState(
            id = id,
            name = name,
            kind = kind,
            closingDayText = closingDay?.toString().orEmpty(),
            dueDayText = dueDay?.toString().orEmpty(),
            archived = archived,
            colorIndex = effectiveColorIndex,
        )
    }

    private fun EntityEditorState.toEntity() = FinancialEntity(
        id = id,
        name = name,
        kind = kind,
        closingDay = closingDayText.toIntOrNull(),
        dueDay = dueDayText.toIntOrNull(),
        archived = archived,
        colorIndex = colorIndex,
    )

    private fun updateEntityEditor(transform: (EntityEditorState) -> EntityEditorState) {
        forms.update { current ->
            val editor = current.entityEditor ?: return@update current
            val next = transform(editor)
            current.copy(entityEditor = next.copy(errors = SaveFinancialEntityUseCase.validate(next.toEntity())))
        }
    }

    private fun saveEntity() {
        val editor = forms.value.entityEditor ?: return
        launchSafely {
            when (val result = finance.saveEntity(editor.toEntity())) {
                is SaveEntityResult.Saved -> forms.update {
                    it.copy(entityEditor = null, message = FinanceMessage.ENTITY_SAVED)
                }
                is SaveEntityResult.Invalid -> updateEntityEditor {
                    it.copy(errors = result.errors, showErrors = true)
                }
            }
        }
    }

    // endregion

    /** Erros inesperados (ex.: disco cheio) viram mensagem na tela em vez de travar o app. */
    private fun launchSafely(onError: () -> Unit = {}, block: suspend () -> Unit) {
        viewModelScope.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                onError()
                forms.update { it.copy(message = FinanceMessage.GENERIC_ERROR) }
            }
        }
    }

    class Factory(private val finance: FinanceModule) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            if (modelClass.isAssignableFrom(FinanceViewModel::class.java)) return FinanceViewModel(finance) as T
            throw IllegalArgumentException("Unknown ViewModel class: ${modelClass.name}")
        }
    }

    private companion object {
        const val MAX_INPUT = 80
        const val MAX_AMOUNT_INPUT = 18

        /** Meses que as setas do gráfico avançam ou voltam. */
        const val CHART_STEP = 6L
    }
}
