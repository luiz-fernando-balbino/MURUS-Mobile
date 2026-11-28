package com.luizfb.myapplication.finance.domain

import com.luizfb.myapplication.finance.domain.model.Expense
import com.luizfb.myapplication.finance.domain.model.ExpenseDetails
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.model.InvoiceCycle
import com.luizfb.myapplication.finance.domain.model.MonthlyEntry
import com.luizfb.myapplication.finance.domain.model.MonthlyPersonTotal
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

/**
 * Contrato de persistência do módulo financeiro. A implementação (Room) fica
 * na camada de dados; os casos de uso dependem só desta interface.
 *
 * Toda operação que altera mais de uma linha é atômica.
 */
interface FinanceRepository {

    /** Todas as entidades, inclusive arquivadas (para exibir gastos antigos). */
    fun observeEntities(): Flow<List<FinancialEntity>>

    fun observeExpenses(month: YearMonth): Flow<List<ExpenseDetails>>

    fun observeInvoices(month: YearMonth): Flow<List<InvoiceCycle>>

    /** Total de cada responsável em cada mês de [from] até [to] (inclusive). */
    fun observeMonthlyTotals(from: YearMonth, to: YearMonth): Flow<List<MonthlyPersonTotal>>

    suspend fun getEntity(id: Long): FinancialEntity?

    suspend fun saveEntity(entity: FinancialEntity): Long

    suspend fun setEntityArchived(id: Long, archived: Boolean)

    suspend fun getInstallmentGroup(groupId: String): List<Expense>

    /**
     * Remove todas as parcelas de [replacedGroupId] (se informado), insere
     * [installments] e garante os [cycles] de fatura — tudo em uma transação.
     */
    suspend fun replaceInstallmentGroup(
        replacedGroupId: String?,
        installments: List<Expense>,
        cycles: List<InvoiceCycle>,
        today: LocalDate,
    )

    suspend fun deleteInstallmentGroup(groupId: String, today: LocalDate)

    /** Marca uma parcela e recalcula o status da fatura correspondente. */
    suspend fun setExpensePaid(expenseId: Long, paid: Boolean, today: LocalDate)

    /** Marca todas as parcelas do mês de uma instituição e atualiza a fatura. */
    suspend fun setInvoicePaid(institutionId: Long, month: YearMonth, paid: Boolean, today: LocalDate)

    /** Fecha manualmente a fatura (antes da data de corte). */
    suspend fun closeInvoice(institutionId: Long, month: YearMonth)

    /** Meses que têm parcelas cobradas na instituição. */
    suspend fun billedMonths(institutionId: Long): List<YearMonth>

    /** Cria ciclos inexistentes e atualiza datas dos ciclos ainda abertos. */
    suspend fun upsertInvoiceCycles(cycles: List<InvoiceCycle>)

    /** Fecha os ciclos abertos cuja data de corte já passou. Retorna quantos foram fechados. */
    suspend fun closeCyclesDueBy(today: LocalDate): Int

    // Rendas e investimentos

    fun observeMonthlyEntries(month: YearMonth): Flow<List<MonthlyEntry>>

    /**
     * Remove [replaced] (se informado) e insere [entries] — em uma transação. Se
     * [replaced] é recorrente, a série dele é encerrada ali: os meses seguintes
     * também saem e ela deixa de ser projetada; os anteriores ficam como histórico.
     */
    suspend fun replaceMonthlyEntries(replaced: MonthlyEntry?, entries: List<MonthlyEntry>)

    /** Último lançamento de cada série recorrente ainda ativa. */
    suspend fun recurringSeriesTails(): List<MonthlyEntry>

    suspend fun insertMonthlyEntries(entries: List<MonthlyEntry>)
}
