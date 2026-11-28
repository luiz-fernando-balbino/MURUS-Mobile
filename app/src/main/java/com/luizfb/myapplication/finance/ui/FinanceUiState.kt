package com.luizfb.myapplication.finance.ui

import com.luizfb.myapplication.finance.domain.model.AmountMode
import com.luizfb.myapplication.finance.domain.model.EntityKind
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.model.MonthlyEntry
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryKind
import com.luizfb.myapplication.finance.domain.usecase.EntityError
import com.luizfb.myapplication.finance.domain.usecase.ExpenseError
import com.luizfb.myapplication.finance.domain.usecase.MonthlyEntryError
import com.luizfb.myapplication.finance.domain.usecase.MonthlySummary
import com.luizfb.myapplication.finance.domain.usecase.SpendingHistory
import java.time.LocalDate
import java.time.YearMonth

/** Estado único e imutável da tela de Finanças. */
data class FinanceUiState(
    val month: YearMonth,
    val currentMonth: YearMonth,
    /** `null` enquanto o primeiro resumo do mês carrega. */
    val summary: MonthlySummary? = null,
    val entities: List<FinancialEntity> = emptyList(),
    val expenseEditor: ExpenseEditorState? = null,
    val entitiesSheetVisible: Boolean = false,
    val entityEditor: EntityEditorState? = null,
    val entryEditor: MonthlyEntryEditorState? = null,
    val chart: SpendingChartState? = null,
    val message: FinanceMessage? = null,
) {
    val payers: List<FinancialEntity> get() = entities.filter { it.kind.isPayer && !it.archived }
    val people: List<FinancialEntity> get() = entities.filter { it.kind == EntityKind.PERSON && !it.archived }
}

data class ExpenseEditorState(
    val groupId: String? = null,
    val description: String = "",
    val amountText: String = "",
    val amountMode: AmountMode = AmountMode.TOTAL,
    val purchaseDate: LocalDate,
    val institutionId: Long? = null,
    val personId: Long? = null,
    val firstInstallment: Int = 1,
    val totalInstallments: Int = 1,
    val errors: Set<ExpenseError> = emptySet(),
    /** Erros só aparecem depois da primeira tentativa de salvar. */
    val showErrors: Boolean = false,
    val saving: Boolean = false,
    val confirmDelete: Boolean = false,
    val preview: InstallmentPreview? = null,
) {
    val isEditing: Boolean get() = groupId != null
}

/** Resumo do parcelamento exibido enquanto o usuário edita. */
data class InstallmentPreview(
    val firstInstallment: Int,
    val totalInstallments: Int,
    val installmentCents: Long,
    val firstMonth: YearMonth,
    val lastMonth: YearMonth,
)

data class EntityEditorState(
    val id: Long = 0,
    val name: String = "",
    val kind: EntityKind = EntityKind.CARD,
    val closingDayText: String = "",
    val dueDayText: String = "",
    val archived: Boolean = false,
    /** Cor da pessoa (índice da paleta); ignorada para cartões e contas. */
    val colorIndex: Int = 0,
    val errors: Set<EntityError> = emptySet(),
    val showErrors: Boolean = false,
)

/**
 * Gráfico de gastos por mês. [center] define a janela exibida; [selected] é a
 * barra tocada, detalhada abaixo do gráfico. [history] é `null` enquanto carrega.
 */
data class SpendingChartState(
    val center: YearMonth,
    val selected: YearMonth,
    val history: SpendingHistory? = null,
)

/** Editor de renda/investimento. [month] é o mês aberto na tela. */
data class MonthlyEntryEditorState(
    val editing: MonthlyEntry? = null,
    val kind: MonthlyEntryKind = MonthlyEntryKind.INCOME,
    val description: String = "",
    val amountText: String = "",
    val month: YearMonth,
    val repeatMonthly: Boolean = false,
    val errors: Set<MonthlyEntryError> = emptySet(),
    val showErrors: Boolean = false,
    val saving: Boolean = false,
    val confirmDelete: Boolean = false,
) {
    val isEditing: Boolean get() = editing != null
}

enum class FinanceMessage {
    EXPENSE_SAVED,
    EXPENSE_DELETED,
    ENTRY_SAVED,
    ENTRY_DELETED,
    ENTITY_SAVED,
    GENERIC_ERROR,
}

/** Tudo o que a UI pode pedir ao ViewModel (MVI). */
sealed interface FinanceIntent {
    data object PreviousMonth : FinanceIntent
    data object NextMonth : FinanceIntent
    data object CurrentMonth : FinanceIntent

    data class SetExpensePaid(val expenseId: Long, val paid: Boolean) : FinanceIntent
    data class SetInvoicePaid(val institutionId: Long, val paid: Boolean) : FinanceIntent
    data class CloseInvoice(val institutionId: Long) : FinanceIntent
    data object MessageShown : FinanceIntent

    // Editor de gasto
    data object NewExpense : FinanceIntent
    data class EditExpense(val groupId: String) : FinanceIntent
    data class DescriptionChanged(val value: String) : FinanceIntent
    data class AmountChanged(val value: String) : FinanceIntent
    data class AmountModeChanged(val mode: AmountMode) : FinanceIntent
    data class DateChanged(val date: LocalDate) : FinanceIntent
    data class InstitutionChanged(val id: Long) : FinanceIntent
    data class PersonChanged(val id: Long?) : FinanceIntent
    data class TotalInstallmentsChanged(val value: Int) : FinanceIntent
    data class FirstInstallmentChanged(val value: Int) : FinanceIntent
    data object SaveExpense : FinanceIntent
    data object RequestDeleteExpense : FinanceIntent
    data object CancelDeleteExpense : FinanceIntent
    data object ConfirmDeleteExpense : FinanceIntent
    data object DismissExpenseEditor : FinanceIntent

    // Editor de renda/investimento
    data class NewEntry(val kind: MonthlyEntryKind) : FinanceIntent
    data class EditEntry(val entry: MonthlyEntry) : FinanceIntent
    data class EntryKindChanged(val kind: MonthlyEntryKind) : FinanceIntent
    data class EntryDescriptionChanged(val value: String) : FinanceIntent
    data class EntryAmountChanged(val value: String) : FinanceIntent
    data class EntryRepeatChanged(val repeat: Boolean) : FinanceIntent
    data object SaveEntry : FinanceIntent
    data object RequestDeleteEntry : FinanceIntent
    data object CancelDeleteEntry : FinanceIntent
    data object ConfirmDeleteEntry : FinanceIntent
    data object DismissEntryEditor : FinanceIntent

    // Instituições e responsáveis
    // Gráfico de gastos por mês
    data object ShowChart : FinanceIntent
    data object HideChart : FinanceIntent
    data object ChartPrevious : FinanceIntent
    data object ChartNext : FinanceIntent
    data class ChartSelect(val month: YearMonth) : FinanceIntent
    data class OpenMonth(val month: YearMonth) : FinanceIntent

    data object ShowEntities : FinanceIntent
    data object HideEntities : FinanceIntent
    data class EditEntity(val entity: FinancialEntity?) : FinanceIntent
    data class EntityNameChanged(val value: String) : FinanceIntent
    data class EntityKindChanged(val kind: EntityKind) : FinanceIntent
    data class EntityColorChanged(val index: Int) : FinanceIntent
    data class ClosingDayChanged(val value: String) : FinanceIntent
    data class DueDayChanged(val value: String) : FinanceIntent
    data object SaveEntity : FinanceIntent
    data class SetEntityArchived(val id: Long, val archived: Boolean) : FinanceIntent
    data object DismissEntityEditor : FinanceIntent
}
