package com.luizfb.myapplication.finance.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.R
import com.luizfb.myapplication.finance.domain.model.AmountMode
import com.luizfb.myapplication.finance.domain.usecase.CreateOrUpdateExpenseUseCase
import com.luizfb.myapplication.finance.domain.usecase.ExpenseError
import com.luizfb.myapplication.finance.ui.components.ChipOption
import com.luizfb.myapplication.finance.ui.components.FinanceFormatter
import com.luizfb.myapplication.finance.ui.components.GlassChipGroup
import com.luizfb.myapplication.finance.ui.components.Stepper
import com.luizfb.myapplication.ui.components.GlassButton
import com.luizfb.myapplication.ui.components.MurusIcons
import com.luizfb.myapplication.ui.connection.TextAction
import com.luizfb.myapplication.ui.theme.GlassStrokeLight
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusNight
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.StatusBad
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ExpenseEditorSheet(
    editor: ExpenseEditorState,
    state: FinanceUiState,
    formatter: FinanceFormatter,
    onIntent: (FinanceIntent) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var showDatePicker by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = { onIntent(FinanceIntent.DismissExpenseEditor) },
        sheetState = sheetState,
        containerColor = MurusNight,
        contentColor = MurusOnDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(
                stringResource(if (editor.isEditing) R.string.editor_edit_title else R.string.editor_new_title),
                style = MaterialTheme.typography.headlineSmall,
            )

            val showErrors = editor.showErrors
            FinanceTextField(
                value = editor.description,
                onValueChange = { onIntent(FinanceIntent.DescriptionChanged(it)) },
                label = stringResource(R.string.editor_description),
                error = editor.errors.firstErrorFor(showErrors, ExpenseError.DESCRIPTION_EMPTY, ExpenseError.DESCRIPTION_TOO_LONG),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )

            FieldLabel(stringResource(R.string.editor_amount))
            GlassChipGroup(
                options = listOf(
                    ChipOption(AmountMode.TOTAL, stringResource(R.string.editor_amount_total)),
                    ChipOption(AmountMode.PER_INSTALLMENT, stringResource(R.string.editor_amount_installment)),
                ),
                selected = editor.amountMode,
                onSelect = { onIntent(FinanceIntent.AmountModeChanged(it)) },
            )
            FinanceTextField(
                value = editor.amountText,
                onValueChange = { onIntent(FinanceIntent.AmountChanged(it)) },
                label = stringResource(
                    if (editor.amountMode == AmountMode.TOTAL) R.string.editor_amount_total else R.string.editor_amount_installment
                ),
                placeholder = "0,00",
                error = editor.errors.firstErrorFor(showErrors, ExpenseError.AMOUNT_INVALID),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            )

            FieldLabel(stringResource(R.string.editor_purchase_date))
            Text(
                text = formatter.fullDate(editor.purchaseDate),
                style = MaterialTheme.typography.titleMedium,
                color = MurusCyan,
                modifier = Modifier
                    .clickable(role = Role.Button) { showDatePicker = true }
                    .padding(vertical = 6.dp),
            )

            FieldLabel(stringResource(R.string.editor_paid_with))
            val payers = state.payers.let { list ->
                // Mantém visível a instituição de um gasto antigo mesmo se ela foi arquivada.
                val current = state.entities.firstOrNull { it.id == editor.institutionId }
                if (current != null && current !in list) list + current else list
            }
            if (payers.isEmpty()) {
                ErrorText(stringResource(R.string.editor_no_payers))
            } else {
                GlassChipGroup(
                    options = payers.map { ChipOption<Long?>(it.id, it.name) },
                    selected = editor.institutionId,
                    onSelect = { id -> id?.let { onIntent(FinanceIntent.InstitutionChanged(it)) } },
                )
            }
            editor.errors.firstErrorFor(showErrors, ExpenseError.INSTITUTION_REQUIRED, ExpenseError.INSTITUTION_INVALID)
                ?.let { ErrorText(it) }

            FieldLabel(stringResource(R.string.editor_responsible))
            GlassChipGroup(
                options = listOf(ChipOption<Long?>(null, stringResource(R.string.finance_owner_you))) +
                    state.people.map { ChipOption<Long?>(it.id, it.name) },
                selected = editor.personId,
                onSelect = { onIntent(FinanceIntent.PersonChanged(it)) },
            )

            InstallmentsSection(editor, formatter, onIntent)

            GlassButton(
                text = stringResource(R.string.action_save),
                onClick = { onIntent(FinanceIntent.SaveExpense) },
                iconRes = MurusIcons.ActionSave,
                enabled = !editor.saving,
                modifier = Modifier.fillMaxWidth(),
            )
            if (editor.isEditing) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TextAction(stringResource(R.string.editor_delete), StatusBad) { onIntent(FinanceIntent.RequestDeleteExpense) }
                }
            }
        }
    }

    if (showDatePicker) {
        PurchaseDatePicker(
            initial = editor.purchaseDate,
            onConfirm = {
                onIntent(FinanceIntent.DateChanged(it))
                showDatePicker = false
            },
            onDismiss = { showDatePicker = false },
        )
    }

    if (editor.confirmDelete) {
        AlertDialog(
            onDismissRequest = { onIntent(FinanceIntent.CancelDeleteExpense) },
            title = { Text(stringResource(R.string.editor_delete_confirm_title)) },
            text = { Text(stringResource(R.string.editor_delete_confirm_message)) },
            confirmButton = {
                TextAction(stringResource(R.string.editor_delete), StatusBad) { onIntent(FinanceIntent.ConfirmDeleteExpense) }
            },
            dismissButton = {
                TextAction(stringResource(R.string.action_cancel), MurusOnDarkMuted) { onIntent(FinanceIntent.CancelDeleteExpense) }
            },
            containerColor = MurusNight,
        )
    }
}

