package com.luizfb.myapplication.finance.ui

import com.luizfb.myapplication.ui.components.ShapeSmall
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.luizfb.myapplication.R
import com.luizfb.myapplication.finance.domain.model.ExpenseDetails
import com.luizfb.myapplication.finance.domain.model.InvoiceStatus
import com.luizfb.myapplication.finance.domain.model.MonthlyEntry
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryKind
import com.luizfb.myapplication.finance.domain.usecase.InstitutionSummary
import com.luizfb.myapplication.finance.domain.usecase.MonthlySummary
import com.luizfb.myapplication.finance.domain.usecase.PersonSummary
import com.luizfb.myapplication.finance.ui.components.FinanceFormatter
import com.luizfb.myapplication.finance.ui.components.InvoiceStatusChip
import com.luizfb.myapplication.finance.ui.components.PaidToggle
import com.luizfb.myapplication.finance.ui.components.PersonDot
import com.luizfb.myapplication.finance.ui.components.personColor
import com.luizfb.myapplication.finance.ui.components.labelRes
import com.luizfb.myapplication.finance.ui.components.rememberFinanceFormatter
import com.luizfb.myapplication.ui.components.MurusButton
import com.luizfb.myapplication.ui.components.ShapeLarge
import com.luizfb.myapplication.ui.components.ShapeMedium
import com.luizfb.myapplication.ui.components.Panel
import com.luizfb.myapplication.ui.components.MurusIcons
import com.luizfb.myapplication.ui.components.SlotIcon
import com.luizfb.myapplication.ui.components.bottomScrim
import com.luizfb.myapplication.ui.components.panel
import com.luizfb.myapplication.ui.connection.TextAction
import com.luizfb.myapplication.ui.theme.HairlineStrong
import com.luizfb.myapplication.ui.theme.FinanceBalance
import com.luizfb.myapplication.ui.theme.FinanceIncome
import com.luizfb.myapplication.ui.theme.FinanceInvestment
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusNavy
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.StatusBad
import com.luizfb.myapplication.ui.theme.StatusLimited
import java.time.YearMonth

private val BUTTON_AREA = 96.dp

@Composable
fun FinanceScreen(viewModel: FinanceViewModel, contentPadding: PaddingValues) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    FinanceScreenContent(state = state, contentPadding = contentPadding, onIntent = viewModel::onIntent)
}

