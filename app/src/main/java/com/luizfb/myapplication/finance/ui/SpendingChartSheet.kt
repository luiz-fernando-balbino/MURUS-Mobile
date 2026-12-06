package com.luizfb.myapplication.finance.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.R
import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import com.luizfb.myapplication.finance.domain.usecase.GetSpendingHistoryUseCase
import com.luizfb.myapplication.finance.domain.usecase.MonthSpending
import com.luizfb.myapplication.finance.domain.usecase.SpendingHistory
import com.luizfb.myapplication.finance.ui.components.FinanceFormatter
import com.luizfb.myapplication.finance.ui.components.PersonDot
import com.luizfb.myapplication.finance.ui.components.personColor
import com.luizfb.myapplication.ui.components.panel
import com.luizfb.myapplication.ui.connection.TextAction
import com.luizfb.myapplication.ui.theme.Hairline
import com.luizfb.myapplication.ui.theme.HairlineStrong
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusNavy
import com.luizfb.myapplication.ui.theme.MurusNight
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import java.time.Month
import java.time.YearMonth
import kotlin.math.floor
import kotlin.math.log10
import kotlin.math.pow

/**
 * Gastos por mês em barras verticais empilhadas por responsável (cada um na sua
 * cor). Mostra meses anteriores, o mês aberto e as projeções das parcelas
 * futuras; tocar numa barra detalha o mês abaixo do gráfico.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpendingChartSheet(
    chart: SpendingChartState,
    currentMonth: YearMonth,
    formatter: FinanceFormatter,
    onIntent: (FinanceIntent) -> Unit,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    ModalBottomSheet(
        onDismissRequest = { onIntent(FinanceIntent.HideChart) },
        sheetState = sheetState,
        containerColor = MurusNight,
        contentColor = MurusOnDark,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(stringResource(R.string.finance_chart_title), style = MaterialTheme.typography.headlineSmall)

            val (from, to) = GetSpendingHistoryUseCase.window(chart.center)
            Row(verticalAlignment = Alignment.CenterVertically) {
                ChartArrow("‹", stringResource(R.string.finance_chart_previous)) { onIntent(FinanceIntent.ChartPrevious) }
                Text(
                    stringResource(R.string.finance_chart_range, formatter.shortMonth(from), formatter.shortMonth(to)),
                    style = MaterialTheme.typography.titleMedium,
                    color = MurusOnDark,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.Center,
                )
                ChartArrow("›", stringResource(R.string.finance_chart_next)) { onIntent(FinanceIntent.ChartNext) }
            }

            val history = chart.history
            when {
                history == null -> Box(Modifier.fillMaxWidth().height(CHART_HEIGHT), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(color = MurusCyan)
                }
                history.isEmpty -> Box(Modifier.fillMaxWidth().height(CHART_HEIGHT), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.finance_chart_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MurusOnDarkMuted,
                    )
                }
                else -> {
                    BarChart(
                        history = history,
                        selected = chart.selected,
                        currentMonth = currentMonth,
                        formatter = formatter,
                        onSelect = { onIntent(FinanceIntent.ChartSelect(it)) },
                        description = stringResource(
                            R.string.finance_chart_a11y,
                            formatter.shortMonth(from),
                            formatter.shortMonth(to),
                        ),
                    )
                    if (history.people.size >= 2) Legend(history.people)
                    if (to.isAfter(currentMonth)) {
                        Text(
                            stringResource(R.string.finance_chart_future_note),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MurusOnDarkMuted,
                        )
                    }
                    history.months.firstOrNull { it.month == chart.selected }?.let { month ->
                        MonthDetail(month, formatter, onOpen = { onIntent(FinanceIntent.OpenMonth(month.month)) })
                    }
                }
            }
        }
    }
}

private val CHART_HEIGHT = 240.dp
private val AXIS_WIDTH = 56.dp
private val LABEL_AREA = 36.dp
private val TOP_AREA = 22.dp

@Composable
private fun BarChart(
    history: SpendingHistory,
    selected: YearMonth,
    currentMonth: YearMonth,
    formatter: FinanceFormatter,
    onSelect: (YearMonth) -> Unit,
    description: String,
) {
    val textMeasurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall
    val months = history.months
    val ticks = niceTicks(history.maxTotalCents)
    val scaleMax = ticks.last().coerceAtLeast(1L)
    val hairline = Hairline
    val hairlineStrong = HairlineStrong
    val muted = MurusOnDarkMuted
    val onDark = MurusOnDark
    val selectedBg = MurusNavy

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(CHART_HEIGHT)
            .semantics { contentDescription = description }
            .pointerInput(months) {
                detectTapGestures { offset ->
                    val left = AXIS_WIDTH.toPx()
                    val slot = (size.width - left) / months.size
                    val index = ((offset.x - left) / slot).toInt()
                    if (offset.x >= left && index in months.indices) onSelect(months[index].month)
                }
            },
    ) {
        val left = AXIS_WIDTH.toPx()
        val top = TOP_AREA.toPx()
        val bottom = size.height - LABEL_AREA.toPx()
        val plotHeight = bottom - top
        val slot = (size.width - left) / months.size
        val barWidth = minOf(slot * 0.62f, 22.dp.toPx())
        fun y(cents: Long) = bottom - plotHeight * (cents.toFloat() / scaleMax)

        // Grade recessiva e eixo Y com valores curtos.
        ticks.forEach { tick ->
            val ty = y(tick)
            drawLine(if (tick == 0L) hairlineStrong else hairline, Offset(left, ty), Offset(size.width, ty), 1.dp.toPx())
            drawLabel(textMeasurer, formatter.compactMoney(tick), labelStyle.copy(color = muted), Offset(0f, ty), alignEnd = left - 6.dp.toPx())
        }

        months.forEachIndexed { index, month ->
            val centerX = left + slot * index + slot / 2
            val isSelected = month.month == selected
            if (isSelected) {
                drawRoundRect(
                    color = selectedBg,
                    topLeft = Offset(left + slot * index + 1.dp.toPx(), top - 4.dp.toPx()),
                    size = Size(slot - 2.dp.toPx(), bottom - top + 4.dp.toPx()),
                    cornerRadius = CornerRadius(6.dp.toPx()),
                )
            }
            // Projeções (meses futuros) ficam mais apagadas.
            val alpha = if (month.month.isAfter(currentMonth)) 0.55f else 1f
            drawStackedBar(month, centerX, barWidth, bottom, alpha, ::y)

            val monthStyle = labelStyle.copy(
                color = if (isSelected) onDark else muted,
                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
            )
            drawLabel(textMeasurer, formatter.monthShort(month.month), monthStyle, Offset(centerX, bottom + 4.dp.toPx()), centered = true)
            if (index == 0 || month.month.month == Month.JANUARY) {
                drawLabel(
                    textMeasurer,
                    month.month.year.toString(),
                    labelStyle.copy(color = muted),
                    Offset(centerX, bottom + 18.dp.toPx()),
                    centered = true,
                )
            }
            // Rótulo direto só na barra selecionada.
            if (isSelected && month.totalCents > 0) {
                drawLabel(
                    textMeasurer,
                    formatter.compactMoney(month.totalCents),
                    labelStyle.copy(color = onDark, fontWeight = FontWeight.SemiBold),
                    Offset(centerX, y(month.totalCents) - 16.dp.toPx()),
                    centered = true,
                )
            }
        }
    }
}

/** Barra empilhada: 2dp de respiro entre segmentos e topo arredondado (4dp) no último. */
private fun DrawScope.drawStackedBar(
    month: MonthSpending,
    centerX: Float,
    barWidth: Float,
    bottom: Float,
    alpha: Float,
    y: (Long) -> Float,
) {
    val segments = month.segments.filter { it.totalCents > 0 }
    val gap = 2.dp.toPx()
    val radius = 4.dp.toPx()
    var running = 0L
    segments.forEachIndexed { index, segment ->
        val segmentBottom = if (running == 0L) bottom else y(running) - gap / 2
        running += segment.totalCents
        val isTop = index == segments.lastIndex
        val segmentTop = if (isTop) y(running) else y(running) + gap / 2
        if (segmentBottom - segmentTop < 0.5f) return@forEachIndexed
        val rect = Rect(centerX - barWidth / 2, segmentTop, centerX + barWidth / 2, segmentBottom)
        val corner = if (isTop) CornerRadius(radius) else CornerRadius.Zero
        val path = Path().apply {
            addRoundRect(RoundRect(rect, topLeft = corner, topRight = corner, bottomRight = CornerRadius.Zero, bottomLeft = CornerRadius.Zero))
        }
        drawPath(path, segment.person.personColor(), alpha = alpha)
    }
}

