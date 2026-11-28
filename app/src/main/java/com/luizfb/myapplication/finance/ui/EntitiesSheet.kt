package com.luizfb.myapplication.finance.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.R
import com.luizfb.myapplication.finance.domain.model.EntityKind
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.usecase.EntityError
import com.luizfb.myapplication.finance.ui.components.ChipOption
import com.luizfb.myapplication.finance.ui.components.ChipGroup
import com.luizfb.myapplication.finance.ui.components.PersonColorPicker
import com.luizfb.myapplication.finance.ui.components.PersonDot
import com.luizfb.myapplication.finance.ui.components.PersonPalette
import com.luizfb.myapplication.finance.ui.components.personColor
import com.luizfb.myapplication.finance.ui.components.personColorNameRes
import com.luizfb.myapplication.finance.ui.components.labelRes
import com.luizfb.myapplication.ui.components.MurusButton
import com.luizfb.myapplication.ui.components.MurusButtonStyle
import com.luizfb.myapplication.ui.components.panel
import com.luizfb.myapplication.ui.connection.TextAction
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusNight
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted

/** Cadastro de cartões, contas e pessoas, com fechamento/vencimento dos cartões. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EntitiesSheet(state: FinanceUiState, onIntent: (FinanceIntent) -> Unit) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { onIntent(FinanceIntent.HideEntities) },
        sheetState = sheetState,
        containerColor = MurusNight,
        contentColor = MurusOnDark,
    ) {
        val editor = state.entityEditor
        if (editor == null) {
            EntityList(state.entities, onIntent)
        } else {
            EntityEditor(editor, onIntent)
        }
    }
}

@Composable
private fun EntityList(entities: List<FinancialEntity>, onIntent: (FinanceIntent) -> Unit) {
    LazyColumn(
        modifier = Modifier.navigationBarsPadding(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, bottom = 20.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "title", contentType = "title") {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.entities_title),
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier.weight(1f),
                )
                TextAction(stringResource(R.string.entities_add), MurusCyan) { onIntent(FinanceIntent.EditEntity(null)) }
            }
        }
        items(entities, key = { it.id }, contentType = { "entity" }) { entity ->
            EntityRow(entity, onIntent)
        }
    }
}

@Composable
private fun EntityRow(entity: FinancialEntity, onIntent: (FinanceIntent) -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .panel()
            .clickable { onIntent(FinanceIntent.EditEntity(entity)) }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (entity.kind == EntityKind.PERSON) {
            PersonDot(entity.personColor(), Modifier.alpha(if (entity.archived) 0.5f else 1f), size = 12.dp)
            Spacer(Modifier.width(12.dp))
        }
        Column(
            Modifier
                .weight(1f)
                .alpha(if (entity.archived) 0.5f else 1f)
        ) {
            Text(entity.name, style = MaterialTheme.typography.titleMedium, color = MurusOnDark)
            val subtitle = buildList {
                add(stringResource(entity.kind.labelRes()))
                if (entity.hasBillingCycle) {
                    add(stringResource(R.string.entity_cycle_summary, entity.closingDay!!, entity.dueDay!!))
                }
                if (entity.archived) add(stringResource(R.string.entities_archived))
            }
            Text(subtitle.joinToString(" · "), style = MaterialTheme.typography.bodyMedium, color = MurusOnDarkMuted)
        }
        TextAction(
            text = stringResource(if (entity.archived) R.string.entities_unarchive else R.string.entities_archive),
            color = MurusOnDarkMuted,
        ) { onIntent(FinanceIntent.SetEntityArchived(entity.id, !entity.archived)) }
    }
}

@Composable
private fun EntityEditor(editor: EntityEditorState, onIntent: (FinanceIntent) -> Unit) {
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
            stringResource(if (editor.id == 0L) R.string.entity_new_title else R.string.entity_edit_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        val errors = if (editor.showErrors) editor.errors else emptySet()
        FinanceTextField(
            value = editor.name,
            onValueChange = { onIntent(FinanceIntent.EntityNameChanged(it)) },
            label = stringResource(R.string.entity_name),
            error = when {
                EntityError.NAME_EMPTY in errors -> stringResource(R.string.entity_error_name_empty)
                EntityError.NAME_TOO_LONG in errors -> stringResource(R.string.entity_error_name_too_long)
                else -> null
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Next),
        )
        FieldLabel(stringResource(R.string.entity_kind))
        ChipGroup(
            options = EntityKind.entries.map { ChipOption(it, stringResource(it.labelRes())) },
            selected = editor.kind,
            onSelect = { onIntent(FinanceIntent.EntityKindChanged(it)) },
        )
        Text(
            stringResource(
                when (editor.kind) {
                    EntityKind.CARD -> R.string.entity_kind_card_hint
                    EntityKind.ACCOUNT -> R.string.entity_kind_account_hint
                    EntityKind.PERSON -> R.string.entity_kind_person_hint
                }
            ),
            style = MaterialTheme.typography.bodyMedium,
            color = MurusOnDarkMuted,
        )
        if (editor.kind == EntityKind.PERSON) {
            FieldLabel(stringResource(R.string.entity_color))
            PersonColorPicker(
                selected = editor.colorIndex,
                onSelect = { onIntent(FinanceIntent.EntityColorChanged(it)) },
                colorLabels = PersonPalette.indices.map { stringResource(personColorNameRes(it)) },
            )
            Text(stringResource(R.string.entity_color_hint), style = MaterialTheme.typography.bodyMedium, color = MurusOnDarkMuted)
        }
        if (editor.kind == EntityKind.CARD) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                FinanceTextField(
                    value = editor.closingDayText,
                    onValueChange = { onIntent(FinanceIntent.ClosingDayChanged(it)) },
                    label = stringResource(R.string.entity_closing_day),
                    error = if (EntityError.CLOSING_DAY_INVALID in errors) stringResource(R.string.entity_error_day_invalid) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Next),
                    modifier = Modifier.weight(1f),
                )
                FinanceTextField(
                    value = editor.dueDayText,
                    onValueChange = { onIntent(FinanceIntent.DueDayChanged(it)) },
                    label = stringResource(R.string.entity_due_day),
                    error = if (EntityError.DUE_DAY_INVALID in errors) stringResource(R.string.entity_error_day_invalid) else null,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number, imeAction = ImeAction.Done),
                    modifier = Modifier.weight(1f),
                )
            }
            Text(stringResource(R.string.entity_closing_day_hint), style = MaterialTheme.typography.bodyMedium, color = MurusOnDarkMuted)
            if (EntityError.SAME_DAYS in errors) ErrorText(stringResource(R.string.entity_error_same_days))
        }
        MurusButton(
            text = stringResource(R.string.action_save),
            onClick = { onIntent(FinanceIntent.SaveEntity) },
            modifier = Modifier.fillMaxWidth(),
        )
        MurusButton(
            text = stringResource(R.string.action_back),
            onClick = { onIntent(FinanceIntent.DismissEntityEditor) },
            style = MurusButtonStyle.SECONDARY,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