@Composable
private fun FinanceScreenContent(
    state: FinanceUiState,
    contentPadding: PaddingValues,
    onIntent: (FinanceIntent) -> Unit,
) {
    val formatter = rememberFinanceFormatter()
    val snackbar = remember { SnackbarHostState() }

    state.message?.let { message ->
        val text = stringResource(message.textRes())
        LaunchedEffect(message) {
            snackbar.showSnackbar(text)
            onIntent(FinanceIntent.MessageShown)
        }
    }

    Box(Modifier.fillMaxSize()) {
        val listState = rememberLazyListState()
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(
                start = 20.dp,
                end = 20.dp,
                top = 12.dp,
                bottom = contentPadding.calculateBottomPadding() + BUTTON_AREA,
            ),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item(key = "header", contentType = "header") {
                Header(onManageEntities = { onIntent(FinanceIntent.ShowEntities) })
            }
            item(key = "month", contentType = "month") {
                MonthSelector(
                    month = state.month,
                    currentMonth = state.currentMonth,
                    formatter = formatter,
                    onIntent = onIntent,
                )
            }

            val summary = state.summary
            when {
                summary == null -> item(key = "loading", contentType = "loading") {
                    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = MurusCyan)
                    }
                }
                else -> {
                    if (summary.isEmpty) {
                        item(key = "empty", contentType = "empty") {
                            EmptyState(onShowChart = { onIntent(FinanceIntent.ShowChart) })
                        }
                    } else {
                        item(key = "summary", contentType = "summary") {
                            SummaryCard(summary, formatter, onShowChart = { onIntent(FinanceIntent.ShowChart) })
                        }
                    }
                    item(key = "entries-title", contentType = "section-title") {
                        EntriesTitle(onAdd = { onIntent(FinanceIntent.NewEntry(MonthlyEntryKind.INCOME)) })
                    }
                    if (summary.entries.isEmpty()) {
                        item(key = "entries-empty", contentType = "entries-empty") {
                            EntriesEmpty(onIntent)
                        }
                    }
                    items(
                        items = summary.entries,
                        key = { "entry-${it.id}" },
                        contentType = { "entry" },
                    ) { entry ->
                        EntryRow(entry, formatter, onIntent)
                    }
                    summary.institutions.forEach { institution ->
                        item(key = "inst-${institution.institution.id}", contentType = "institution") {
                            InstitutionHeader(institution, formatter, onIntent)
                        }
                        items(
                            items = institution.items,
                            key = { "exp-${it.expense.id}" },
                            contentType = { "expense" },
                        ) { details ->
                            ExpenseRow(details, formatter, onIntent)
                        }
                    }
                    if (summary.hasExpenses) {
                        item(key = "people-title", contentType = "section-title") {
                            SectionTitle(stringResource(R.string.finance_by_person_title))
                        }
                    }
                    items(
                        items = summary.people,
                        key = { "person-${it.person?.id ?: 0}" },
                        contentType = { "person" },
                    ) { person ->
                        PersonRow(person, formatter)
                    }
                }
            }
        }

        Box(
            Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(contentPadding.calculateBottomPadding() + BUTTON_AREA)
                .bottomScrim()
        )
        MurusButton(
            text = stringResource(R.string.finance_add_expense),
            onClick = { onIntent(FinanceIntent.NewExpense) },
            iconRes = MurusIcons.ActionAddExpense,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + 12.dp)
                .widthIn(min = 180.dp),
        )
        SnackbarHost(
            hostState = snackbar,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = contentPadding.calculateBottomPadding() + BUTTON_AREA),
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = ShapeMedium,
                containerColor = MurusNavy,
                contentColor = MurusOnDark,
            )
        }
    }

    state.expenseEditor?.let { editor ->
        ExpenseEditorSheet(editor = editor, state = state, formatter = formatter, onIntent = onIntent)
    }
    state.entryEditor?.let { editor ->
        MonthlyEntryEditorSheet(editor = editor, formatter = formatter, onIntent = onIntent)
    }
    state.chart?.let { chart ->
        SpendingChartSheet(chart = chart, currentMonth = state.currentMonth, formatter = formatter, onIntent = onIntent)
    }
    if (state.entitiesSheetVisible) {
        EntitiesSheet(state = state, onIntent = onIntent)
    }
}

private fun FinanceMessage.textRes(): Int = when (this) {
    FinanceMessage.EXPENSE_SAVED -> R.string.finance_msg_expense_saved
    FinanceMessage.EXPENSE_DELETED -> R.string.finance_msg_expense_deleted
    FinanceMessage.ENTRY_SAVED -> R.string.finance_msg_entry_saved
    FinanceMessage.ENTRY_DELETED -> R.string.finance_msg_entry_deleted
    FinanceMessage.ENTITY_SAVED -> R.string.finance_msg_entity_saved
    FinanceMessage.GENERIC_ERROR -> R.string.finance_msg_generic_error
}

@Composable
private fun Header(onManageEntities: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(R.string.finance_title),
            style = MaterialTheme.typography.headlineSmall,
            color = MurusOnDark,
            modifier = Modifier
                .weight(1f)
                .semantics { heading() },
        )
        TextAction(stringResource(R.string.finance_manage_entities), MurusCyan, onManageEntities)
    }
}