private fun DrawScope.drawLabel(
    measurer: TextMeasurer,
    text: String,
    style: TextStyle,
    anchor: Offset,
    centered: Boolean = false,
    alignEnd: Float? = null,
) {
    val layout = measurer.measure(text, style)
    val x = when {
        alignEnd != null -> alignEnd - layout.size.width
        centered -> anchor.x - layout.size.width / 2f
        else -> anchor.x
    }
    val y = if (alignEnd != null) anchor.y - layout.size.height / 2f else anchor.y
    drawText(layout, topLeft = Offset(x.coerceAtLeast(0f), y.coerceIn(0f, size.height - layout.size.height)))
}

/** Marcas "redondas" do eixo Y (1, 2, 2,5 ou 5 × 10ⁿ), de zero até cobrir [maxCents]. */
internal fun niceTicks(maxCents: Long, targetSteps: Int = 3): List<Long> {
    if (maxCents <= 0L) return listOf(0L, 100L)
    val raw = maxCents.toDouble() / targetSteps
    val magnitude = 10.0.pow(floor(log10(raw)))
    val step = listOf(1.0, 2.0, 2.5, 5.0, 10.0).map { it * magnitude }.first { it >= raw }.toLong().coerceAtLeast(1L)
    val count = ((maxCents + step - 1) / step).toInt()
    return (0..count).map { it * step }
}

