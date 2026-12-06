package com.luizfb.myapplication.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.ui.theme.Hairline
import com.luizfb.myapplication.ui.theme.MurusBlack
import com.luizfb.myapplication.ui.theme.SurfaceColor

val ShapeLarge = RoundedCornerShape(14.dp)
val ShapeMedium = RoundedCornerShape(10.dp)
val ShapeSmall = RoundedCornerShape(8.dp)

/**
 * Superfície plana: fundo escuro sólido e borda fina. Sem gradientes, brilhos
 * ou transparências — o visual vem do contraste e do alinhamento.
 *
 * @param accent cor de destaque (seleção ou estado). Quando informada, a
 *   superfície ganha um leve preenchimento e a borda nessa cor.
 */
@Composable
fun Modifier.panel(
    shape: Shape = ShapeMedium,
    accent: Color = Color.Transparent,
): Modifier {
    val hasAccent = accent != Color.Transparent
    return this
        .clip(shape)
        .background(SurfaceColor)
        .then(if (hasAccent) Modifier.background(accent.copy(alpha = 0.10f)) else Modifier)
        .border(1.dp, if (hasAccent) accent.copy(alpha = 0.55f) else Hairline, shape)
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    shape: Shape = ShapeMedium,
    accent: Color = Color.Transparent,
    content: @Composable BoxScope.() -> Unit,
) {
    Box(modifier = modifier.panel(shape = shape, accent = accent), content = content)
}

/** Fundo preto sólido do app. */
@Composable
fun AppBackground(modifier: Modifier = Modifier, content: @Composable BoxScope.() -> Unit) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(MurusBlack),
        content = content,
    )
}
