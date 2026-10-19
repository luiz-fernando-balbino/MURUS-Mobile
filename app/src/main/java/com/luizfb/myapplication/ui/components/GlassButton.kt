package com.luizfb.myapplication.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusBlueDeep
import com.luizfb.myapplication.ui.theme.MurusCyan
import com.luizfb.myapplication.ui.theme.MurusOnDark

enum class GlassButtonStyle { PRIMARY, SECONDARY }

/**
 * Botão em pílula de vidro. O ícone ([iconRes]) é opcional e aparece à
 * esquerda do texto assim que o SVG for adicionado em [MurusIcons].
 */
@Composable
fun GlassButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    style: GlassButtonStyle = GlassButtonStyle.PRIMARY,
    enabled: Boolean = true,
) {
    val primary = style == GlassButtonStyle.PRIMARY
    val glow by animateColorAsState(
        targetValue = if (primary && enabled) MurusBlue.copy(alpha = 0.45f) else Color.Transparent,
        label = "buttonGlow",
    )
    Row(
        modifier = modifier
            .heightIn(min = 56.dp)
            .alpha(if (enabled) 1f else 0.45f)
            .drawBehind {
                // Halo azul atrás do vidro.
                drawRoundRect(
                    brush = Brush.radialGradient(
                        listOf(glow, Color.Transparent),
                        center = center,
                        radius = size.width * 0.6f,
                    ),
                    cornerRadius = CornerRadius(size.height),
                )
            }
            .glass(shape = CircleShape, tint = if (primary) MurusBlue else Color.Transparent, strong = true)
            .then(
                if (primary) Modifier.background(
                    Brush.horizontalGradient(
                        listOf(MurusBlueDeep.copy(alpha = 0.55f), MurusCyan.copy(alpha = 0.25f))
                    )
                ) else Modifier
            )
            .clip(CircleShape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        SlotIcon(iconRes = iconRes, tint = MurusOnDark)
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = MurusOnDark)
    }
}
