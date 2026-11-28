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
import com.luizfb.myapplication.finance.domain.model.MonthlyEntry
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryDraft
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryKind
import com.luizfb.myapplication.finance.domain.model.MonthlyPersonTotal
import com.luizfb.myapplication.finance.domain.usecase.CreateOrUpdateExpenseUseCase
import com.luizfb.myapplication.finance.domain.usecase.DeleteMonthlyEntryUseCase
import com.luizfb.myapplication.finance.domain.usecase.EntityError
import com.luizfb.myapplication.finance.domain.usecase.ExpenseError
import com.luizfb.myapplication.finance.domain.usecase.ExtendRecurringEntriesUseCase
import com.luizfb.myapplication.finance.domain.usecase.GenerateFutureInstallmentsUseCase
import com.luizfb.myapplication.finance.domain.usecase.GetMonthlyFinancialSummaryUseCase
import com.luizfb.myapplication.finance.domain.usecase.GetSpendingHistoryUseCase
import com.luizfb.myapplication.finance.domain.usecase.MonthlyEntryError
import com.luizfb.myapplication.finance.domain.usecase.SaveEntityResult
import com.luizfb.myapplication.finance.domain.usecase.SaveExpenseResult
import com.luizfb.myapplication.finance.domain.usecase.SaveFinancialEntityUseCase
import com.luizfb.myapplication.finance.domain.usecase.SaveMonthlyEntryResult
import com.luizfb.myapplication.finance.domain.usecase.SaveMonthlyEntryUseCase
import com.luizfb.myapplication.finance.domain.usecase.TodayProvider
import com.luizfb.myapplication.finance.ui.niceTicks
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

class MonthlyBalanceTest {

    private val october = YearMonth.of(2026, 10)

    private fun expense(id: Long, cents: Long, person: FinancialEntity? = null) = ExpenseDetails(
        Expense(
            id = id, installmentGroupId = "g$id", description = "e$id", totalAmountCents = cents,
            installmentAmountCents = cents, purchaseDate = LocalDate.of(2026, 10, 1),
            institutionId = nubank.id, personId = person?.id, currentInstallment = 1,
            totalInstallments = 1, billingMonth = october, isPaid = false,
        ),
        nubank,
        person,
    )

    private fun entry(id: Long, cents: Long, kind: MonthlyEntryKind) = MonthlyEntry(
        id = id, seriesId = "s$id", description = "x$id", amountCents = cents, kind = kind,
        month = october, isRecurring = false,
    )

    @Test
    fun `matches the october spreadsheet`() {
        // Planilha "Finanças - Outubro": Salário R$ 2.000,00; gastos próprios R$ 945,83
        // (Nubank 680,91 + Mercado Livre 264,92); investimento R$ 150,00.
        // Gastos de outras pessoas (Mãe) não entram na renda final.
        val summary = GetMonthlyFinancialSummaryUseCase.summarize(
            month = october,
            expenses = listOf(expense(1, 68_091), expense(2, 26_492), expense(3, 5_000, person = mother)),
            invoices = emptyList(),
            today = LocalDate.of(2026, 10, 19),
            entries = listOf(
                entry(1, 200_000, MonthlyEntryKind.INCOME),
                entry(2, 15_000, MonthlyEntryKind.INVESTMENT),
            ),
        )
        assertEquals(200_000L, summary.incomeCents)
        assertEquals(15_000L, summary.investmentCents)
        assertEquals(94_583L, summary.ownCents)
        assertEquals(105_417L, summary.balanceCents) // Renda final: R$ 1.054,17
        assertEquals(90_417L, summary.netCents) // Saldo líquido: R$ 904,17
    }

    @Test
    fun `sums several incomes and lists incomes before investments`() {
        val summary = GetMonthlyFinancialSummaryUseCase.summarize(
            month = october,
            expenses = emptyList(),
            invoices = emptyList(),
            today = LocalDate.of(2026, 10, 19),
            entries = listOf(
                entry(1, 10_000, MonthlyEntryKind.INVESTMENT),
                entry(2, 30_000, MonthlyEntryKind.INCOME),
                entry(3, 200_000, MonthlyEntryKind.INCOME),
            ),
        )
        assertEquals(230_000L, summary.incomeCents)
        assertEquals(230_000L, summary.balanceCents)
        assertEquals(220_000L, summary.netCents)
        assertEquals(listOf(3L, 2L, 1L), summary.entries.map { it.id })
        assertFalse(summary.isEmpty) // só rendas, sem gastos, ainda mostra o resumo
        assertFalse(summary.hasExpenses)
    }

