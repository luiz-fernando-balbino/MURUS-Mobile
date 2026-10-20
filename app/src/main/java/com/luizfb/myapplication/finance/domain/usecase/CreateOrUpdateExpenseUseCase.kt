package com.luizfb.myapplication.finance.domain.usecase

import com.luizfb.myapplication.finance.domain.FinanceRepository
import com.luizfb.myapplication.finance.domain.model.AmountMode
import com.luizfb.myapplication.finance.domain.model.EntityKind
import com.luizfb.myapplication.finance.domain.model.ExpenseDraft
import java.util.UUID

/** Problemas de validação de um gasto; a UI traduz cada um. */
enum class ExpenseError {
    DESCRIPTION_EMPTY,
    DESCRIPTION_TOO_LONG,
    AMOUNT_INVALID,
    INSTITUTION_REQUIRED,
    INSTITUTION_INVALID,
    PERSON_INVALID,
    INSTALLMENTS_INVALID,
    FIRST_INSTALLMENT_INVALID,
}

sealed interface SaveExpenseResult {
    data class Saved(val groupId: String) : SaveExpenseResult
    data class Invalid(val errors: Set<ExpenseError>) : SaveExpenseResult
}

/**
 * Cria uma compra ou edita uma existente (inclusive transformando à vista em
 * parcelada, ou ajustando de `1/1` para `3/10`).
 *
 * Ao editar, todas as parcelas antigas são substituídas por um novo
 * `installmentGroupId` em uma única transação: meses que deixaram de ter
 * parcela são limpos e os novos meses são projetados. Parcelas que já estavam
 * pagas continuam pagas (pelo número da parcela).
 */
class CreateOrUpdateExpenseUseCase(
    private val repository: FinanceRepository,
    private val generateInstallments: GenerateFutureInstallmentsUseCase,
    private val todayProvider: TodayProvider = TodayProvider.System,
) {

    suspend operator fun invoke(draft: ExpenseDraft): SaveExpenseResult {
        val description = draft.description.trim()
        val errors = validate(draft.copy(description = description)).toMutableSet()

        val institution = draft.institutionId?.let { repository.getEntity(it) }
        if (draft.institutionId != null && (institution == null || !institution.kind.isPayer)) {
            errors += ExpenseError.INSTITUTION_INVALID
        }
        if (draft.personId != null) {
            val person = repository.getEntity(draft.personId)
            if (person == null || person.kind != EntityKind.PERSON) errors += ExpenseError.PERSON_INVALID
        }
        val amounts = installmentAmounts(draft)
        if (amounts == null) errors += ExpenseError.AMOUNT_INVALID
        if (errors.isNotEmpty() || institution == null || amounts == null) {
            return SaveExpenseResult.Invalid(errors)
        }

        val paidInstallments = draft.groupId
            ?.let { repository.getInstallmentGroup(it) }
            ?.filter { it.isPaid }
            ?.map { it.currentInstallment }
            ?.toSet()
            .orEmpty()

        val newGroupId = UUID.randomUUID().toString()
        val plan = generateInstallments.plan(
            groupId = newGroupId,
            description = description,
            totalAmountCents = amounts.sum(),
            installmentAmounts = amounts,
            purchaseDate = draft.purchaseDate,
            institution = institution,
            personId = draft.personId,
            firstInstallment = draft.firstInstallment,
            paidInstallments = paidInstallments,
        )
        repository.replaceInstallmentGroup(draft.groupId, plan.installments, plan.cycles, todayProvider.today())
        return SaveExpenseResult.Saved(newGroupId)
    }

    private fun installmentAmounts(draft: ExpenseDraft): List<Long>? {
        val count = draft.totalInstallments
        if (draft.amountCents <= 0 || count !in 1..MAX_INSTALLMENTS) return null
        return when (draft.amountMode) {
            AmountMode.TOTAL -> {
                // Cada parcela precisa ter ao menos 1 centavo.
                if (draft.amountCents < count) null
                else GenerateFutureInstallmentsUseCase.split(draft.amountCents, count)
            }
            AmountMode.PER_INSTALLMENT -> {
                if (draft.amountCents > MAX_TOTAL_CENTS / count) null
                else List(count) { draft.amountCents }
            }
        }
    }

    companion object {
        const val MAX_DESCRIPTION_LENGTH = 80
        const val MAX_INSTALLMENTS = 120
        const val MAX_TOTAL_CENTS = 99_999_999_999L

        /** Validação que não depende do banco (também usada pela UI para feedback imediato). */
        fun validate(draft: ExpenseDraft): Set<ExpenseError> = buildSet {
            val description = draft.description.trim()
            if (description.isEmpty()) add(ExpenseError.DESCRIPTION_EMPTY)
            if (description.length > MAX_DESCRIPTION_LENGTH) add(ExpenseError.DESCRIPTION_TOO_LONG)
            if (draft.amountCents <= 0 || draft.amountCents > MAX_TOTAL_CENTS) add(ExpenseError.AMOUNT_INVALID)
            if (draft.institutionId == null) add(ExpenseError.INSTITUTION_REQUIRED)
            if (draft.totalInstallments !in 1..MAX_INSTALLMENTS) add(ExpenseError.INSTALLMENTS_INVALID)
            if (draft.firstInstallment !in 1..draft.totalInstallments.coerceAtLeast(1)) {
                add(ExpenseError.FIRST_INSTALLMENT_INVALID)
            }
        }
    }
}
