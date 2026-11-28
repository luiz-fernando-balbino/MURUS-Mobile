package com.luizfb.myapplication.finance.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.YearMonth

@Dao
interface FinancialEntityDao {

    @Query("SELECT * FROM financial_entities ORDER BY archived, kind, name COLLATE NOCASE")
    fun observeAll(): Flow<List<FinancialEntityRecord>>

    @Query("SELECT * FROM financial_entities WHERE id = :id")
    suspend fun get(id: Long): FinancialEntityRecord?

    @Insert
    suspend fun insert(record: FinancialEntityRecord): Long

    @Update
    suspend fun update(record: FinancialEntityRecord)

    @Query("UPDATE financial_entities SET archived = :archived, updated_at = :now WHERE id = :id")
    suspend fun setArchived(id: Long, archived: Boolean, now: Long)
}

/**
 * Lançamentos e faturas. As operações que tocam várias linhas ou tabelas são
 * métodos `@Transaction`: ou tudo é gravado, ou nada.
 */
@Dao
abstract class LedgerDao {

    // region Leitura

    @Transaction
    @Query(
        """
        SELECT * FROM expenses
        WHERE billing_month = :month
        ORDER BY purchase_date DESC, id DESC
        """
    )
    abstract fun observeExpenses(month: YearMonth): Flow<List<ExpenseWithParties>>

    @Query(
        """
        SELECT billing_month AS month, person_id, SUM(installment_amount_cents) AS total_cents
        FROM expenses
        WHERE billing_month BETWEEN :from AND :to
        GROUP BY billing_month, person_id
        """
    )
    abstract fun observeMonthlyTotals(from: YearMonth, to: YearMonth): Flow<List<MonthlyPersonTotalRow>>

    @Query("SELECT * FROM invoice_cycles WHERE month = :month")
    abstract fun observeInvoices(month: YearMonth): Flow<List<InvoiceCycleRecord>>

    @Query("SELECT * FROM expenses WHERE installment_group_id = :groupId ORDER BY current_installment")
    abstract suspend fun getGroup(groupId: String): List<ExpenseRecord>

    @Query("SELECT * FROM expenses WHERE id = :id")
    abstract suspend fun getExpense(id: Long): ExpenseRecord?

    @Query("SELECT DISTINCT billing_month FROM expenses WHERE institution_id = :institutionId")
    abstract suspend fun billedMonths(institutionId: Long): List<YearMonth>

    // endregion

    // region Escrita básica

    @Insert
    protected abstract suspend fun insertExpenses(rows: List<ExpenseRecord>)

    @Query("DELETE FROM expenses WHERE installment_group_id = :groupId")
    protected abstract suspend fun deleteGroupRows(groupId: String): Int

    @Query("UPDATE expenses SET is_paid = :paid, updated_at = :now WHERE id = :id")
    protected abstract suspend fun updateExpensePaid(id: Long, paid: Boolean, now: Long)

