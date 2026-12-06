package com.luizfb.myapplication.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.ui.theme.HairlineStrong
import com.luizfb.myapplication.ui.theme.MurusBlue
import com.luizfb.myapplication.ui.theme.MurusOnBlue
import com.luizfb.myapplication.ui.theme.MurusOnDark
import com.luizfb.myapplication.ui.theme.SurfaceColor

enum class MurusButtonStyle { PRIMARY, SECONDARY }

/**
 * Botão retangular de cantos discretos: primário em azul sólido, secundário
 * com contorno fino. O ícone ([iconRes]) é opcional e aparece à esquerda do
 * texto assim que o SVG for adicionado em [MurusIcons].
 */
@Composable
fun MurusButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    @DrawableRes iconRes: Int? = null,
    style: MurusButtonStyle = MurusButtonStyle.PRIMARY,
    enabled: Boolean = true,
) {
    val primary = style == MurusButtonStyle.PRIMARY
    Row(
        modifier = modifier
            .heightIn(min = 52.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .clip(ShapeMedium)
            .then(
                if (primary) Modifier.background(MurusBlue)
                else Modifier
                    .background(SurfaceColor)
                    .border(1.dp, HairlineStrong, ShapeMedium)
            )
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 28.dp, vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val content = if (primary) MurusOnBlue else MurusOnDark
        SlotIcon(iconRes = iconRes, tint = content)
        Text(text = text, style = MaterialTheme.typography.labelLarge, color = content)
    }
}
