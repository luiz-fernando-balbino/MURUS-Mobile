package com.luizfb.myapplication.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.ui.theme.GlassFill
import com.luizfb.myapplication.ui.theme.GlassFillStrong
import com.luizfb.myapplication.ui.theme.GlassStrokeDark
import com.luizfb.myapplication.ui.theme.GlassStrokeLight
import com.luizfb.myapplication.ui.theme.MurusBlack
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusBlueDeep
import com.luizfb.myapplication.ui.theme.MurusCyan

val GlassShapeLarge = RoundedCornerShape(28.dp)
val GlassShapeMedium = RoundedCornerShape(20.dp)

/**
 * Efeito "liquid glass": preenchimento translúcido em gradiente, borda com
 * reflexo de luz no topo e um brilho opcional na cor de destaque.
 *
 * Não usa blur de fundo em tempo real (caro e só disponível no Android 12+);
 * o efeito vem das camadas translúcidas sobre o fundo com luzes difusas.
 */
fun Modifier.glass(
    shape: Shape = GlassShapeMedium,
    tint: Color = Color.Transparent,
    strong: Boolean = false,
    borderWidth: Dp = 1.dp,
): Modifier = this
    .clip(shape)
    .background(
        Brush.verticalGradient(
            listOf(
                (if (strong) GlassFillStrong else GlassFill).compositeTint(tint, 0.22f),
                GlassFill.copy(alpha = 0.03f).compositeTint(tint, 0.10f),
            )
        )
    )
    .border(
        width = borderWidth,
        brush = Brush.linearGradient(
            colors = listOf(GlassStrokeLight, GlassStrokeDark, GlassStrokeLight.copy(alpha = 0.12f)),
            start = Offset.Zero,
            end = Offset.Infinite,
        ),
        shape = shape,
    )

private fun Color.compositeTint(tint: Color, amount: Float): Color =
    if (tint == Color.Transparent) this
    else Color(
        red = red + (tint.red - red) * amount,
        green = green + (tint.green - green) * amount,
        blue = blue + (tint.blue - blue) * amount,
        alpha = alpha + tint.alpha * amount * 0.5f,
    )

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = GlassShapeMedium,
    tint: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.glass(shape = shape, tint = tint), content = content)
}

/**
 * Fundo preto com luzes azuis difusas que se movem lentamente — é o que dá
 * profundidade ao vidro. A animação só afeta a fase de desenho (sem recomposição).
 */
@Composable
fun GlassBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    val transition = rememberInfiniteTransition(label = "background")
    val drift by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(14_000, easing = LinearEasing), RepeatMode.Reverse),
        label = "drift",
    )
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MurusBlack)
            .drawBehind {
                val w = size.width
                val h = size.height
                drawGlow(MurusBlueDeep.copy(alpha = 0.55f), Offset(w * (0.15f + 0.2f * drift), h * 0.18f), w * 0.85f)
                drawGlow(MurusCyan.copy(alpha = 0.16f), Offset(w * (0.95f - 0.25f * drift), h * 0.45f), w * 0.7f)
                drawGlow(MurusBlue.copy(alpha = 0.28f), Offset(w * 0.5f, h * (0.95f - 0.08f * drift)), w * 0.9f)
            },
        content = content,
    )
}

private fun DrawScope.drawGlow(color: Color, center: Offset, radius: Float) {
    drawCircle(
        brush = Brush.radialGradient(listOf(color, Color.Transparent), center = center, radius = radius),
        radius = radius,
        center = center,
    )
}