    @Test
    fun `negative balance when expenses exceed income`() {
        val summary = GetMonthlyFinancialSummaryUseCase.summarize(
            month = october,
            expenses = listOf(expense(1, 50_000)),
            invoices = emptyList(),
            today = LocalDate.of(2026, 10, 19),
            entries = listOf(entry(1, 20_000, MonthlyEntryKind.INVESTMENT)),
        )
        assertEquals(-50_000L, summary.balanceCents)
        assertEquals(-70_000L, summary.netCents)
    }

    @Test
    fun `use case combines expenses and entries of the month`() = runTest {
        val repo = FakeFinanceRepository()
        repo.monthlyEntries += entry(1, 200_000, MonthlyEntryKind.INCOME)
        repo.monthlyEntries += entry(2, 99_999, MonthlyEntryKind.INCOME).copy(month = october.plusMonths(1))
        val summary = GetMonthlyFinancialSummaryUseCase(repo, TodayProvider { LocalDate.of(2026, 10, 19) })(october).first()
        assertEquals(200_000L, summary.incomeCents)
    }
}

class MonthlyEntryUseCaseTest {

    private val today = TodayProvider { LocalDate.of(2026, 10, 19) }
    private val october = YearMonth.of(2026, 10)

    private fun salary(repeat: Boolean, editing: MonthlyEntry? = null, cents: Long = 200_000, month: YearMonth = october) =
        MonthlyEntryDraft(
            editing = editing,
            description = " Salário mensal ",
            amountCents = cents,
            kind = MonthlyEntryKind.INCOME,
            month = month,
            repeatMonthly = repeat,
        )

    @Test
    fun `one-off entry is saved only in its month`() = runTest {
        val repo = FakeFinanceRepository()
        val result = SaveMonthlyEntryUseCase(repo, today)(salary(repeat = false))
        assertTrue(result is SaveMonthlyEntryResult.Saved)
        assertEquals(1, repo.monthlyEntries.size)
        val saved = repo.monthlyEntries.single()
        assertEquals("Salário mensal", saved.description)
        assertEquals(october, saved.month)
        assertFalse(saved.isRecurring)
    }

    @Test
    fun `monthly salary is materialized twelve months ahead`() = runTest {
        val repo = FakeFinanceRepository()
        SaveMonthlyEntryUseCase(repo, today)(salary(repeat = true))
        assertEquals(13, repo.monthlyEntries.size) // outubro/26 até outubro/27
        assertEquals(YearMonth.of(2027, 10), repo.monthlyEntries.maxOf { it.month })
        assertEquals(1, repo.monthlyEntries.map { it.seriesId }.distinct().size)
        assertTrue(repo.monthlyEntries.all { it.isRecurring && it.amountCents == 200_000L })
    }

    @Test
    fun `editing a recurring entry changes it and the following months only`() = runTest {
        val repo = FakeFinanceRepository()
        val save = SaveMonthlyEntryUseCase(repo, today)
        save(salary(repeat = true))
        val december = repo.monthlyEntries.first { it.month == YearMonth.of(2026, 12) }

        save(salary(repeat = true, editing = december, cents = 250_000, month = december.month))

        assertEquals(13, repo.monthlyEntries.size)
        val byMonth = repo.monthlyEntries.associateBy { it.month }
        assertEquals(200_000L, byMonth.getValue(october).amountCents)
        assertEquals(200_000L, byMonth.getValue(YearMonth.of(2026, 11)).amountCents)
        assertEquals(250_000L, byMonth.getValue(YearMonth.of(2026, 12)).amountCents)
        assertEquals(250_000L, byMonth.getValue(YearMonth.of(2027, 10)).amountCents)
        // A parte antiga da série foi encerrada e não volta a ser projetada.
        assertFalse(byMonth.getValue(october).isRecurring)
        assertTrue(byMonth.getValue(YearMonth.of(2026, 12)).isRecurring)
    }

    @Test
    fun `editing a one-off entry keeps the rest untouched`() = runTest {
        val repo = FakeFinanceRepository()
        val save = SaveMonthlyEntryUseCase(repo, today)
        save(salary(repeat = false))
        save(salary(repeat = false, month = october.plusMonths(1)))
        val first = repo.monthlyEntries.first { it.month == october }

        save(salary(repeat = false, editing = first, cents = 123_456))

        assertEquals(2, repo.monthlyEntries.size)
        assertEquals(123_456L, repo.monthlyEntries.first { it.month == october }.amountCents)
    }

