package com.luizfb.myapplication.ui.components

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import com.luizfb.myapplication.R
import com.luizfb.myapplication.data.SpeedUnit
import com.luizfb.myapplication.ui.theme.MurusBlack
import java.text.NumberFormat
import java.util.Locale

@get:StringRes
val SpeedUnit.labelRes: Int
    get() = when (this) {
        SpeedUnit.MBPS -> R.string.unit_mbps
        SpeedUnit.MEGABYTES_PER_SECOND -> R.string.unit_megabytes
        SpeedUnit.KILOBYTES_PER_SECOND -> R.string.unit_kilobytes
    }

/** Locale atual do app (respeita a troca de idioma feita nas configurações). */
@Composable
@ReadOnlyComposable
fun currentLocale(): Locale = LocalConfiguration.current.locales[0]

/** Formatação numérica dependente do idioma (vírgula/ponto decimal). */
object SpeedFormat {

    /** Valor de velocidade com casas decimais adequadas à magnitude. */
    fun speed(value: Double, locale: Locale): String {
        val decimals = when {
            value == 0.0 || value >= 100 -> 0
            value >= 10 -> 1
            else -> 2
        }
        return number(value, decimals, locale)
    }

    /** Rótulo curto para as marcações do velocímetro (ex.: "2,5", "12,5k"). */
    fun gaugeLabel(value: Double, locale: Locale): String =
        if (value >= 10_000) number(value / 1000.0, if (value % 1000.0 == 0.0) 0 else 1, locale) + "k"
        else number(value, if (value % 1.0 == 0.0) 0 else 1, locale)

    fun number(value: Double, decimals: Int, locale: Locale): String =
        NumberFormat.getNumberInstance(locale).apply {
            minimumFractionDigits = decimals
            maximumFractionDigits = decimals
        }.format(value)
}

/** Esmaece o conteúdo que rola por baixo de elementos flutuantes (botão e barra inferior). */
@androidx.compose.runtime.Composable
fun Modifier.bottomScrim(): Modifier = this.background(
    Brush.verticalGradient(
        0f to Color.Transparent,
        0.2f to MurusBlack,
        1f to MurusBlack,
    )
)
