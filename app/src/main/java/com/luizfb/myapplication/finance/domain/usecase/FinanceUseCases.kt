package com.luizfb.myapplication.finance.domain.usecase

import com.luizfb.myapplication.finance.domain.FinanceRepository
import com.luizfb.myapplication.finance.domain.model.EntityKind
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import java.time.YearMonth

/** Casos de uso menores do módulo financeiro. */

class ObserveFinancialEntitiesUseCase(private val repository: FinanceRepository) {
    operator fun invoke(): Flow<List<FinancialEntity>> = repository.observeEntities()
}

class ToggleExpensePaidUseCase(
    private val repository: FinanceRepository,
    private val todayProvider: TodayProvider = TodayProvider.System,
) {
    suspend operator fun invoke(expenseId: Long, paid: Boolean) =
        repository.setExpensePaid(expenseId, paid, todayProvider.today())
}

class SetInvoicePaidUseCase(
    private val repository: FinanceRepository,
    private val todayProvider: TodayProvider = TodayProvider.System,
) {
    suspend operator fun invoke(institutionId: Long, month: YearMonth, paid: Boolean) =
        repository.setInvoicePaid(institutionId, month, paid, todayProvider.today())
}

class DeleteExpenseUseCase(
    private val repository: FinanceRepository,
    private val todayProvider: TodayProvider = TodayProvider.System,
) {
    /** Remove a compra inteira (todas as parcelas). */
    suspend operator fun invoke(groupId: String) = repository.deleteInstallmentGroup(groupId, todayProvider.today())
}

/**
 * Consolidação de ciclos: fecha as faturas cuja data de corte passou e projeta
 * os ciclos futuros de todos os cartões até o último mês com parcela ativa.
 * Executado ao abrir o módulo e após fechar uma fatura manualmente.
 */
class SyncInvoiceCyclesUseCase(
    private val repository: FinanceRepository,
    private val generateInstallments: GenerateFutureInstallmentsUseCase,
    private val todayProvider: TodayProvider = TodayProvider.System,
) {
    suspend operator fun invoke() {
        repository.observeEntities().first()
            .filter { it.hasBillingCycle }
            .forEach { generateInstallments.projectInvoiceCycles(it) }
        repository.closeCyclesDueBy(todayProvider.today())
    }
}

class CloseInvoiceUseCase(
    private val repository: FinanceRepository,
    private val syncInvoiceCycles: SyncInvoiceCyclesUseCase,
) {
    suspend operator fun invoke(institutionId: Long, month: YearMonth) {
        repository.closeInvoice(institutionId, month)
        syncInvoiceCycles()
    }
}

enum class EntityError { NAME_EMPTY, NAME_TOO_LONG, CLOSING_DAY_INVALID, DUE_DAY_INVALID, SAME_DAYS, COLOR_INVALID }

sealed interface SaveEntityResult {
    data class Saved(val id: Long) : SaveEntityResult
    data class Invalid(val errors: Set<EntityError>) : SaveEntityResult
}

/**
 * Cria ou edita uma instituição/pessoa. Ao mudar fechamento/vencimento de um
 * cartão, só as faturas ainda abertas são recalculadas — faturas fechadas e
 * pagas são histórico e não mudam.
 */
class SaveFinancialEntityUseCase(
    private val repository: FinanceRepository,
    private val generateInstallments: GenerateFutureInstallmentsUseCase,
) {
    suspend operator fun invoke(entity: FinancialEntity): SaveEntityResult {
        val normalized = entity.copy(
            name = entity.name.trim(),
            closingDay = entity.closingDay.takeIf { entity.kind == EntityKind.CARD },
            dueDay = entity.dueDay.takeIf { entity.kind == EntityKind.CARD },
            colorIndex = entity.colorIndex.takeIf { entity.kind == EntityKind.PERSON },
        )
        val errors = validate(normalized)
        if (errors.isNotEmpty()) return SaveEntityResult.Invalid(errors)
        val id = repository.saveEntity(normalized)
        generateInstallments.projectInvoiceCycles(normalized.copy(id = id))
        return SaveEntityResult.Saved(id)
    }

    companion object {
        const val MAX_NAME_LENGTH = 40

        fun validate(entity: FinancialEntity): Set<EntityError> = buildSet {
            val name = entity.name.trim()
            if (name.isEmpty()) add(EntityError.NAME_EMPTY)
            if (name.length > MAX_NAME_LENGTH) add(EntityError.NAME_TOO_LONG)
            if (entity.kind == EntityKind.CARD) {
                if (entity.closingDay !in 1..31) add(EntityError.CLOSING_DAY_INVALID)
                if (entity.dueDay !in 1..31) add(EntityError.DUE_DAY_INVALID)
                if (entity.closingDay != null && entity.closingDay == entity.dueDay) add(EntityError.SAME_DAYS)
            }
            if (entity.kind == EntityKind.PERSON && entity.colorIndex != null &&
                entity.colorIndex !in 0 until FinancialEntity.PERSON_COLOR_COUNT
            ) {
                add(EntityError.COLOR_INVALID)
            }
        }

        /**
         * Cor sugerida para uma nova pessoa: a primeira que nenhuma outra pessoa
         * ativa usa; se todas estiverem em uso, a menos usada.
         */
        fun suggestColor(entities: List<FinancialEntity>): Int {
            val used = entities
                .filter { it.kind == EntityKind.PERSON && !it.archived }
                .groupingBy { it.effectiveColorIndex }
                .eachCount()
            return (0 until FinancialEntity.PERSON_COLOR_COUNT).minBy { used[it] ?: 0 }
        }
    }
}

class SetEntityArchivedUseCase(private val repository: FinanceRepository) {
    suspend operator fun invoke(id: Long, archived: Boolean) = repository.setEntityArchived(id, archived)
}