    @Test
    fun `deleting a recurring entry ends the series from that month`() = runTest {
        val repo = FakeFinanceRepository()
        SaveMonthlyEntryUseCase(repo, today)(salary(repeat = true))
        val january = repo.monthlyEntries.first { it.month == YearMonth.of(2027, 1) }

        DeleteMonthlyEntryUseCase(repo)(january)
        ExtendRecurringEntriesUseCase(repo, today)()

        assertEquals(listOf(october, october.plusMonths(1), october.plusMonths(2)), repo.monthlyEntries.map { it.month })
        assertTrue(repo.monthlyEntries.none { it.isRecurring })
    }

    @Test
    fun `recurring series keep being projected as months pass`() = runTest {
        val repo = FakeFinanceRepository()
        SaveMonthlyEntryUseCase(repo, today)(salary(repeat = true))
        SaveMonthlyEntryUseCase(repo, today)(salary(repeat = false).copy(description = "Bônus"))

        ExtendRecurringEntriesUseCase(repo, TodayProvider { LocalDate.of(2027, 3, 1) })()

        val salaries = repo.monthlyEntries.filter { it.isRecurring }
        assertEquals(18, salaries.size) // outubro/26 até março/28
        assertEquals(YearMonth.of(2028, 3), salaries.maxOf { it.month })
        assertEquals(1, repo.monthlyEntries.count { it.description == "Bônus" })

        // Rodar de novo não duplica nada.
        ExtendRecurringEntriesUseCase(repo, TodayProvider { LocalDate.of(2027, 3, 1) })()
        assertEquals(19, repo.monthlyEntries.size)
    }

    @Test
    fun `validation rejects empty description and invalid amounts`() = runTest {
        val repo = FakeFinanceRepository()
        val result = SaveMonthlyEntryUseCase(repo, today)(
            salary(repeat = true, cents = 0).copy(description = "  ")
        ) as SaveMonthlyEntryResult.Invalid
        assertEquals(setOf(MonthlyEntryError.DESCRIPTION_EMPTY, MonthlyEntryError.AMOUNT_INVALID), result.errors)
        assertTrue(repo.monthlyEntries.isEmpty())
    }
}

class PersonColorTest {

    private val father = FinancialEntity(id = 5, name = "Pai", kind = EntityKind.PERSON, colorIndex = 0)

    @Test
    fun `new person gets the first color nobody uses`() {
        // Mãe (id 3, sem cor salva) usa a cor derivada do id: índice 2.
        val people = listOf(nubank, mother, father)
        assertEquals(2, mother.effectiveColorIndex)
        assertEquals(1, SaveFinancialEntityUseCase.suggestColor(people))
        // Pessoas arquivadas liberam a cor.
        assertEquals(0, SaveFinancialEntityUseCase.suggestColor(listOf(father.copy(archived = true))))
    }

    @Test
    fun `when every color is taken the least used one is suggested`() {
        val people = (0 until FinancialEntity.PERSON_COLOR_COUNT).map {
            FinancialEntity(id = 10L + it, name = "P$it", kind = EntityKind.PERSON, colorIndex = it)
        } + FinancialEntity(id = 99, name = "Extra", kind = EntityKind.PERSON, colorIndex = 0)
        assertEquals(1, SaveFinancialEntityUseCase.suggestColor(people))
    }

    @Test
    fun `color is kept only for people and must be inside the palette`() = runTest {
        val repo = FakeFinanceRepository()
        val today = TodayProvider { LocalDate.of(2026, 11, 28) }
        val useCase = SaveFinancialEntityUseCase(repo, GenerateFutureInstallmentsUseCase(repo, today))

        useCase(nubank.copy(colorIndex = 3))
        assertNull(repo.savedEntities.last().colorIndex) // cartão não tem cor

        useCase(mother.copy(colorIndex = 4))
        assertEquals(4, repo.savedEntities.last().colorIndex)

        val invalid = useCase(mother.copy(colorIndex = FinancialEntity.PERSON_COLOR_COUNT)) as SaveEntityResult.Invalid
        assertEquals(setOf(EntityError.COLOR_INVALID), invalid.errors)
    }
}

class SpendingHistoryTest {

    private val father = FinancialEntity(id = 5, name = "Pai", kind = EntityKind.PERSON)

    @Test
    fun `window covers six months before and five after the center`() {
        val (from, to) = GetSpendingHistoryUseCase.window(YearMonth.of(2026, 11))
        assertEquals(YearMonth.of(2026, 5), from)
        assertEquals(YearMonth.of(2027, 4), to)
    }

