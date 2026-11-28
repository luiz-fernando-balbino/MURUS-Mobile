package com.luizfb.myapplication.finance.data

import com.luizfb.myapplication.finance.data.local.ExpenseRecord
import com.luizfb.myapplication.finance.data.local.ExpenseWithParties
import com.luizfb.myapplication.finance.data.local.FinanceDatabase
import com.luizfb.myapplication.finance.data.local.FinancialEntityRecord
import com.luizfb.myapplication.finance.data.local.InvoiceCycleRecord
import com.luizfb.myapplication.finance.data.local.MonthlyEntryRecord
import com.luizfb.myapplication.finance.domain.FinanceRepository
import com.luizfb.myapplication.finance.domain.model.Expense
import com.luizfb.myapplication.finance.domain.model.ExpenseDetails
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.model.InvoiceCycle
import com.luizfb.myapplication.finance.domain.model.MonthlyEntry
import com.luizfb.myapplication.finance.domain.model.MonthlyPersonTotal
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.YearMonth

/**
 * Implementação Room do [FinanceRepository]. Consultas reativas rodam fora da
 * main thread (o Room já usa seu executor; o mapeamento vai para [dispatcher]).
 */
class RoomFinanceRepository(
    private val database: FinanceDatabase,
    private val dispatcher: CoroutineDispatcher = Dispatchers.IO,
    private val clock: () -> Long = System::currentTimeMillis,
) : FinanceRepository {

    private val entityDao = database.entityDao()
    private val ledgerDao = database.ledgerDao()
    private val monthlyEntryDao = database.monthlyEntryDao()

    override fun observeEntities(): Flow<List<FinancialEntity>> = entityDao.observeAll()
        .map { list -> list.map { it.toDomain() } }
        .distinctUntilChanged()
        .flowOn(dispatcher)

    override fun observeExpenses(month: YearMonth): Flow<List<ExpenseDetails>> = ledgerDao.observeExpenses(month)
        .map { list -> list.map { it.toDomain() } }
        .distinctUntilChanged()
        .flowOn(dispatcher)

    override fun observeInvoices(month: YearMonth): Flow<List<InvoiceCycle>> = ledgerDao.observeInvoices(month)
        .map { list -> list.map { it.toDomain() } }
        .distinctUntilChanged()
        .flowOn(dispatcher)

    override fun observeMonthlyTotals(from: YearMonth, to: YearMonth): Flow<List<MonthlyPersonTotal>> =
        ledgerDao.observeMonthlyTotals(from, to)
            .map { list -> list.map { MonthlyPersonTotal(it.month, it.personId, it.totalCents) } }
            .distinctUntilChanged()
            .flowOn(dispatcher)

    override suspend fun getEntity(id: Long): FinancialEntity? = withContext(dispatcher) {
        entityDao.get(id)?.toDomain()
    }

    override suspend fun saveEntity(entity: FinancialEntity): Long = withContext(dispatcher) {
        val now = clock()
        if (entity.id == 0L) {
            entityDao.insert(entity.toRecord(createdAt = now, updatedAt = now))
        } else {
            val existing = entityDao.get(entity.id)
            entityDao.update(entity.toRecord(createdAt = existing?.createdAt ?: now, updatedAt = now))
            entity.id
        }
    }

    override suspend fun setEntityArchived(id: Long, archived: Boolean) = withContext(dispatcher) {
        entityDao.setArchived(id, archived, clock())
    }

    override suspend fun getInstallmentGroup(groupId: String): List<Expense> = withContext(dispatcher) {
        ledgerDao.getGroup(groupId).map { it.toDomain() }
    }

    override suspend fun replaceInstallmentGroup(
        replacedGroupId: String?,
        installments: List<Expense>,
        cycles: List<InvoiceCycle>,
        today: LocalDate,
    ) = withContext(dispatcher) {
        val now = clock()
        ledgerDao.replaceGroup(
            replacedGroupId = replacedGroupId,
            rows = installments.map { it.toRecord(now) },
            cycles = cycles.map { it.toRecord() },
            today = today,
        )
    }

    override suspend fun deleteInstallmentGroup(groupId: String, today: LocalDate) = withContext(dispatcher) {
        ledgerDao.deleteGroup(groupId, today)
    }

    override suspend fun setExpensePaid(expenseId: Long, paid: Boolean, today: LocalDate) = withContext(dispatcher) {
        ledgerDao.setExpensePaid(expenseId, paid, today, clock())
    }

    override suspend fun setInvoicePaid(institutionId: Long, month: YearMonth, paid: Boolean, today: LocalDate) =
        withContext(dispatcher) { ledgerDao.setInvoicePaid(institutionId, month, paid, today, clock()) }

    override suspend fun closeInvoice(institutionId: Long, month: YearMonth) = withContext(dispatcher) {
        ledgerDao.closeInvoice(institutionId, month)
    }

    override suspend fun billedMonths(institutionId: Long): List<YearMonth> = withContext(dispatcher) {
        ledgerDao.billedMonths(institutionId)
    }

    override suspend fun upsertInvoiceCycles(cycles: List<InvoiceCycle>) = withContext(dispatcher) {
        ledgerDao.upsertCycles(cycles.map { it.toRecord() })
    }

    override suspend fun closeCyclesDueBy(today: LocalDate): Int = withContext(dispatcher) {
        ledgerDao.closeCyclesDueBy(today)
    }

    override fun observeMonthlyEntries(month: YearMonth): Flow<List<MonthlyEntry>> =
        monthlyEntryDao.observeMonth(month)
            .map { list -> list.map { it.toDomain() } }
            .distinctUntilChanged()
            .flowOn(dispatcher)

    override suspend fun replaceMonthlyEntries(replaced: MonthlyEntry?, entries: List<MonthlyEntry>) =
        withContext(dispatcher) {
            val now = clock()
            monthlyEntryDao.replace(replaced?.toRecord(now), entries.map { it.toRecord(now) }, now)
        }

    override suspend fun recurringSeriesTails(): List<MonthlyEntry> = withContext(dispatcher) {
        monthlyEntryDao.recurringTails().map { it.toDomain() }
    }

    override suspend fun insertMonthlyEntries(entries: List<MonthlyEntry>) = withContext(dispatcher) {
        val now = clock()
        monthlyEntryDao.insert(entries.map { it.toRecord(now) })
    }
}

