package com.luizfb.myapplication.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luizfb.myapplication.ui.theme.Hairline
import com.luizfb.myapplication.ui.theme.HairlineStrong
import com.luizfb.myapplication.ui.theme.MurusBlack
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

/** Cores do velocímetro lidas do tema na composição e usadas no desenho. */
private class GaugeColors(
    val bezel: Color,
    val track: Color,
    val progress: Color,
    val tickActive: Color,
    val tickMajor: Color,
    val needle: Color,
    val hub: Color,
)

private const val START_ANGLE = 150f
private const val SWEEP_ANGLE = 240f
private const val MAJOR_DIVISIONS = 5
private const val MINOR_PER_MAJOR = 5

/**
 * Velocímetro no estilo painel de carro.
 *
 * @param value velocidade atual na unidade exibida.
 * @param maxValue fundo de escala na mesma unidade.
 * @param content conteúdo central (valor numérico, unidade e etapa).
 */
@Composable
fun Speedometer(
    value: Double,
    maxValue: Double,
    locale: Locale,
    accessibilityLabel: String,
    modifier: Modifier = Modifier,
    content: @Composable BoxScope.() -> Unit = {},
) {
    val fraction = if (maxValue > 0) (value / maxValue).toFloat().coerceIn(0f, 1f) else 0f

    // Mola amortecida: movimento firme, sem oscilação exagerada.
    val needle = remember { Animatable(0f) }
    LaunchedEffect(fraction) {
        needle.animateTo(fraction, spring(dampingRatio = 0.8f, stiffness = 60f))
    }

    val colors = GaugeColors(
        bezel = Hairline,
        track = HairlineStrong,
        progress = MurusBlue,
        tickActive = MurusCyan,
        tickMajor = MurusOnDarkMuted,
        needle = MurusOnDark,
        hub = MurusBlack,
    )
    val textMeasurer = rememberTextMeasurer(cacheSize = MAJOR_DIVISIONS + 1)
    val labelStyle = TextStyle(color = MurusOnDarkMuted, fontSize = 12.sp)
    val labels: List<TextLayoutResult> = remember(maxValue, locale, labelStyle) {
        (0..MAJOR_DIVISIONS).map { i ->
            textMeasurer.measure(SpeedFormat.gaugeLabel(maxValue * i / MAJOR_DIVISIONS, locale), labelStyle)
        }
    }

    Box(
        modifier = modifier
            .aspectRatio(1f)
            .semantics { contentDescription = accessibilityLabel },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val radius = min(size.width, size.height) / 2f
            val center = Offset(size.width / 2f, size.height / 2f)
            val progress = needle.value

            drawBezel(colors, center, radius)
            drawTrackAndProgress(colors, center, radius - 16.dp.toPx(), progress)
            drawTicks(colors, center, radius - 30.dp.toPx(), progress)
            labels.forEachIndexed { i, layout ->
                val angle = START_ANGLE + SWEEP_ANGLE * i / MAJOR_DIVISIONS
                val pos = pointOnCircle(center, radius - 62.dp.toPx(), angle)
                drawText(layout, topLeft = Offset(pos.x - layout.size.width / 2f, pos.y - layout.size.height / 2f))
            }
            drawNeedle(colors, center, radius - 34.dp.toPx(), progress)
        }
        content()
    }
}

private fun DrawScope.drawBezel(c: GaugeColors, center: Offset, radius: Float) {
    // Anel externo fino, sem brilho.
    drawCircle(
        color = c.bezel,
        radius = radius - 0.5.dp.toPx(),
        center = center,
        style = Stroke(width = 1.dp.toPx()),
    )
}

private fun DrawScope.drawTrackAndProgress(c: GaugeColors, center: Offset, radius: Float, progress: Float) {
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arcSize = Size(radius * 2, radius * 2)
    val strokeWidth = 6.dp.toPx()

    drawArc(
        color = c.track,
        startAngle = START_ANGLE,
        sweepAngle = SWEEP_ANGLE,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
    )
    if (progress <= 0.001f) return
    drawArc(
        color = c.progress,
        startAngle = START_ANGLE,
        sweepAngle = SWEEP_ANGLE * progress,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Butt),
    )
}

private fun DrawScope.drawTicks(c: GaugeColors, center: Offset, outerRadius: Float, progress: Float) {
    val total = MAJOR_DIVISIONS * MINOR_PER_MAJOR
    val majorLength = 10.dp.toPx()
    val minorLength = 5.dp.toPx()
    for (i in 0..total) {
        val isMajor = i % MINOR_PER_MAJOR == 0
        val tickFraction = i.toFloat() / total
        val angle = START_ANGLE + SWEEP_ANGLE * tickFraction
        val color = when {
            tickFraction <= progress -> c.tickActive
            isMajor -> c.tickMajor
            else -> c.track
        }
        drawLine(
            color = color,
            start = pointOnCircle(center, outerRadius, angle),
            end = pointOnCircle(center, outerRadius - if (isMajor) majorLength else minorLength, angle),
            strokeWidth = if (isMajor) 1.5.dp.toPx() else 1.dp.toPx(),
        )
    }
}

private fun DrawScope.drawNeedle(c: GaugeColors, center: Offset, length: Float, progress: Float) {
    val angle = START_ANGLE + SWEEP_ANGLE * progress
    val tip = pointOnCircle(center, length, angle)
    val tail = pointOnCircle(center, 12.dp.toPx(), angle + 180f)
    drawLine(color = c.needle, start = tail, end = tip, strokeWidth = 2.dp.toPx(), cap = StrokeCap.Round)
    drawCircle(color = c.hub, radius = 8.dp.toPx(), center = center)
    drawCircle(color = c.needle, radius = 8.dp.toPx(), center = center, style = Stroke(width = 1.5.dp.toPx()))
    drawCircle(color = c.progress, radius = 3.dp.toPx(), center = center)
}

private fun pointOnCircle(center: Offset, radius: Float, angleDegrees: Float): Offset {
    val rad = Math.toRadians(angleDegrees.toDouble())
    return Offset(center.x + radius * cos(rad).toFloat(), center.y + radius * sin(rad).toFloat())
}