    @Test
    fun `fills empty months and stacks people in a fixed order`() {
        val from = YearMonth.of(2026, 5)
        val to = YearMonth.of(2027, 4)
        val history = GetSpendingHistoryUseCase.build(
            from = from,
            to = to,
            totals = listOf(
                MonthlyPersonTotal(YearMonth.of(2026, 11), father.id, 30_000),
                MonthlyPersonTotal(YearMonth.of(2026, 11), null, 94_583),
                MonthlyPersonTotal(YearMonth.of(2026, 11), mother.id, 5_000),
                MonthlyPersonTotal(YearMonth.of(2027, 1), null, 12_000), // parcela futura
                MonthlyPersonTotal(YearMonth.of(2027, 6), null, 1_000_000), // fora da janela
            ),
            entities = listOf(nubank, mother, father),
        )
        assertEquals(12, history.months.size)
        assertEquals(from, history.months.first().month)
        assertEquals(to, history.months.last().month)
        // Você primeiro, depois as pessoas pelo cadastro — não pelo valor.
        assertEquals(listOf(null, mother, father), history.people)

        val november = history.months.first { it.month == YearMonth.of(2026, 11) }
        assertEquals(129_583L, november.totalCents)
        assertEquals(listOf(94_583L, 5_000L, 30_000L), november.segments.map { it.totalCents })
        assertEquals(0L, history.months.first { it.month == YearMonth.of(2026, 12) }.totalCents)
        assertEquals(129_583L, history.maxTotalCents)
        assertFalse(history.isEmpty)
    }

    @Test
    fun `use case reads the totals of the window`() = runTest {
        val repo = FakeFinanceRepository()
        val useCase = CreateOrUpdateExpenseUseCase(
            repo,
            GenerateFutureInstallmentsUseCase(repo) { LocalDate.of(2026, 11, 28) },
        )
        useCase(
            ExpenseDraft(
                description = "Geladeira",
                amountCents = 300_000,
                purchaseDate = LocalDate.of(2026, 11, 5),
                institutionId = nubank.id,
                personId = mother.id,
                totalInstallments = 10,
            )
        )
        val history = GetSpendingHistoryUseCase(repo)(YearMonth.of(2026, 11)).first()
        // Parcelas de nov/26 a abr/27 entram na janela (6 meses), as demais não.
        assertEquals(6, history.months.count { it.totalCents > 0 })
        assertEquals(listOf(mother), history.people)
    }

    @Test
    fun `axis ticks are round numbers covering the maximum`() {
        assertEquals(listOf(0L, 50_000L, 100_000L, 150_000L), niceTicks(129_583))
        assertEquals(listOf(0L, 100L), niceTicks(0))
        assertTrue(niceTicks(94_583).last() >= 94_583)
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
    val savedEntities = mutableListOf<FinancialEntity>()
    override suspend fun saveEntity(entity: FinancialEntity): Long {
        savedEntities += entity
        return entity.id
    }
    override fun observeMonthlyTotals(from: YearMonth, to: YearMonth): Flow<List<MonthlyPersonTotal>> =
        MutableStateFlow(
            expenses.filter { it.billingMonth in from..to }
                .groupBy { it.billingMonth to it.personId }
                .map { (key, list) -> MonthlyPersonTotal(key.first, key.second, list.sumOf { it.installmentAmountCents }) }
        )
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

    val monthlyEntries = mutableListOf<MonthlyEntry>()

    override fun observeMonthlyEntries(month: YearMonth): Flow<List<MonthlyEntry>> =
        MutableStateFlow(monthlyEntries.filter { it.month == month })
    override suspend fun replaceMonthlyEntries(replaced: MonthlyEntry?, entries: List<MonthlyEntry>) {
        when {
            replaced == null -> Unit
            replaced.isRecurring -> {
                monthlyEntries.removeAll { it.seriesId == replaced.seriesId && it.month >= replaced.month }
                monthlyEntries.replaceAll { if (it.seriesId == replaced.seriesId) it.copy(isRecurring = false) else it }
            }
            else -> monthlyEntries.removeAll { it.id == replaced.id }
        }
        insertMonthlyEntries(entries)
    }
    override suspend fun recurringSeriesTails() = monthlyEntries
        .filter { it.isRecurring }
        .groupBy { it.seriesId }
        .map { (_, list) -> list.maxBy { it.month } }
    override suspend fun insertMonthlyEntries(entries: List<MonthlyEntry>) {
        monthlyEntries += entries.map { it.copy(id = nextId++) }
        monthlyEntries.sortBy { it.month }
    }
}
