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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusBlueDeep
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusIce
import com.luizfb.myapplication.ui.theme.MurusOnDarkMuted
import java.util.Locale
import kotlin.math.cos
import kotlin.math.min
import kotlin.math.sin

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

    // Mola com leve oscilação, como o ponteiro de um painel analógico.
    val needle = remember { Animatable(0f) }
    LaunchedEffect(fraction) {
        needle.animateTo(fraction, spring(dampingRatio = 0.55f, stiffness = 45f))
    }

    val textMeasurer = rememberTextMeasurer(cacheSize = MAJOR_DIVISIONS + 1)
    val labelStyle = TextStyle(color = MurusOnDarkMuted, fontSize = 12.sp)
    val labels: List<TextLayoutResult> = remember(maxValue, locale) {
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

            drawBezel(center, radius)
            drawTrackAndProgress(center, radius - 16.dp.toPx(), progress)
            drawTicks(center, radius - 30.dp.toPx(), progress)
            labels.forEachIndexed { i, layout ->
                val angle = START_ANGLE + SWEEP_ANGLE * i / MAJOR_DIVISIONS
                val pos = pointOnCircle(center, radius - 62.dp.toPx(), angle)
                drawText(layout, topLeft = Offset(pos.x - layout.size.width / 2f, pos.y - layout.size.height / 2f))
            }
            drawNeedle(center, radius - 34.dp.toPx(), progress)
        }
        content()
    }
}

private fun DrawScope.drawBezel(center: Offset, radius: Float) {
    // Disco de vidro escuro com reflexo superior.
    drawCircle(
        brush = Brush.verticalGradient(
            listOf(Color.White.copy(alpha = 0.07f), Color.White.copy(alpha = 0.01f)),
            startY = center.y - radius,
            endY = center.y + radius,
        ),
        radius = radius,
        center = center,
    )
    drawCircle(
        brush = Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.35f), Color.White.copy(alpha = 0.03f), MurusBlue.copy(alpha = 0.25f)),
            start = Offset(center.x - radius, center.y - radius),
            end = Offset(center.x + radius, center.y + radius),
        ),
        radius = radius - 0.5.dp.toPx(),
        center = center,
        style = Stroke(width = 1.dp.toPx()),
    )
}

private fun DrawScope.drawTrackAndProgress(center: Offset, radius: Float, progress: Float) {
    val topLeft = Offset(center.x - radius, center.y - radius)
    val arcSize = Size(radius * 2, radius * 2)
    val strokeWidth = 10.dp.toPx()

    drawArc(
        color = Color.White.copy(alpha = 0.06f),
        startAngle = START_ANGLE,
        sweepAngle = SWEEP_ANGLE,
        useCenter = false,
        topLeft = topLeft,
        size = arcSize,
        style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
    )
    if (progress <= 0.001f) return

    // O gradiente é girado para começar no início do arco.
    val gradient = Brush.sweepGradient(
        0f to MurusBlueDeep,
        (SWEEP_ANGLE / 360f) * 0.5f to MurusBlue,
        SWEEP_ANGLE / 360f to MurusCyan,
        1f to MurusBlueDeep,
        center = center,
    )
    rotate(START_ANGLE, pivot = center) {
        // Brilho difuso (camadas largas e transparentes) + arco principal.
        drawArc(
            brush = gradient, startAngle = 0f, sweepAngle = SWEEP_ANGLE * progress, useCenter = false,
            topLeft = topLeft, size = arcSize, alpha = 0.18f,
            style = Stroke(width = strokeWidth * 3.2f, cap = StrokeCap.Round),
        )
        drawArc(
            brush = gradient, startAngle = 0f, sweepAngle = SWEEP_ANGLE * progress, useCenter = false,
            topLeft = topLeft, size = arcSize,
            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
        )
    }
}

private fun DrawScope.drawTicks(center: Offset, outerRadius: Float, progress: Float) {
    val total = MAJOR_DIVISIONS * MINOR_PER_MAJOR
    val majorLength = 12.dp.toPx()
    val minorLength = 6.dp.toPx()
    for (i in 0..total) {
        val isMajor = i % MINOR_PER_MAJOR == 0
        val tickFraction = i.toFloat() / total
        val angle = START_ANGLE + SWEEP_ANGLE * tickFraction
        val lit = tickFraction <= progress
        val color = when {
            lit -> MurusIce
            isMajor -> Color.White.copy(alpha = 0.55f)
            else -> Color.White.copy(alpha = 0.22f)
        }
        drawLine(
            color = color,
            start = pointOnCircle(center, outerRadius, angle),
            end = pointOnCircle(center, outerRadius - if (isMajor) majorLength else minorLength, angle),
            strokeWidth = if (isMajor) 2.dp.toPx() else 1.dp.toPx(),
            cap = StrokeCap.Round,
        )
    }
}

private fun DrawScope.drawNeedle(center: Offset, length: Float, progress: Float) {
    val angle = START_ANGLE + SWEEP_ANGLE * progress
    val tip = pointOnCircle(center, length, angle)
    val baseHalfWidth = 5.dp.toPx()
    val left = pointOnCircle(center, baseHalfWidth, angle - 90f)
    val right = pointOnCircle(center, baseHalfWidth, angle + 90f)
    val tail = pointOnCircle(center, 14.dp.toPx(), angle + 180f)

    val path = Path().apply {
        moveTo(tip.x, tip.y)
        lineTo(left.x, left.y)
        lineTo(tail.x, tail.y)
        lineTo(right.x, right.y)
        close()
    }
    // Halo do ponteiro
    drawLine(
        color = MurusCyan.copy(alpha = 0.25f),
        start = center,
        end = tip,
        strokeWidth = 10.dp.toPx(),
        cap = StrokeCap.Round,
    )
    drawPath(path, brush = Brush.linearGradient(listOf(MurusCyan, Color.White), start = center, end = tip))

    // Cubo central em vidro
    drawCircle(color = Color(0xFF0B1630), radius = 13.dp.toPx(), center = center)
    drawCircle(
        brush = Brush.linearGradient(
            listOf(Color.White.copy(alpha = 0.6f), MurusBlue.copy(alpha = 0.4f)),
            start = Offset(center.x - 13.dp.toPx(), center.y - 13.dp.toPx()),
            end = Offset(center.x + 13.dp.toPx(), center.y + 13.dp.toPx()),
        ),
        radius = 13.dp.toPx(),
        center = center,
        style = Stroke(width = 1.5.dp.toPx()),
    )
    drawCircle(color = MurusCyan, radius = 3.dp.toPx(), center = center)
}

private fun pointOnCircle(center: Offset, radius: Float, angleDegrees: Float): Offset {
    val rad = Math.toRadians(angleDegrees.toDouble())
    return Offset(center.x + radius * cos(rad).toFloat(), center.y + radius * sin(rad).toFloat())
}
