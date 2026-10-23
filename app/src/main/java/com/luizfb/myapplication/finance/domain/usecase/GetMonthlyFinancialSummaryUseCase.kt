package com.luizfb.myapplication.finance.domain.usecase

import com.luizfb.myapplication.finance.domain.BillingCalculator
import com.luizfb.myapplication.finance.domain.FinanceRepository
import com.luizfb.myapplication.finance.domain.model.ExpenseDetails
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.model.InvoiceCycle
import com.luizfb.myapplication.finance.domain.model.InvoiceStatus
import com.luizfb.myapplication.finance.domain.model.MonthlyEntry
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.LocalDate
import java.time.YearMonth

data class InvoiceInfo(
    val status: InvoiceStatus,
    val closingDate: LocalDate,
    val dueDate: LocalDate,
)

/** Totais de uma instituição (cartão/conta) no mês. */
data class InstitutionSummary(
    val institution: FinancialEntity,
    /** `null` para contas sem fatura. */
    val invoice: InvoiceInfo?,
    val totalCents: Long,
    val paidCents: Long,
    val items: List<ExpenseDetails>,
) {
    val pendingCents: Long get() = totalCents - paidCents
    val allPaid: Boolean get() = items.isNotEmpty() && items.all { it.expense.isPaid }
}

/** Totais de um responsável no mês. [person] `null` = o próprio usuário. */
data class PersonSummary(
    val person: FinancialEntity?,
    val totalCents: Long,
    val pendingCents: Long,
    /** Quanto o responsável gastou em cada instituição. */
    val byInstitution: List<Pair<FinancialEntity, Long>>,
)

data class MonthlySummary(
    val month: YearMonth,
    val totalCents: Long,
    val paidCents: Long,
    /** Parte do total que é de outras pessoas (valor a receber). */
    val thirdPartyCents: Long,
    val institutions: List<InstitutionSummary>,
    val people: List<PersonSummary>,
    /** Rendas do mês (salário, outros). */
    val incomeCents: Long = 0,
    /** Valor investido no mês. */
    val investmentCents: Long = 0,
    /** Rendas e investimentos do mês, rendas primeiro e depois por valor. */
    val entries: List<MonthlyEntry> = emptyList(),
) {
    val pendingCents: Long get() = totalCents - paidCents
    val ownCents: Long get() = totalCents - thirdPartyCents

    /**
     * "Renda final" da planilha: rendas menos os gastos do próprio usuário. O que
     * é de outras pessoas fica de fora, porque elas devolvem o valor.
     */
    val balanceCents: Long get() = incomeCents - ownCents

    /** "Saldo líquido": o que sobra depois de investir. */
    val netCents: Long get() = balanceCents - investmentCents

    val hasExpenses: Boolean get() = institutions.isNotEmpty()
    val isEmpty: Boolean get() = institutions.isEmpty() && entries.isEmpty()
}

/**
 * Visão consolidada de um mês: agrupada por instituição (com a fatura) e por
 * responsável. Reativa: qualquer alteração no banco emite um novo resumo.
 */
class GetMonthlyFinancialSummaryUseCase(
    private val repository: FinanceRepository,
    private val todayProvider: TodayProvider = TodayProvider.System,
) {

    operator fun invoke(month: YearMonth): Flow<MonthlySummary> = combine(
        repository.observeExpenses(month),
        repository.observeInvoices(month),
        repository.observeMonthlyEntries(month),
    ) { expenses, invoices, entries -> summarize(month, expenses, invoices, todayProvider.today(), entries) }

    companion object {
        fun summarize(
            month: YearMonth,
            expenses: List<ExpenseDetails>,
            invoices: List<InvoiceCycle>,
            today: LocalDate,
            entries: List<MonthlyEntry> = emptyList(),
        ): MonthlySummary {
            val invoicesByInstitution = invoices.associateBy { it.institutionId }

            val institutions = expenses
                .groupBy { it.institution.id }
                .values
                .map { items ->
                    val institution = items.first().institution
                    InstitutionSummary(
                        institution = institution,
                        invoice = invoiceInfo(institution, month, invoicesByInstitution[institution.id], items, today),
                        totalCents = items.sumOf { it.expense.installmentAmountCents },
                        paidCents = items.filter { it.expense.isPaid }.sumOf { it.expense.installmentAmountCents },
                        items = items.sortedWith(
                            compareByDescending<ExpenseDetails> { it.expense.purchaseDate }.thenByDescending { it.expense.id }
                        ),
                    )
                }
                .sortedWith(compareBy({ it.institution.kind }, { it.institution.name.lowercase() }))

            val people = expenses
                .groupBy { it.person?.id }
                .map { (_, items) ->
                    PersonSummary(
                        person = items.first().person,
                        totalCents = items.sumOf { it.expense.installmentAmountCents },
                        pendingCents = items.filterNot { it.expense.isPaid }.sumOf { it.expense.installmentAmountCents },
                        byInstitution = items
                            .groupBy { it.institution }
                            .map { (institution, list) -> institution to list.sumOf { it.expense.installmentAmountCents } }
                            .sortedByDescending { it.second },
                    )
                }
                // O próprio usuário primeiro, depois quem gastou mais.
                .sortedWith(compareBy<PersonSummary> { it.person != null }.thenByDescending { it.totalCents })

            val total = institutions.sumOf { it.totalCents }
            return MonthlySummary(
                month = month,
                totalCents = total,
                paidCents = institutions.sumOf { it.paidCents },
                thirdPartyCents = expenses.filter { it.person != null }.sumOf { it.expense.installmentAmountCents },
                institutions = institutions,
                people = people,
                incomeCents = entries.filter { it.kind == MonthlyEntryKind.INCOME }.sumOf { it.amountCents },
                investmentCents = entries.filter { it.kind == MonthlyEntryKind.INVESTMENT }.sumOf { it.amountCents },
                entries = entries.sortedWith(compareBy<MonthlyEntry> { it.kind }.thenByDescending { it.amountCents }),
            )
        }

        /** Usa o ciclo salvo; se ainda não existir, deriva do calendário do cartão. */
        private fun invoiceInfo(
            institution: FinancialEntity,
            month: YearMonth,
            stored: InvoiceCycle?,
            items: List<ExpenseDetails>,
            today: LocalDate,
        ): InvoiceInfo? {
            if (stored != null) return InvoiceInfo(stored.status, stored.closingDate, stored.dueDate)
            if (!institution.hasBillingCycle) return null
            val closing = BillingCalculator.closingDate(institution, month)
            val status = when {
                items.all { it.expense.isPaid } -> InvoiceStatus.PAID
                closing.isAfter(today) -> InvoiceStatus.OPEN
                else -> InvoiceStatus.CLOSED
            }
            return InvoiceInfo(status, closing, BillingCalculator.dueDate(institution, month))
        }
    }
}
