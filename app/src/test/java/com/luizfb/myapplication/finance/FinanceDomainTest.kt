package com.luizfb.myapplication.finance

import com.luizfb.myapplication.finance.domain.BillingCalculator
import com.luizfb.myapplication.finance.domain.FinanceRepository
import com.luizfb.myapplication.finance.domain.MoneyParser
import com.luizfb.myapplication.finance.domain.model.AmountMode
import com.luizfb.myapplication.finance.domain.model.EntityKind
import com.luizfb.myapplication.finance.domain.model.Expense
import com.luizfb.myapplication.finance.domain.model.ExpenseDetails
import com.luizfb.myapplication.finance.domain.model.ExpenseDraft
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.model.InvoiceCycle
import com.luizfb.myapplication.finance.domain.model.InvoiceStatus
import com.luizfb.myapplication.finance.domain.usecase.CreateOrUpdateExpenseUseCase
import com.luizfb.myapplication.finance.domain.usecase.ExpenseError
import com.luizfb.myapplication.finance.domain.usecase.GenerateFutureInstallmentsUseCase
import com.luizfb.myapplication.finance.domain.usecase.GetMonthlyFinancialSummaryUseCase
import com.luizfb.myapplication.finance.domain.usecase.SaveExpenseResult
import com.luizfb.myapplication.finance.domain.usecase.TodayProvider
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

private val nubank = FinancialEntity(id = 1, name = "Nubank", kind = EntityKind.CARD, closingDay = 20, dueDay = 27)
private val mother = FinancialEntity(id = 3, name = "Mãe", kind = EntityKind.PERSON)
private val pix = FinancialEntity(id = 4, name = "Pix", kind = EntityKind.ACCOUNT)

class BillingCalculatorTest {

    @Test
    fun `purchase before closing day goes to this month bill`() {
        assertEquals(YearMonth.of(2026, 10), BillingCalculator.billingMonth(nubank, LocalDate.of(2026, 10, 10)))
    }

    @Test
    fun `purchase on or after closing day goes to next bill`() {
        assertEquals(YearMonth.of(2026, 11), BillingCalculator.billingMonth(nubank, LocalDate.of(2026, 10, 20)))
        assertEquals(YearMonth.of(2026, 11), BillingCalculator.billingMonth(nubank, LocalDate.of(2026, 10, 31)))
    }

    @Test
    fun `due day before closing day means bill is due the month after closing`() {
        val card = nubank.copy(closingDay = 28, dueDay = 5)
        // Fecha 28/out, vence 05/nov → fatura de novembro
        assertEquals(YearMonth.of(2026, 11), BillingCalculator.billingMonth(card, LocalDate.of(2026, 10, 10)))
        assertEquals(LocalDate.of(2026, 10, 28), BillingCalculator.closingDate(card, YearMonth.of(2026, 11)))
        assertEquals(LocalDate.of(2026, 11, 5), BillingCalculator.dueDate(card, YearMonth.of(2026, 11)))
    }

    @Test
    fun `days beyond month length are clamped`() {
        val card = nubank.copy(closingDay = 31, dueDay = 10)
        assertEquals(LocalDate.of(2027, 2, 28), BillingCalculator.closingDate(card, YearMonth.of(2027, 3)))
    }

    @Test
    fun `accounts without bill use purchase month`() {
        assertEquals(YearMonth.of(2026, 10), BillingCalculator.billingMonth(pix, LocalDate.of(2026, 10, 25)))
    }
}

class MoneyParserTest {

    @Test
    fun `parses brazilian and international formats`() {
        // "23,99" foi ignorado pela planilha de outubro por estar como texto.
        assertEquals(2399L, MoneyParser.parseCents("23,99"))
        assertEquals(2399L, MoneyParser.parseCents("23.99"))
        assertEquals(123456L, MoneyParser.parseCents("1.234,56"))
        assertEquals(123456L, MoneyParser.parseCents("1,234.56"))
        assertEquals(200000L, MoneyParser.parseCents("R$ 2.000,00"))
        assertEquals(5000L, MoneyParser.parseCents("50"))
        assertEquals(1250L, MoneyParser.parseCents("12,5"))
        assertEquals(123400L, MoneyParser.parseCents("1.234"))
    }

    @Test
    fun `rejects invalid input`() {
        assertNull(MoneyParser.parseCents(""))
        assertNull(MoneyParser.parseCents("abc"))
        assertNull(MoneyParser.parseCents("-10"))
        assertNull(MoneyParser.parseCents("0,123"))
    }
}