@Composable
private fun MonthSelector(
    month: YearMonth,
    currentMonth: YearMonth,
    formatter: FinanceFormatter,
    onIntent: (FinanceIntent) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .panel(shape = ShapeSmall)
            .padding(4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MonthArrow("‹", stringResource(R.string.finance_month_previous)) { onIntent(FinanceIntent.PreviousMonth) }
        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(formatter.monthYear(month), style = MaterialTheme.typography.titleMedium, color = MurusOnDark)
            val tag = when {
                month.isAfter(currentMonth) -> R.string.finance_month_projection
                month.isBefore(currentMonth) -> R.string.finance_month_history
                else -> null
            }
            tag?.let {
                Text(
                    text = stringResource(it),
                    style = MaterialTheme.typography.labelSmall,
                    color = MurusCyan,
                    modifier = Modifier
                        .clip(CircleShape)
                        .clickable(role = Role.Button) { onIntent(FinanceIntent.CurrentMonth) }
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                )
            }
        }
        MonthArrow("›", stringResource(R.string.finance_month_next)) { onIntent(FinanceIntent.NextMonth) }
    }
}

@Composable
private fun MonthArrow(symbol: String, label: String, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, style = MaterialTheme.typography.headlineSmall, color = MurusCyan)
    }
}

@Composable
private fun SummaryCard(summary: MonthlySummary, formatter: FinanceFormatter, onShowChart: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), shape = ShapeLarge) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.finance_total_month),
                    style = MaterialTheme.typography.labelSmall,
                    color = MurusOnDarkMuted,
                    modifier = Modifier.weight(1f),
                )
                ChartButton(onShowChart)
            }
            Text(
                formatter.money(summary.totalCents),
                style = MaterialTheme.typography.displayLarge.copy(fontWeight = FontWeight.Normal),
                color = MurusOnDark,
                maxLines = 1,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SummaryValue(R.string.finance_paid, formatter.money(summary.paidCents), Modifier.weight(1f))
                SummaryValue(R.string.finance_pending, formatter.money(summary.pendingCents), Modifier.weight(1f))
                SummaryValue(R.string.finance_third_party, formatter.money(summary.thirdPartyCents), Modifier.weight(1f))
            }
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(HairlineStrong)
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                SummaryValue(R.string.finance_income, formatter.money(summary.incomeCents), Modifier.weight(1f), FinanceIncome)
                SummaryValue(
                    R.string.finance_investment,
                    formatter.money(summary.investmentCents),
                    Modifier.weight(1f),
                    FinanceInvestment,
                )
                SummaryValue(
                    label = R.string.finance_balance,
                    value = formatter.money(summary.balanceCents),
                    modifier = Modifier.weight(1f),
                    color = if (summary.balanceCents < 0) StatusBad else FinanceBalance,
                )
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.finance_net),
                        style = MaterialTheme.typography.labelSmall,
                        color = MurusOnDarkMuted,
                    )
                    Text(
                        stringResource(R.string.finance_net_hint),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MurusOnDarkMuted,
                    )
                }
                Text(
                    formatter.money(summary.netCents),
                    style = MaterialTheme.typography.headlineSmall,
                    color = if (summary.netCents < 0) StatusBad else MurusOnDark,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Ícone de gráfico, alvo de toque de 48dp, que abre os gastos por mês. */
@Composable
private fun ChartButton(onClick: () -> Unit) {
    val label = stringResource(R.string.finance_chart_open)
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        SlotIcon(MurusIcons.FinanceChart, tint = MurusCyan, size = 22.dp)
    }
}

@Composable
private fun SummaryValue(label: Int, value: String, modifier: Modifier = Modifier, color: Color = MurusOnDark) {
    Column(modifier) {
        Text(stringResource(label), style = MaterialTheme.typography.labelSmall, color = MurusOnDarkMuted, maxLines = 1)
        Text(value, style = MaterialTheme.typography.titleMedium, color = color, maxLines = 1)
    }
}