@Composable
private fun Legend(people: List<FinancialEntity?>) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        people.forEach { person ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonDot(person.personColor(), size = 10.dp)
                Spacer(Modifier.width(6.dp))
                Text(
                    person?.name ?: stringResource(R.string.finance_owner_you),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MurusOnDark,
                )
            }
        }
    }
}

/** Detalhe da barra selecionada: total e quanto é de cada responsável (também serve de tabela acessível). */
@Composable
private fun MonthDetail(month: MonthSpending, formatter: FinanceFormatter, onOpen: () -> Unit) {
    Column(
        Modifier
            .fillMaxWidth()
            .panel()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                formatter.monthYear(month.month),
                style = MaterialTheme.typography.titleMedium,
                color = MurusOnDark,
                modifier = Modifier.weight(1f),
            )
            Text(formatter.money(month.totalCents), style = MaterialTheme.typography.titleMedium, color = MurusOnDark)
        }
        month.segments.filter { it.totalCents > 0 }.forEach { segment ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                PersonDot(segment.person.personColor())
                Spacer(Modifier.width(8.dp))
                Text(
                    segment.person?.name ?: stringResource(R.string.finance_owner_you),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MurusOnDarkMuted,
                    modifier = Modifier.weight(1f),
                )
                Text(formatter.money(segment.totalCents), style = MaterialTheme.typography.bodyMedium, color = MurusOnDark)
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            TextAction(stringResource(R.string.finance_chart_open_month), MurusCyan, onOpen)
        }
    }
}

@Composable
private fun ChartArrow(symbol: String, label: String, onClick: () -> Unit) {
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