@Composable
private fun InstallmentsSection(editor: ExpenseEditorState, formatter: FinanceFormatter, onIntent: (FinanceIntent) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        FieldLabel(stringResource(R.string.editor_installments), Modifier.weight(1f))
        Stepper(
            value = editor.totalInstallments,
            onValueChange = { onIntent(FinanceIntent.TotalInstallmentsChanged(it)) },
            min = 1,
            max = CreateOrUpdateExpenseUseCase.MAX_INSTALLMENTS,
            decreaseLabel = stringResource(R.string.editor_decrease_installments),
            increaseLabel = stringResource(R.string.editor_increase_installments),
        )
    }
    if (editor.totalInstallments > 1) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                FieldLabel(stringResource(R.string.editor_first_installment))
                Text(
                    stringResource(R.string.editor_first_installment_hint),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MurusOnDarkMuted,
                )
            }
            Stepper(
                value = editor.firstInstallment,
                onValueChange = { onIntent(FinanceIntent.FirstInstallmentChanged(it)) },
                min = 1,
                max = editor.totalInstallments,
                decreaseLabel = stringResource(R.string.editor_decrease_first_installment),
                increaseLabel = stringResource(R.string.editor_increase_first_installment),
            )
        }
    }
    editor.errors.firstErrorFor(editor.showErrors, ExpenseError.INSTALLMENTS_INVALID, ExpenseError.FIRST_INSTALLMENT_INVALID)
        ?.let { ErrorText(it) }

    editor.preview?.let { preview ->
        val amount = formatter.money(preview.installmentCents)
        val text = when {
            preview.totalInstallments == 1 -> stringResource(R.string.editor_preview_single, formatter.monthYear(preview.firstMonth))
            preview.firstInstallment == 1 -> stringResource(
                R.string.editor_preview_installments,
                preview.totalInstallments,
                amount,
                formatter.shortMonth(preview.firstMonth),
                formatter.shortMonth(preview.lastMonth),
            )
            else -> stringResource(
                R.string.editor_preview_partial,
                preview.firstInstallment,
                preview.totalInstallments,
                amount,
                formatter.shortMonth(preview.firstMonth),
                formatter.shortMonth(preview.lastMonth),
            )
        }
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MurusCyan)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PurchaseDatePicker(initial: LocalDate, onConfirm: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    // O DatePicker trabalha com meia-noite UTC.
    val pickerState = rememberDatePickerState(
        initialSelectedDateMillis = initial.atStartOfDay().toInstant(ZoneOffset.UTC).toEpochMilli()
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextAction(stringResource(R.string.action_ok), MurusCyan) {
                pickerState.selectedDateMillis
                    ?.let { Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate() }
                    ?.let(onConfirm) ?: onDismiss()
            }
        },
        dismissButton = { TextAction(stringResource(R.string.action_cancel), MurusOnDarkMuted, onDismiss) },
    ) {
        DatePicker(state = pickerState)
    }
}

@Composable
internal fun FinanceTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    placeholder: String? = null,
    error: String? = null,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
) {
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        isError = error != null,
        supportingText = error?.let { { Text(it) } },
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        keyboardOptions = keyboardOptions,
        colors = OutlinedTextFieldDefaults.colors(
            focusedBorderColor = MurusCyan,
            unfocusedBorderColor = GlassStrokeLight,
            focusedLabelColor = MurusCyan,
            cursorColor = MurusCyan,
            focusedContainerColor = Color.Transparent,
            unfocusedContainerColor = Color.Transparent,
        ),
        modifier = modifier.fillMaxWidth(),
    )
}

@Composable
internal fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MurusOnDarkMuted, modifier = modifier)
}

@Composable
internal fun ErrorText(text: String) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = StatusBad)
}

@Composable
private fun Set<ExpenseError>.firstErrorFor(show: Boolean, vararg candidates: ExpenseError): String? {
    if (!show) return null
    val error = candidates.firstOrNull { it in this } ?: return null
    return stringResource(
        when (error) {
            ExpenseError.DESCRIPTION_EMPTY -> R.string.expense_error_description_empty
            ExpenseError.DESCRIPTION_TOO_LONG -> R.string.expense_error_description_too_long
            ExpenseError.AMOUNT_INVALID -> R.string.expense_error_amount_invalid
            ExpenseError.INSTITUTION_REQUIRED -> R.string.expense_error_institution_required
            ExpenseError.INSTITUTION_INVALID -> R.string.expense_error_institution_invalid
            ExpenseError.PERSON_INVALID -> R.string.expense_error_person_invalid
            ExpenseError.INSTALLMENTS_INVALID -> R.string.expense_error_installments_invalid
            ExpenseError.FIRST_INSTALLMENT_INVALID -> R.string.expense_error_first_installment_invalid
        }
    )
}
