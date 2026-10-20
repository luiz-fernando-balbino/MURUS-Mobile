package com.luizfb.myapplication.finance.domain.usecase

import com.luizfb.myapplication.finance.domain.BillingCalculator
import com.luizfb.myapplication.finance.domain.FinanceRepository
import com.luizfb.myapplication.finance.domain.model.Expense
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.model.InvoiceCycle
import com.luizfb.myapplication.finance.domain.model.InvoiceStatus
import java.time.LocalDate
import java.time.YearMonth

/** Fonte da data atual, injetável para testes. */
fun interface TodayProvider {
    fun today(): LocalDate

    companion object {
        val System = TodayProvider { LocalDate.now() }
    }
}

/**
 * Gera as parcelas de uma compra e projeta os ciclos de fatura até o último mês
 * com parcela ativa.
 *
 * A parcela `k` é cobrada `k - 1` meses depois do mês de cobrança da compra
 * (que respeita o fechamento do cartão — veja [BillingCalculator]).
 */
class GenerateFutureInstallmentsUseCase(
    private val repository: FinanceRepository,
    private val todayProvider: TodayProvider = TodayProvider.System,
) {

    data class Plan(val installments: List<Expense>, val cycles: List<InvoiceCycle>)

    /**
     * Planeja as parcelas `firstInstallment..totalInstallments`.
     *
     * @param installmentAmounts valor de cada parcela (índice 0 = parcela 1).
     * @param paidInstallments parcelas que já estavam pagas (preservadas ao editar).
     */
    fun plan(
        groupId: String,
        description: String,
        totalAmountCents: Long,
        installmentAmounts: List<Long>,
        purchaseDate: LocalDate,
        institution: FinancialEntity,
        personId: Long?,
        firstInstallment: Int,
        paidInstallments: Set<Int> = emptySet(),
    ): Plan {
        val totalInstallments = installmentAmounts.size
        require(firstInstallment in 1..totalInstallments) { "Invalid first installment" }
        val firstBillingMonth = BillingCalculator.billingMonth(institution, purchaseDate)

        val installments = (firstInstallment..totalInstallments).map { number ->
            Expense(
                installmentGroupId = groupId,
                description = description,
                totalAmountCents = totalAmountCents,
                installmentAmountCents = installmentAmounts[number - 1],
                purchaseDate = purchaseDate,
                institutionId = institution.id,
                personId = personId,
                currentInstallment = number,
                totalInstallments = totalInstallments,
                billingMonth = firstBillingMonth.plusMonths((number - 1).toLong()),
                isPaid = number in paidInstallments,
            )
        }
        val cycles = cyclesFor(institution, installments.map { it.billingMonth })
        return Plan(installments, cycles)
    }

    /**
     * Garante os ciclos de fatura de todos os meses com parcelas cadastradas no
     * cartão (meses passados, atual e projeções futuras).
     */
    suspend fun projectInvoiceCycles(institution: FinancialEntity) {
        if (!institution.hasBillingCycle) return
        val months = repository.billedMonths(institution.id)
        if (months.isNotEmpty()) repository.upsertInvoiceCycles(cyclesFor(institution, months))
    }

    private fun cyclesFor(institution: FinancialEntity, months: Collection<YearMonth>): List<InvoiceCycle> {
        if (!institution.hasBillingCycle) return emptyList()
        val today = todayProvider.today()
        return months.distinct().map { month ->
            val closing = BillingCalculator.closingDate(institution, month)
            InvoiceCycle(
                institutionId = institution.id,
                month = month,
                closingDate = closing,
                dueDate = BillingCalculator.dueDate(institution, month),
                status = if (closing.isAfter(today)) InvoiceStatus.OPEN else InvoiceStatus.CLOSED,
            )
        }
    }

    companion object {
        /**
         * Divide [totalCents] em [count] parcelas sem perder centavos: a diferença
         * do arredondamento vai para a primeira parcela, como fazem os cartões.
         */
        fun split(totalCents: Long, count: Int): List<Long> {
            require(count >= 1 && totalCents >= 0)
            val base = totalCents / count
            val remainder = totalCents - base * count
            return List(count) { index -> if (index == 0) base + remainder else base }
        }
    }
}
