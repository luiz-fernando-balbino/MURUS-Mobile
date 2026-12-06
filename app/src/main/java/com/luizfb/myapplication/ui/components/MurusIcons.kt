package com.luizfb.myapplication.ui.components

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.luizfb.myapplication.R

/**
 * Pontos de ícone do app. Hoje os botões mostram só texto; cada entrada é `null`.
 *
 * Para usar um SVG:
 * 1. Android Studio → File › New › Vector Asset → Local file (SVG), salvando em
 *    `res/drawable` com o nome sugerido no comentário (ex.: `ic_nav_connection`).
 * 2. Troque o `null` correspondente por `R.drawable.ic_nav_connection`.
 *
 * Os componentes já reservam o espaço e aplicam a cor do tema ao ícone.
 */
object MurusIcons {
    /** ic_nav_connection — aba "Conexão" na barra inferior. */
    @DrawableRes val NavConnection: Int? = R.drawable.ic_nav_connection

    /** ic_nav_gallery — aba "Galeria" na barra inferior. */
    @DrawableRes val NavGallery: Int? = R.drawable.ic_nav_gallery

    /** ic_nav_finance — aba "Finanças" na barra inferior. */
    @DrawableRes val NavFinance: Int? = R.drawable.ic_nav_finance

    /** ic_nav_settings — engrenagem de "Configurações" na barra superior. */
    @DrawableRes val NavSettings: Int? = R.drawable.ic_nav_settings

    /** ic_nav_back — voltar (fecha as Configurações) na barra superior. */
    @DrawableRes val NavBack: Int? = R.drawable.ic_nav_back

    /** ic_action_test — botão "Testar". */
    @DrawableRes val ActionTest: Int? = null

    /** ic_action_cancel — botão "Cancelar" durante o teste. */
    @DrawableRes val ActionCancel: Int? = null

    /** ic_action_add_expense — botão "Novo gasto". */
    @DrawableRes val ActionAddExpense: Int? = null

    /** ic_action_save — botão "Salvar" dos formulários. */
    @DrawableRes val ActionSave: Int? = null

    /** ic_finance_chart — botão do gráfico de gastos por mês no card "Total do mês". */
    @DrawableRes val FinanceChart: Int? = R.drawable.ic_finance_chart

    /** ic_finance_empty — ilustração do mês sem gastos. */
    @DrawableRes val FinanceEmpty: Int? = null

    /** ic_wifi — cabeçalho com o nome da rede. */
    @DrawableRes val Wifi: Int? = null

    /** ic_ping, ic_jitter, ic_loss, ic_download, ic_upload — cartões de métricas. */
    @DrawableRes val MetricPing: Int? = null
    @DrawableRes val MetricJitter: Int? = null
    @DrawableRes val MetricLoss: Int? = null
    @DrawableRes val MetricDownload: Int? = null
    @DrawableRes val MetricUpload: Int? = null

    /** ic_settings_language, ic_settings_unit, ic_settings_scale, ic_settings_server — seções das configurações. */
    @DrawableRes val SettingsLanguage: Int? = null
    @DrawableRes val SettingsUnit: Int? = null
    @DrawableRes val SettingsScale: Int? = null
    @DrawableRes val SettingsServer: Int? = null
}

/** Desenha o ícone se ele já existir; caso contrário não ocupa espaço. */
@Composable
fun SlotIcon(
    @DrawableRes iconRes: Int?,
    tint: Color,
    modifier: Modifier = Modifier,
    size: Dp = 20.dp,
    contentDescription: String? = null,
) {
    if (iconRes == null) return
    Icon(
        painter = painterResource(iconRes),
        contentDescription = contentDescription,
        tint = tint,
        modifier = modifier.size(size),
    )
}
