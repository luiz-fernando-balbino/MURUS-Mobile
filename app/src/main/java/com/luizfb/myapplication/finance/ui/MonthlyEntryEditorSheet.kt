package com.luizfb.myapplication.finance.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.R
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryKind
import com.luizfb.myapplication.finance.domain.usecase.MonthlyEntryError
import com.luizfb.myapplication.finance.ui.components.ChipOption
import com.luizfb.myapplication.finance.ui.components.FinanceFormatter
import com.luizfb.myapplication.finance.ui.components.GlassChipGroup
import com.luizfb.myapplication.finance.ui.components.labelRes
import com.luizfb.myapplication.ui.components.GlassButton
import com.luizfb.myapplication.ui.components.MurusIcons
import com.luizfb.myapplication.ui.connection.TextAction
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusNight
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.StatusBad

/** Editor de renda (salário, outros) ou investimento do mês aberto na tela. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MonthlyEntryEditorSheet(
    editor: MonthlyEntryEditorState,
    formatter: FinanceFormatter,
    onIntent: (FinanceIntent) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)

    ModalBottomSheet(
        onDismissRequest = { onIntent(FinanceIntent.DismissEntryEditor) },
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
                stringResource(if (editor.isEditing) R.string.entry_edit_title else R.string.entry_new_title),
                style = MaterialTheme.typography.headlineSmall,
            )
            Text(
                formatter.monthYear(editor.month),
                style = MaterialTheme.typography.titleMedium,
                color = MurusCyan,
            )

            FieldLabel(stringResource(R.string.entity_kind))
            GlassChipGroup(
                options = MonthlyEntryKind.entries.map { ChipOption(it, stringResource(it.labelRes())) },
                selected = editor.kind,
                onSelect = { onIntent(FinanceIntent.EntryKindChanged(it)) },
            )

            val showErrors = editor.showErrors
            FinanceTextField(
                value = editor.description,
                onValueChange = { onIntent(FinanceIntent.EntryDescriptionChanged(it)) },
                label = stringResource(R.string.editor_description),
                placeholder = stringResource(
                    if (editor.kind == MonthlyEntryKind.INCOME) R.string.entry_description_income_hint
                    else R.string.entry_description_investment_hint
                ),
                error = editor.errors.firstErrorFor(
                    showErrors,
                    MonthlyEntryError.DESCRIPTION_EMPTY,
                    MonthlyEntryError.DESCRIPTION_TOO_LONG,
                ),
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            )
            FinanceTextField(
                value = editor.amountText,
                onValueChange = { onIntent(FinanceIntent.EntryAmountChanged(it)) },
                label = stringResource(R.string.editor_amount),
                placeholder = "0,00",
                error = editor.errors.firstErrorFor(showErrors, MonthlyEntryError.AMOUNT_INVALID),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal, imeAction = ImeAction.Done),
            )

            FieldLabel(stringResource(R.string.entry_repeat))
            GlassChipGroup(
                options = listOf(
                    ChipOption(false, stringResource(R.string.entry_repeat_once)),
                    ChipOption(true, stringResource(R.string.entry_repeat_monthly)),
                ),
                selected = editor.repeatMonthly,
                onSelect = { onIntent(FinanceIntent.EntryRepeatChanged(it)) },
            )
            Text(
                stringResource(
                    when {
                        editor.repeatMonthly -> R.string.entry_repeat_monthly_hint
                        editor.editing?.isRecurring == true -> R.string.entry_repeat_stop_hint
                        else -> R.string.entry_repeat_once_hint
                    }
                ),
                style = MaterialTheme.typography.bodyMedium,
                color = MurusOnDarkMuted,
            )

            GlassButton(
                text = stringResource(R.string.action_save),
                onClick = { onIntent(FinanceIntent.SaveEntry) },
                iconRes = MurusIcons.ActionSave,
                enabled = !editor.saving,
                modifier = Modifier.fillMaxWidth(),
            )
            if (editor.isEditing) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.Center) {
                    TextAction(stringResource(R.string.entry_delete), StatusBad) { onIntent(FinanceIntent.RequestDeleteEntry) }
                }
            }
        }
    }

    if (editor.confirmDelete) {
        AlertDialog(
            onDismissRequest = { onIntent(FinanceIntent.CancelDeleteEntry) },
            title = { Text(stringResource(R.string.entry_delete_confirm_title)) },
            text = {
                Text(
                    stringResource(
                        if (editor.editing?.isRecurring == true) R.string.entry_delete_confirm_recurring
                        else R.string.entry_delete_confirm_single
                    )
                )
            },
            confirmButton = {
                TextAction(stringResource(R.string.entry_delete), StatusBad) { onIntent(FinanceIntent.ConfirmDeleteEntry) }
            },
            dismissButton = {
                TextAction(stringResource(R.string.action_cancel), MurusOnDarkMuted) { onIntent(FinanceIntent.CancelDeleteEntry) }
            },
            containerColor = MurusNight,
        )
    }
}

@Composable
private fun Set<MonthlyEntryError>.firstErrorFor(show: Boolean, vararg candidates: MonthlyEntryError): String? {
    if (!show) return null
    val error = candidates.firstOrNull { it in this } ?: return null
    return stringResource(
        when (error) {
            MonthlyEntryError.DESCRIPTION_EMPTY -> R.string.expense_error_description_empty
            MonthlyEntryError.DESCRIPTION_TOO_LONG -> R.string.expense_error_description_too_long
            MonthlyEntryError.AMOUNT_INVALID -> R.string.expense_error_amount_invalid
        }
    )
}
