package com.luizfb.myapplication.finance.ui.components

import com.luizfb.myapplication.ui.components.ShapeSmall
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.R
import com.luizfb.myapplication.finance.domain.model.EntityKind
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.model.InvoiceStatus
import com.luizfb.myapplication.finance.domain.model.MonthlyEntryKind
import com.luizfb.myapplication.ui.components.panel
import com.luizfb.myapplication.ui.theme.HairlineStrong
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import com.luizfb.myapplication.ui.theme.StatusGood
import com.luizfb.myapplication.ui.theme.StatusGreat
import com.luizfb.myapplication.ui.theme.StatusLimited

/** Opção de um [ChipGroup]. */
data class ChipOption<T>(val value: T, val label: String)

/** Grupo de chips de seleção única, quebrando linha quando necessário. */
@Composable
fun <T> ChipGroup(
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
                            Modifier.panel(shape = ShapeSmall, accent = MurusBlue)
                        } else {
                            Modifier.panel(shape = ShapeSmall)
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
        modifier = modifier.panel(shape = ShapeSmall),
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
    val fill by animateColorAsState(if (paid) MurusBlue else Color.Transparent, label = "paidFill")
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
                .border(1.5.dp, if (paid) MurusBlue else HairlineStrong, CircleShape)
                .drawBehind {
                    drawCircle(fill)
                    if (paid) {
                        val w = size.width
                        val stroke = 2.dp.toPx()
                        drawLine(Color.White, Offset(w * 0.28f, w * 0.52f), Offset(w * 0.44f, w * 0.68f), stroke, StrokeCap.Round)
                        drawLine(Color.White, Offset(w * 0.44f, w * 0.68f), Offset(w * 0.74f, w * 0.34f), stroke, StrokeCap.Round)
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
            .panel(shape = ShapeSmall, accent = color)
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

/**
 * Cores de identidade dos responsáveis pelos gastos, em ordem fixa. Paleta
 * categórica validada sobre o fundo escuro do app (contraste ≥ 3:1 e separação
 * para daltonismo entre cores vizinhas). "Você" usa o azul; as pessoas, as demais.
 */
val YouColor = Color(0xFF3987E5)
val PersonPalette = listOf(
    Color(0xFFD95926), // laranja
    Color(0xFF199E70), // verde-água
    Color(0xFFC98500), // amarelo
    Color(0xFFD55181), // magenta
    Color(0xFF0CA30C), // verde
    Color(0xFF9085E9), // violeta
    Color(0xFFE66767), // vermelho
).also { check(it.size == FinancialEntity.PERSON_COLOR_COUNT) }

/** Cor do responsável: `null` (o próprio usuário) é azul; pessoas usam a cor escolhida. */
fun FinancialEntity?.personColor(): Color = if (this == null) YouColor else PersonPalette[effectiveColorIndex]

/** Ponto de cor que identifica um responsável ao lado do nome. */
@Composable
fun PersonDot(color: Color, modifier: Modifier = Modifier, size: Dp = 8.dp) {
    Box(
        modifier
            .size(size)
            .clip(CircleShape)
            .background(color)
    )
}

/** Seletor de cor de uma pessoa: círculos de 48dp, o selecionado com anel. */
@Composable
fun PersonColorPicker(
    selected: Int,
    onSelect: (Int) -> Unit,
    colorLabels: List<String>,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        PersonPalette.forEachIndexed { index, color ->
            val isSelected = index == selected
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(CircleShape)
                    .selectable(selected = isSelected, role = Role.RadioButton, onClick = { onSelect(index) })
                    .semantics { contentDescription = colorLabels[index] },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .size(36.dp)
                        .then(if (isSelected) Modifier.border(2.dp, MurusOnDark, CircleShape) else Modifier)
                        .padding(if (isSelected) 5.dp else 4.dp)
                        .clip(CircleShape)
                        .background(color)
                )
            }
        }
    }
}

/** Nome de cada cor da [PersonPalette], para leitores de tela. */
fun personColorNameRes(index: Int): Int = when (index) {
    0 -> R.string.person_color_orange
    1 -> R.string.person_color_aqua
    2 -> R.string.person_color_yellow
    3 -> R.string.person_color_magenta
    4 -> R.string.person_color_green
    5 -> R.string.person_color_violet
    else -> R.string.person_color_red
}
