package com.luizfb.myapplication.finance.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.R
import com.luizfb.myapplication.finance.domain.model.EntityKind
import com.luizfb.myapplication.finance.domain.model.InvoiceStatus
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryKind
import com.luizfb.myapplication.ui.components.glass
import com.luizfb.myapplication.ui.theme.GlassStrokeLight
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.StatusGood
import com.luizfb.myapplication.ui.theme.StatusGreat
import com.luizfb.myapplication.ui.theme.StatusLimited

/** Opção de um [GlassChipGroup]. */
data class ChipOption<T>(val value: T, val label: String)

/** Grupo de chips de seleção única em vidro, quebrando linha quando necessário. */
@Composable
fun <T> GlassChipGroup(
    options: List<ChipOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { option ->
            val isSelected = option.value == selected
            Box(
                modifier = Modifier
                    .heightIn(min = 40.dp)
                    .then(
                        if (isSelected) {
                            Modifier
                                .glass(shape = CircleShape, tint = MurusBlue, strong = true)
                                .background(MurusBlue.copy(alpha = 0.45f))
                                .border(1.dp, MurusCyan.copy(alpha = 0.7f), CircleShape)
                        } else {
                            Modifier.glass(shape = CircleShape)
                        }
                    )
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(option.value) })
                    .padding(horizontal = 16.dp, vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = option.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (isSelected) MurusOnDark else MurusOnDarkMuted,
                    maxLines = 1,
                )
            }
        }
    }
}

/** Contador "− 3 +" com alvo de toque de 48dp. */
@Composable
fun Stepper(
    value: Int,
    onValueChange: (Int) -> Unit,
    min: Int,
    max: Int,
    decreaseLabel: String,
    increaseLabel: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier.glass(shape = CircleShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StepperButton("−", decreaseLabel, enabled = value > min) { onValueChange(value - 1) }
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium,
            color = MurusOnDark,
            textAlign = TextAlign.Center,
            modifier = Modifier.widthIn(min = 36.dp),
        )
        StepperButton("+", increaseLabel, enabled = value < max) { onValueChange(value + 1) }
    }
}

@Composable
private fun StepperButton(symbol: String, label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(
            symbol,
            style = MaterialTheme.typography.headlineSmall,
            color = if (enabled) MurusCyan else MurusOnDarkMuted.copy(alpha = 0.4f),
        )
    }
}

/** Círculo de "pago": vazio quando pendente, preenchido com check quando pago. */
@Composable
fun PaidToggle(
    paid: Boolean,
    onToggle: (Boolean) -> Unit,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
) {
    val fill by animateColorAsState(if (paid) MurusCyan else Color.Transparent, label = "paidFill")
    Box(
        modifier = modifier
            .size(48.dp)
            .clip(CircleShape)
            .toggleable(value = paid, role = Role.Checkbox, onValueChange = onToggle)
            .semantics { contentDescription = accessibilityLabel },
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .size(24.dp)
                .clip(CircleShape)
                .border(1.5.dp, if (paid) MurusCyan else GlassStrokeLight, CircleShape)
                .drawBehind {
                    drawCircle(fill)
                    if (paid) {
                        val w = size.width
                        val stroke = 2.dp.toPx()
                        drawLine(Color.Black, Offset(w * 0.28f, w * 0.52f), Offset(w * 0.44f, w * 0.68f), stroke, StrokeCap.Round)
                        drawLine(Color.Black, Offset(w * 0.44f, w * 0.68f), Offset(w * 0.74f, w * 0.34f), stroke, StrokeCap.Round)
                    }
                }
        )
    }
}

@Composable
fun InvoiceStatusChip(status: InvoiceStatus, modifier: Modifier = Modifier) {
    val (label, color) = when (status) {
        InvoiceStatus.OPEN -> R.string.invoice_status_open to StatusGood
        InvoiceStatus.CLOSED -> R.string.invoice_status_closed to StatusLimited
        InvoiceStatus.PAID -> R.string.invoice_status_paid to StatusGreat
    }
    Text(
        text = stringResource(label),
        style = MaterialTheme.typography.labelSmall,
        color = color,
        modifier = modifier
            .glass(shape = CircleShape, tint = color)
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

fun EntityKind.labelRes(): Int = when (this) {
    EntityKind.CARD -> R.string.entity_kind_card
    EntityKind.ACCOUNT -> R.string.entity_kind_account
    EntityKind.PERSON -> R.string.entity_kind_person
}

fun MonthlyEntryKind.labelRes(): Int = when (this) {
    MonthlyEntryKind.INCOME -> R.string.entry_kind_income
    MonthlyEntryKind.INVESTMENT -> R.string.entry_kind_investment
}
