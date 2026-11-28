package com.luizfb.myapplication.finance.domain.usecase

import com.luizfb.myapplication.finance.domain.FinanceRepository
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.model.MonthlyPersonTotal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import java.time.YearMonth

/** Parte do gasto de um mês que é de um responsável. [person] `null` = o próprio usuário. */
data class SpendingSegment(val person: FinancialEntity?, val totalCents: Long)

/** Gastos de um mês, separados por responsável na ordem de [SpendingHistory.people]. */
data class MonthSpending(val month: YearMonth, val segments: List<SpendingSegment>) {
    val totalCents: Long get() = segments.sumOf { it.totalCents }
}

/**
 * Gastos mês a mês de uma janela de meses (passados, atual e projeções das
 * parcelas futuras).
 *
 * @property people responsáveis com gasto na janela, em ordem fixa: o próprio
 *   usuário (`null`) primeiro e depois as pessoas pelo cadastro. A ordem não muda
 *   com o valor, para que cada um fique sempre na mesma posição das barras.
 */
data class SpendingHistory(
    val months: List<MonthSpending>,
    val people: List<FinancialEntity?>,
) {
    val maxTotalCents: Long get() = months.maxOfOrNull { it.totalCents } ?: 0L
    val isEmpty: Boolean get() = maxTotalCents == 0L
}

/** Histórico de gastos para o gráfico de barras, reativo como o resumo do mês. */
class GetSpendingHistoryUseCase(private val repository: FinanceRepository) {

    /** Janela de [MONTHS_BEFORE] meses antes de [center] até [MONTHS_AFTER] depois. */
    operator fun invoke(center: YearMonth): Flow<SpendingHistory> {
        val (from, to) = window(center)
        return combine(repository.observeMonthlyTotals(from, to), repository.observeEntities()) { totals, entities ->
            build(from, to, totals, entities)
        }
    }

    companion object {
        const val MONTHS_BEFORE = 6L
        const val MONTHS_AFTER = 5L

        fun window(center: YearMonth): Pair<YearMonth, YearMonth> =
            center.minusMonths(MONTHS_BEFORE) to center.plusMonths(MONTHS_AFTER)

        fun build(
            from: YearMonth,
            to: YearMonth,
            totals: List<MonthlyPersonTotal>,
            entities: List<FinancialEntity>,
        ): SpendingHistory {
            val entitiesById = entities.associateBy { it.id }
            // Pessoa removida/inexistente conta como o próprio usuário, como na tela do mês.
            fun personOf(total: MonthlyPersonTotal) = total.personId?.let(entitiesById::get)

            val inWindow = totals.filter { !it.month.isBefore(from) && !it.month.isAfter(to) && it.totalCents != 0L }
            val people = inWindow
                .map { personOf(it) }
                .distinct()
                .sortedWith(compareBy<FinancialEntity?> { it != null }.thenBy { it?.id ?: 0L })

            val byMonth = inWindow.groupBy { it.month }
            val months = SaveMonthlyEntryUseCase.monthsBetween(from, to).map { month ->
                val rows = byMonth[month].orEmpty()
                MonthSpending(
                    month = month,
                    segments = people.map { person ->
                        SpendingSegment(person, rows.filter { personOf(it) == person }.sumOf { it.totalCents })
                    },
                )
            }
            return SpendingHistory(months, people)
        }
    }
}