@Composable
private fun EntriesTitle(onAdd: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(R.string.finance_entries_title),
            style = MaterialTheme.typography.titleMedium,
            color = MurusOnDark,
            modifier = Modifier
                .weight(1f)
                .padding(start = 4.dp)
                .semantics { heading() },
        )
        TextAction(stringResource(R.string.finance_add_entry), MurusCyan, onAdd)
    }
}

@Composable
private fun EntriesEmpty(onIntent: (FinanceIntent) -> Unit) {
    Panel(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                stringResource(R.string.finance_entries_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MurusOnDarkMuted,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                TextAction(stringResource(R.string.finance_add_investment), MurusOnDarkMuted) {
                    onIntent(FinanceIntent.NewEntry(MonthlyEntryKind.INVESTMENT))
                }
                TextAction(stringResource(R.string.finance_add_income), MurusCyan) {
                    onIntent(FinanceIntent.NewEntry(MonthlyEntryKind.INCOME))
                }
            }
        }
    }
}

@Composable
private fun EntryRow(entry: MonthlyEntry, formatter: FinanceFormatter, onIntent: (FinanceIntent) -> Unit) {
    val isIncome = entry.kind == MonthlyEntryKind.INCOME
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .panel()
            .clickable { onIntent(FinanceIntent.EditEntry(entry)) }
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                entry.description,
                style = MaterialTheme.typography.bodyLarge,
                color = MurusOnDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val details = buildList {
                add(stringResource(entry.kind.labelRes()))
                if (entry.isRecurring) add(stringResource(R.string.entry_repeat_monthly))
            }
            Text(
                details.joinToString(" · "),
                style = MaterialTheme.typography.bodyMedium,
                color = MurusOnDarkMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            stringResource(
                if (isIncome) R.string.finance_amount_positive else R.string.finance_amount_negative,
                formatter.money(entry.amountCents),
            ),
            style = MaterialTheme.typography.titleMedium,
            color = if (isIncome) FinanceIncome else FinanceInvestment,
        )
    }
}

@Composable
private fun InstitutionHeader(
    summary: InstitutionSummary,
    formatter: FinanceFormatter,
    onIntent: (FinanceIntent) -> Unit,
) {
    val institution = summary.institution
    Panel(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp),
        shape = ShapeLarge,
    ) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        institution.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MurusOnDark,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    val invoice = summary.invoice
                    Text(
                        text = if (invoice != null) {
                            stringResource(
                                R.string.finance_invoice_dates,
                                formatter.dayMonth(invoice.closingDate),
                                formatter.dayMonth(invoice.dueDate),
                            )
                        } else {
                            stringResource(institution.kind.labelRes())
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = MurusOnDarkMuted,
                    )
                }
                summary.invoice?.let { InvoiceStatusChip(it.status) }
            }
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    formatter.money(summary.totalCents),
                    style = MaterialTheme.typography.headlineSmall,
                    color = MurusOnDark,
                    modifier = Modifier.weight(1f),
                )
                if (summary.pendingCents > 0 && summary.pendingCents != summary.totalCents) {
                    Text(
                        stringResource(R.string.finance_pending_value, formatter.money(summary.pendingCents)),
                        style = MaterialTheme.typography.bodyMedium,
                        color = StatusLimited,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End), modifier = Modifier.fillMaxWidth()) {
                if (summary.invoice?.status == InvoiceStatus.OPEN) {
                    TextAction(stringResource(R.string.finance_close_invoice), MurusOnDarkMuted) {
                        onIntent(FinanceIntent.CloseInvoice(institution.id))
                    }
                }
                val allPaid = summary.allPaid
                TextAction(
                    text = stringResource(if (allPaid) R.string.finance_mark_invoice_unpaid else R.string.finance_mark_invoice_paid),
                    color = MurusCyan,
                ) { onIntent(FinanceIntent.SetInvoicePaid(institution.id, !allPaid)) }
            }
        }
    }
}