class InstallmentPlanTest {

    private val today = TodayProvider { LocalDate.of(2026, 10, 19) }
    private val generator = GenerateFutureInstallmentsUseCase(FakeFinanceRepository(), today)

    @Test
    fun `split keeps every cent and puts remainder on first installment`() {
        assertEquals(listOf(3334L, 3333L, 3333L), GenerateFutureInstallmentsUseCase.split(10_000, 3))
    }

    @Test
    fun `installments are spread over consecutive bills with projected cycles`() {
        val plan = generator.plan(
            groupId = "g",
            description = "TV",
            totalAmountCents = 300_000,
            installmentAmounts = GenerateFutureInstallmentsUseCase.split(300_000, 10),
            purchaseDate = LocalDate.of(2026, 8, 25), // após o fechamento → fatura de setembro
            institution = nubank,
            personId = null,
            firstInstallment = 3,
        )
        assertEquals((3..10).toList(), plan.installments.map { it.currentInstallment })
        assertEquals(YearMonth.of(2026, 11), plan.installments.first().billingMonth) // 3/10
        assertEquals(YearMonth.of(2027, 6), plan.installments.last().billingMonth) // 10/10
        assertEquals(8, plan.cycles.size)
        assertEquals(InvoiceStatus.OPEN, plan.cycles.first().status)
    }
}

class CreateOrUpdateExpenseUseCaseTest {

    private val today = TodayProvider { LocalDate.of(2026, 10, 19) }

    @Test
    fun `converting a cash purchase into 3 of 10 regenerates the group`() = runTest {
        val repo = FakeFinanceRepository()
        val useCase = CreateOrUpdateExpenseUseCase(repo, GenerateFutureInstallmentsUseCase(repo, today), today)

        val created = useCase(
            ExpenseDraft(
                description = "Notebook",
                amountCents = 500_000,
                purchaseDate = LocalDate.of(2026, 8, 5),
                institutionId = nubank.id,
                personId = null,
            )
        ) as SaveExpenseResult.Saved
        assertEquals(1, repo.expenses.size)

        val edited = useCase(
            ExpenseDraft(
                groupId = created.groupId,
                description = "Notebook",
                amountCents = 500_000,
                purchaseDate = LocalDate.of(2026, 8, 5),
                institutionId = nubank.id,
                personId = mother.id,
                firstInstallment = 3,
                totalInstallments = 10,
            )
        ) as SaveExpenseResult.Saved

        assertNotEquals(created.groupId, edited.groupId)
        assertEquals(8, repo.expenses.size)
        assertTrue(repo.expenses.all { it.installmentGroupId == edited.groupId && it.personId == mother.id })
        assertEquals(YearMonth.of(2026, 10), repo.expenses.first { it.currentInstallment == 3 }.billingMonth)
        assertEquals(50_000L, repo.expenses.first().installmentAmountCents)
    }

    @Test
    fun `per installment amount multiplies total`() = runTest {
        val repo = FakeFinanceRepository()
        val useCase = CreateOrUpdateExpenseUseCase(repo, GenerateFutureInstallmentsUseCase(repo, today), today)
        useCase(
            ExpenseDraft(
                description = "Curso",
                amountCents = 9_990,
                amountMode = AmountMode.PER_INSTALLMENT,
                purchaseDate = LocalDate.of(2026, 10, 1),
                institutionId = nubank.id,
                personId = null,
                totalInstallments = 12,
            )
        )
        assertEquals(12, repo.expenses.size)
        assertTrue(repo.expenses.all { it.totalAmountCents == 119_880L && it.installmentAmountCents == 9_990L })
    }

    @Test
    fun `validation rejects bad input and wrong entity kinds`() = runTest {
        val repo = FakeFinanceRepository()
        val useCase = CreateOrUpdateExpenseUseCase(repo, GenerateFutureInstallmentsUseCase(repo, today), today)
        val result = useCase(
            ExpenseDraft(
                description = " ",
                amountCents = 0,
                purchaseDate = LocalDate.of(2026, 10, 1),
                institutionId = mother.id, // pessoa não pode ser pagadora
                personId = nubank.id, // cartão não pode ser responsável
            )
        ) as SaveExpenseResult.Invalid
        assertTrue(ExpenseError.DESCRIPTION_EMPTY in result.errors)
        assertTrue(ExpenseError.AMOUNT_INVALID in result.errors)
        assertTrue(ExpenseError.INSTITUTION_INVALID in result.errors)
        assertTrue(ExpenseError.PERSON_INVALID in result.errors)
        assertTrue(repo.expenses.isEmpty())
    }
}