// region Mapeamento Room ↔ domínio

private fun FinancialEntityRecord.toDomain() = FinancialEntity(
    id = id,
    name = name,
    kind = kind,
    closingDay = closingDay,
    dueDay = dueDay,
    archived = archived,
    colorIndex = colorIndex,
)

private fun FinancialEntity.toRecord(createdAt: Long, updatedAt: Long) = FinancialEntityRecord(
    id = id,
    name = name,
    kind = kind,
    closingDay = closingDay,
    dueDay = dueDay,
    archived = archived,
    colorIndex = colorIndex,
    createdAt = createdAt,
    updatedAt = updatedAt,
)

private fun InvoiceCycleRecord.toDomain() = InvoiceCycle(
    id = id,
    institutionId = institutionId,
    month = month,
    closingDate = closingDate,
    dueDate = dueDate,
    status = status,
)

private fun InvoiceCycle.toRecord() = InvoiceCycleRecord(
    id = id,
    institutionId = institutionId,
    month = month,
    closingDate = closingDate,
    dueDate = dueDate,
    status = status,
)

private fun ExpenseRecord.toDomain() = Expense(
    id = id,
    installmentGroupId = installmentGroupId,
    description = description,
    totalAmountCents = totalAmountCents,
    installmentAmountCents = installmentAmountCents,
    purchaseDate = purchaseDate,
    institutionId = institutionId,
    personId = personId,
    currentInstallment = currentInstallment,
    totalInstallments = totalInstallments,
    billingMonth = billingMonth,
    isPaid = isPaid,
)

private fun Expense.toRecord(now: Long) = ExpenseRecord(
    id = id,
    installmentGroupId = installmentGroupId,
    description = description,
    totalAmountCents = totalAmountCents,
    installmentAmountCents = installmentAmountCents,
    purchaseDate = purchaseDate,
    institutionId = institutionId,
    personId = personId,
    currentInstallment = currentInstallment,
    totalInstallments = totalInstallments,
    billingMonth = billingMonth,
    isPaid = isPaid,
    createdAt = now,
    updatedAt = now,
)

private fun ExpenseWithParties.toDomain() = ExpenseDetails(
    expense = expense.toDomain(),
    institution = institution.toDomain(),
    person = person?.toDomain(),
)

private fun MonthlyEntryRecord.toDomain() = MonthlyEntry(
    id = id,
    seriesId = seriesId,
    description = description,
    amountCents = amountCents,
    kind = kind,
    month = month,
    isRecurring = isRecurring,
)

private fun MonthlyEntry.toRecord(now: Long) = MonthlyEntryRecord(
    id = id,
    seriesId = seriesId,
    description = description,
    amountCents = amountCents,
    kind = kind,
    month = month,
    isRecurring = isRecurring,
    createdAt = now,
    updatedAt = now,
)

// endregion