    @Query(
        """
        UPDATE expenses SET is_paid = :paid, updated_at = :now
        WHERE institution_id = :institutionId AND billing_month = :month
        """
    )
    protected abstract suspend fun updateInvoiceExpensesPaid(institutionId: Long, month: YearMonth, paid: Boolean, now: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    protected abstract suspend fun insertCyclesIgnoringExisting(cycles: List<InvoiceCycleRecord>)

    @Query(
        """
        UPDATE invoice_cycles SET closing_date = :closingDate, due_date = :dueDate
        WHERE institution_id = :institutionId AND month = :month AND status = 'OPEN'
        """
    )
    protected abstract suspend fun updateOpenCycleDates(
        institutionId: Long,
        month: YearMonth,
        closingDate: LocalDate,
        dueDate: LocalDate,
    )

    /**
     * Recalcula o status de uma fatura: PAGA quando todas as parcelas estão pagas;
     * caso contrário FECHADA (corte passou ou fechada manualmente) ou ABERTA.
     */
    @Query(
        """
        UPDATE invoice_cycles SET status = CASE
            WHEN (SELECT COUNT(*) FROM expenses e
                  WHERE e.institution_id = :institutionId AND e.billing_month = :month) > 0
             AND (SELECT COUNT(*) FROM expenses e
                  WHERE e.institution_id = :institutionId AND e.billing_month = :month AND e.is_paid = 0) = 0
                THEN 'PAID'
            WHEN status = 'CLOSED' OR closing_date <= :today THEN 'CLOSED'
            ELSE 'OPEN'
        END
        WHERE institution_id = :institutionId AND month = :month
        """
    )
    protected abstract suspend fun refreshInvoiceStatus(institutionId: Long, month: YearMonth, today: LocalDate)

    @Query(
        """
        UPDATE invoice_cycles SET status = 'CLOSED'
        WHERE institution_id = :institutionId AND month = :month AND status = 'OPEN'
        """
    )
    abstract suspend fun closeInvoice(institutionId: Long, month: YearMonth)

    @Query("UPDATE invoice_cycles SET status = 'CLOSED' WHERE status = 'OPEN' AND closing_date <= :today")
    abstract suspend fun closeCyclesDueBy(today: LocalDate): Int

    // endregion

    // region Operações atômicas

    @Transaction
    open suspend fun upsertCycles(cycles: List<InvoiceCycleRecord>) {
        insertCyclesIgnoringExisting(cycles)
        cycles.forEach { updateOpenCycleDates(it.institutionId, it.month, it.closingDate, it.dueDate) }
    }

    /**
     * Substitui uma compra parcelada inteira: apaga as parcelas antigas, insere as
     * novas, projeta os ciclos e recalcula o status de todas as faturas afetadas
     * (as antigas, que perderam parcelas, e as novas).
     */
    @Transaction
    open suspend fun replaceGroup(
        replacedGroupId: String?,
        rows: List<ExpenseRecord>,
        cycles: List<InvoiceCycleRecord>,
        today: LocalDate,
    ) {
        val previous = replacedGroupId?.let { getGroup(it) }.orEmpty()
        if (replacedGroupId != null) deleteGroupRows(replacedGroupId)
        insertExpenses(rows)
        upsertCycles(cycles)
        (previous + rows)
            .map { it.institutionId to it.billingMonth }
            .distinct()
            .forEach { (institutionId, month) -> refreshInvoiceStatus(institutionId, month, today) }
    }

    @Transaction
    open suspend fun deleteGroup(groupId: String, today: LocalDate) {
        val previous = getGroup(groupId)
        deleteGroupRows(groupId)
        previous
            .map { it.institutionId to it.billingMonth }
            .distinct()
            .forEach { (institutionId, month) -> refreshInvoiceStatus(institutionId, month, today) }
    }

    @Transaction
    open suspend fun setExpensePaid(id: Long, paid: Boolean, today: LocalDate, now: Long) {
        val expense = getExpense(id) ?: return
        updateExpensePaid(id, paid, now)
        refreshInvoiceStatus(expense.institutionId, expense.billingMonth, today)
    }

    @Transaction
    open suspend fun setInvoicePaid(institutionId: Long, month: YearMonth, paid: Boolean, today: LocalDate, now: Long) {
        updateInvoiceExpensesPaid(institutionId, month, paid, now)
        refreshInvoiceStatus(institutionId, month, today)
    }

    // endregion
}

/** Rendas e investimentos mensais. */
@Dao
abstract class MonthlyEntryDao {

    @Query("SELECT * FROM monthly_entries WHERE month = :month ORDER BY kind, amount_cents DESC, id")
    abstract fun observeMonth(month: YearMonth): Flow<List<MonthlyEntryRecord>>

    /** Última linha de cada série recorrente. */
    @Query(
        """
        SELECT * FROM monthly_entries AS m
        WHERE m.is_recurring = 1
          AND m.month = (SELECT MAX(month) FROM monthly_entries WHERE series_id = m.series_id)
        """
    )
    abstract suspend fun recurringTails(): List<MonthlyEntryRecord>

    @Insert
    abstract suspend fun insert(rows: List<MonthlyEntryRecord>)

    @Query("DELETE FROM monthly_entries WHERE id = :id")
    protected abstract suspend fun deleteById(id: Long)

    @Query("DELETE FROM monthly_entries WHERE series_id = :seriesId AND month >= :fromMonth")
    protected abstract suspend fun deleteSeriesFrom(seriesId: String, fromMonth: YearMonth)

    @Query("UPDATE monthly_entries SET is_recurring = 0, updated_at = :now WHERE series_id = :seriesId")
    protected abstract suspend fun stopSeries(seriesId: String, now: Long)

    /** Veja [com.luizfb.myapplication.finance.domain.FinanceRepository.replaceMonthlyEntries]. */
    @Transaction
    open suspend fun replace(replaced: MonthlyEntryRecord?, rows: List<MonthlyEntryRecord>, now: Long) {
        when {
            replaced == null -> Unit
            replaced.isRecurring -> {
                deleteSeriesFrom(replaced.seriesId, replaced.month)
                stopSeries(replaced.seriesId, now)
            }
            else -> deleteById(replaced.id)
        }
        if (rows.isNotEmpty()) insert(rows)
    }
}
