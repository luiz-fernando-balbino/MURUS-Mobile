package com.luizfb.myapplication.finance.domain.usecase

import com.luizfb.myapplication.finance.domain.FinanceRepository
import com.luizfb.myapplication.finance.domain.model.MonthlyEntry
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryDraft
import java.time.YearMonth
import java.util.UUID

/** Problemas de validação de uma renda/investimento; a UI traduz cada um. */
enum class MonthlyEntryError { DESCRIPTION_EMPTY, DESCRIPTION_TOO_LONG, AMOUNT_INVALID }

sealed interface SaveMonthlyEntryResult {
    data class Saved(val seriesId: String) : SaveMonthlyEntryResult
    data class Invalid(val errors: Set<MonthlyEntryError>) : SaveMonthlyEntryResult
}

/**
 * Cria ou edita uma renda/investimento. Com "repetir todo mês", os lançamentos
 * são materializados do mês escolhido até [MONTHS_AHEAD] meses à frente do mês
 * atual; [ExtendRecurringEntriesUseCase] mantém essa janela com o passar do tempo.
 *
 * Editar um lançamento recorrente altera esse mês e os seguintes; os meses
 * anteriores continuam como estavam (histórico). Um lançamento avulso é só ele.
 */
class SaveMonthlyEntryUseCase(
    private val repository: FinanceRepository,
    private val todayProvider: TodayProvider = TodayProvider.System,
) {

    suspend operator fun invoke(draft: MonthlyEntryDraft): SaveMonthlyEntryResult {
        val description = draft.description.trim()
        val errors = validate(draft)
        if (errors.isNotEmpty()) return SaveMonthlyEntryResult.Invalid(errors)

        val seriesId = UUID.randomUUID().toString()
        val lastMonth = if (draft.repeatMonthly) horizon(todayProvider) else draft.month
        val entries = monthsBetween(draft.month, maxOf(draft.month, lastMonth)).map { month ->
            MonthlyEntry(
                seriesId = seriesId,
                description = description,
                amountCents = draft.amountCents,
                kind = draft.kind,
                month = month,
                isRecurring = draft.repeatMonthly,
            )
        }
        repository.replaceMonthlyEntries(draft.editing, entries)
        return SaveMonthlyEntryResult.Saved(seriesId)
    }

    companion object {
        const val MAX_DESCRIPTION_LENGTH = 80
        const val MAX_AMOUNT_CENTS = CreateOrUpdateExpenseUseCase.MAX_TOTAL_CENTS

        /** Meses projetados à frente do mês atual para lançamentos recorrentes. */
        const val MONTHS_AHEAD = 12L

        fun validate(draft: MonthlyEntryDraft): Set<MonthlyEntryError> = buildSet {
            val description = draft.description.trim()
            if (description.isEmpty()) add(MonthlyEntryError.DESCRIPTION_EMPTY)
            if (description.length > MAX_DESCRIPTION_LENGTH) add(MonthlyEntryError.DESCRIPTION_TOO_LONG)
            if (draft.amountCents <= 0 || draft.amountCents > MAX_AMOUNT_CENTS) add(MonthlyEntryError.AMOUNT_INVALID)
        }

        internal fun horizon(todayProvider: TodayProvider): YearMonth =
            YearMonth.from(todayProvider.today()).plusMonths(MONTHS_AHEAD)

        internal fun monthsBetween(first: YearMonth, last: YearMonth): List<YearMonth> =
            generateSequence(first) { it.plusMonths(1) }.takeWhile { !it.isAfter(last) }.toList()
    }
}

class DeleteMonthlyEntryUseCase(private val repository: FinanceRepository) {
    /** Remove o lançamento e, se for recorrente, também os meses seguintes da série. */
    suspend operator fun invoke(entry: MonthlyEntry) = repository.replaceMonthlyEntries(entry, emptyList())
}

/**
 * Estende as séries recorrentes até [SaveMonthlyEntryUseCase.MONTHS_AHEAD] meses
 * à frente do mês atual, copiando o último lançamento de cada série. Executado
 * ao abrir o módulo, junto com a consolidação das faturas.
 */
class ExtendRecurringEntriesUseCase(
    private val repository: FinanceRepository,
    private val todayProvider: TodayProvider = TodayProvider.System,
) {
    suspend operator fun invoke() {
        val horizon = SaveMonthlyEntryUseCase.horizon(todayProvider)
        val missing = repository.recurringSeriesTails().flatMap { tail ->
            SaveMonthlyEntryUseCase.monthsBetween(tail.month.plusMonths(1), horizon)
                .map { month -> tail.copy(id = 0, month = month) }
        }
        if (missing.isNotEmpty()) repository.insertMonthlyEntries(missing)
    }
}