class MonthlySummaryTest {

    @Test
    fun `groups by institution and person, separating third party amounts`() {
        val month = YearMonth.of(2026, 10)
        fun expense(id: Long, cents: Long, institution: FinancialEntity, person: FinancialEntity?, paid: Boolean) =
            ExpenseDetails(
                Expense(
                    id = id, installmentGroupId = "g$id", description = "e$id", totalAmountCents = cents,
                    installmentAmountCents = cents, purchaseDate = LocalDate.of(2026, 10, 1),
                    institutionId = institution.id, personId = person?.id, currentInstallment = 1,
                    totalInstallments = 1, billingMonth = month, isPaid = paid,
                ),
                institution,
                person,
            )
        val summary = GetMonthlyFinancialSummaryUseCase.summarize(
            month = month,
            expenses = listOf(
                expense(1, 10_000, nubank, null, paid = true),
                expense(2, 9_999, nubank, mother, paid = false),
                expense(3, 5_000, pix, null, paid = false),
            ),
            invoices = emptyList(),
            today = LocalDate.of(2026, 10, 19),
        )
        assertEquals(24_999L, summary.totalCents)
        assertEquals(10_000L, summary.paidCents)
        assertEquals(9_999L, summary.thirdPartyCents)
        assertEquals(listOf("Nubank", "Pix"), summary.institutions.map { it.institution.name })
        assertEquals(InvoiceStatus.OPEN, summary.institutions.first().invoice?.status)
        assertNull(summary.institutions.last().invoice)
        assertNull(summary.people.first().person) // o próprio usuário primeiro
        assertEquals(15_000L, summary.people.first().totalCents)
    }
}

/** Repositório em memória para testar os casos de uso sem banco. */
private class FakeFinanceRepository : FinanceRepository {
    private val entities = MutableStateFlow(listOf(nubank, mother, pix))
    val expenses = mutableListOf<Expense>()
    private val cycles = mutableListOf<InvoiceCycle>()
    private var nextId = 1L

    override fun observeEntities(): Flow<List<FinancialEntity>> = entities
    override fun observeExpenses(month: YearMonth): Flow<List<ExpenseDetails>> = entities.map { list ->
        expenses.filter { it.billingMonth == month }.map { e ->
            ExpenseDetails(e, list.first { it.id == e.institutionId }, list.firstOrNull { it.id == e.personId })
        }
    }
    override fun observeInvoices(month: YearMonth): Flow<List<InvoiceCycle>> = MutableStateFlow(cycles.filter { it.month == month })
    override suspend fun getEntity(id: Long) = entities.value.firstOrNull { it.id == id }
    override suspend fun saveEntity(entity: FinancialEntity) = entity.id
    override suspend fun setEntityArchived(id: Long, archived: Boolean) = Unit
    override suspend fun getInstallmentGroup(groupId: String) = expenses.filter { it.installmentGroupId == groupId }
    override suspend fun replaceInstallmentGroup(
        replacedGroupId: String?,
        installments: List<Expense>,
        cycles: List<InvoiceCycle>,
        today: LocalDate,
    ) {
        if (replacedGroupId != null) expenses.removeAll { it.installmentGroupId == replacedGroupId }
        expenses += installments.map { it.copy(id = nextId++) }
        upsertInvoiceCycles(cycles)
    }
    override suspend fun deleteInstallmentGroup(groupId: String, today: LocalDate) {
        expenses.removeAll { it.installmentGroupId == groupId }
    }
    override suspend fun setExpensePaid(expenseId: Long, paid: Boolean, today: LocalDate) = Unit
    override suspend fun setInvoicePaid(institutionId: Long, month: YearMonth, paid: Boolean, today: LocalDate) = Unit
    override suspend fun closeInvoice(institutionId: Long, month: YearMonth) = Unit
    override suspend fun billedMonths(institutionId: Long) =
        expenses.filter { it.institutionId == institutionId }.map { it.billingMonth }.distinct()
    override suspend fun upsertInvoiceCycles(cycles: List<InvoiceCycle>) {
        cycles.forEach { c ->
            if (this.cycles.none { it.institutionId == c.institutionId && it.month == c.month }) this.cycles += c
        }
    }
    override suspend fun closeCyclesDueBy(today: LocalDate) = 0
}
