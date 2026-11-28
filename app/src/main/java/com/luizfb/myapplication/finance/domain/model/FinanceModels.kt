package com.luizfb.myapplication.finance.domain.model

import java.time.LocalDate
import java.time.YearMonth

/**
 * Modelos de domínio do módulo financeiro. Não dependem de Room nem de Android:
 * o banco é um detalhe de implementação da camada de dados.
 *
 * Valores monetários são sempre centavos em [Long] — nunca Float/Double.
 */

/** Tipo da entidade financeira. */
enum class EntityKind {
    /** Cartão de crédito: tem fatura com fechamento e vencimento. */
    CARD,

    /** Conta/carteira sem fatura (débito, Pix, dinheiro): o gasto cai no mês da compra. */
    ACCOUNT,

    /** Pessoa/responsável (Mãe, Pai…): associada a gastos feitos em cartões/contas. */
    PERSON;

    val isPayer: Boolean get() = this != PERSON
}

data class FinancialEntity(
    val id: Long = 0,
    val name: String,
    val kind: EntityKind,
    /** Dia em que a fatura fecha e a próxima abre (cartões). */
    val closingDay: Int? = null,
    /** Dia de vencimento da fatura (cartões). */
    val dueDay: Int? = null,
    val archived: Boolean = false,
    /**
     * Cor da pessoa (índice na paleta de [PERSON_COLOR_COUNT] cores da UI).
     * Só pessoas têm cor; `null` = ainda não escolhida.
     */
    val colorIndex: Int? = null,
) {
    val hasBillingCycle: Boolean
        get() = kind == EntityKind.CARD && closingDay != null && dueDay != null

    /** Cor exibida: a escolhida ou, para pessoas antigas sem cor, uma fixa derivada do id. */
    val effectiveColorIndex: Int
        get() = colorIndex ?: (id - 1).mod(PERSON_COLOR_COUNT.toLong()).toInt()

    companion object {
        /** Tamanho da paleta de cores de pessoas (a UI define as cores). */
        const val PERSON_COLOR_COUNT = 7
    }
}

/** Soma das parcelas de um responsável em um mês. [personId] `null` = o próprio usuário. */
data class MonthlyPersonTotal(
    val month: YearMonth,
    val personId: Long?,
    val totalCents: Long,
)

enum class InvoiceStatus { OPEN, CLOSED, PAID }

/** Ciclo de fatura de um cartão. [month] é o mês de referência (mês do vencimento). */
data class InvoiceCycle(
    val id: Long = 0,
    val institutionId: Long,
    val month: YearMonth,
    val closingDate: LocalDate,
    val dueDate: LocalDate,
    val status: InvoiceStatus,
)

/**
 * Uma parcela de um gasto. Compras à vista são `1/1`.
 * Todas as parcelas de uma mesma compra compartilham [installmentGroupId].
 */
data class Expense(
    val id: Long = 0,
    val installmentGroupId: String,
    val description: String,
    val totalAmountCents: Long,
    val installmentAmountCents: Long,
    val purchaseDate: LocalDate,
    val institutionId: Long,
    /** Responsável pelo gasto; `null` = o próprio usuário. */
    val personId: Long?,
    val currentInstallment: Int,
    val totalInstallments: Int,
    /** Mês em que a parcela é cobrada (mês da fatura, para cartões). */
    val billingMonth: YearMonth,
    val isPaid: Boolean,
)

/** Parcela com as entidades relacionadas já resolvidas. */
data class ExpenseDetails(
    val expense: Expense,
    val institution: FinancialEntity,
    val person: FinancialEntity?,
)

/** Tipo de um lançamento mensal fora dos cartões. */
enum class MonthlyEntryKind {
    /** Salário e outras rendas: entram no saldo do mês. */
    INCOME,

    /** Valor guardado/investido no mês: sai do saldo líquido. */
    INVESTMENT,
}

/**
 * Renda ou investimento de um mês. Lançamentos recorrentes ("todo mês") são
 * materializados à frente, um por mês, todos com o mesmo [seriesId] — como as
 * parcelas de uma compra.
 */
data class MonthlyEntry(
    val id: Long = 0,
    val seriesId: String,
    val description: String,
    val amountCents: Long,
    val kind: MonthlyEntryKind,
    val month: YearMonth,
    /** `true` enquanto a série continua sendo projetada para os próximos meses. */
    val isRecurring: Boolean,
)

/**
 * Dados de entrada para criar ou editar um lançamento mensal.
 *
 * Editar substitui o lançamento [editing] e, se ele for recorrente, também os
 * meses seguintes da série; os meses anteriores ficam como histórico.
 *
 * @property editing lançamento existente sendo editado, ou `null` para criar.
 */
data class MonthlyEntryDraft(
    val editing: MonthlyEntry? = null,
    val description: String,
    val amountCents: Long,
    val kind: MonthlyEntryKind,
    val month: YearMonth,
    val repeatMonthly: Boolean = false,
)

/** Como o valor digitado deve ser interpretado. */
enum class AmountMode { TOTAL, PER_INSTALLMENT }

/**
 * Dados de entrada para criar ou editar uma compra.
 *
 * @property groupId compra existente sendo editada, ou `null` para criar.
 * @property firstInstallment primeira parcela a registrar. Ex.: `3` com
 *   [totalInstallments] `10` registra as parcelas 3/10 até 10/10 — útil para
 *   compras feitas antes de começar a usar o app.
 */
data class ExpenseDraft(
    val groupId: String? = null,
    val description: String,
    val amountCents: Long,
    val amountMode: AmountMode = AmountMode.TOTAL,
    val purchaseDate: LocalDate,
    val institutionId: Long?,
    val personId: Long?,
    val firstInstallment: Int = 1,
    val totalInstallments: Int = 1,
)