@Composable
private fun ExpenseRow(details: ExpenseDetails, formatter: FinanceFormatter, onIntent: (FinanceIntent) -> Unit) {
    val expense = details.expense
    val paidLabel = stringResource(
        if (expense.isPaid) R.string.finance_mark_unpaid_a11y else R.string.finance_mark_paid_a11y,
        expense.description,
    )
    val personColor = details.person.personColor()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .panel()
            .personStripe(personColor)
            .clickable { onIntent(FinanceIntent.EditExpense(expense.installmentGroupId)) }
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        PaidToggle(
            paid = expense.isPaid,
            onToggle = { onIntent(FinanceIntent.SetExpensePaid(expense.id, it)) },
            accessibilityLabel = paidLabel,
            modifier = Modifier.padding(start = 4.dp),
        )
        Column(
            Modifier
                .weight(1f)
                .padding(vertical = 10.dp)
                .alpha(if (expense.isPaid) 0.55f else 1f),
        ) {
            Text(
                expense.description,
                style = MaterialTheme.typography.bodyLarge,
                color = MurusOnDark,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val details2 = buildList {
                add(details.person?.name ?: stringResource(R.string.finance_owner_you))
                if (expense.totalInstallments > 1) {
                    add(stringResource(R.string.finance_installment, expense.currentInstallment, expense.totalInstallments))
                }
                add(formatter.dayMonth(expense.purchaseDate))
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonDot(personColor)
                Spacer(Modifier.width(6.dp))
                Text(
                    details2.joinToString(" · "),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MurusOnDarkMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Text(
            formatter.money(expense.installmentAmountCents),
            style = MaterialTheme.typography.titleMedium,
            color = if (expense.isPaid) MurusOnDarkMuted else MurusOnDark,
        )
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MurusOnDark,
        modifier = Modifier
            .padding(top = 16.dp, start = 4.dp)
            .semantics { heading() },
    )
}

@Composable
private fun PersonRow(person: PersonSummary, formatter: FinanceFormatter) {
    val color = person.person.personColor()
    Box(Modifier.fillMaxWidth().panel().personStripe(color)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonDot(color, size = 10.dp)
                Spacer(Modifier.width(8.dp))
                Text(
                    person.person?.name ?: stringResource(R.string.finance_owner_you),
                    style = MaterialTheme.typography.titleMedium,
                    color = MurusOnDark,
                    modifier = Modifier.weight(1f),
                )
                Text(formatter.money(person.totalCents), style = MaterialTheme.typography.titleMedium, color = MurusOnDark)
            }
            Text(
                person.byInstitution.joinToString(" · ") { (institution, cents) -> "${institution.name} ${formatter.money(cents)}" },
                style = MaterialTheme.typography.bodyMedium,
                color = MurusOnDarkMuted,
            )
            if (person.pendingCents > 0) {
                Text(
                    stringResource(R.string.finance_pending_value, formatter.money(person.pendingCents)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = StatusLimited,
                )
            }
        }
    }
}

@Composable
private fun EmptyState(onShowChart: () -> Unit) {
    Panel(Modifier.fillMaxWidth(), shape = ShapeLarge) {
        Column(
            Modifier
                .fillMaxWidth()
                .padding(28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            SlotIcon(MurusIcons.FinanceEmpty, tint = MurusCyan, size = 32.dp)
            Text(stringResource(R.string.finance_empty_title), style = MaterialTheme.typography.titleMedium, color = MurusOnDark)
            Text(stringResource(R.string.finance_empty_desc), style = MaterialTheme.typography.bodyMedium, color = MurusOnDarkMuted)
            TextAction(stringResource(R.string.finance_chart_open), MurusCyan, onShowChart)
        }
    }
}

/** Faixa vertical fina na borda esquerda, na cor do responsável pelo gasto. */
private fun Modifier.personStripe(color: Color): Modifier = drawBehind {
    drawRect(color, size = Size(3.dp.toPx(), size.height))
}
