package com.luizfb.myapplication.finance.ui.components

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.remember
import com.luizfb.myapplication.ui.components.currentLocale
import java.math.BigDecimal
import java.text.NumberFormat
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Currency
import java.util.Locale

/**
 * Formata moeda e datas no idioma do app. Os formatadores são caros de criar,
 * então ficam em cache por idioma (veja [rememberFinanceFormatter]).
 *
 * A moeda é sempre o Real: o idioma muda só a escrita (R$ 1.234,56 / R$1,234.56).
 */
@Stable
class FinanceFormatter(locale: Locale) {

    private val currency = NumberFormat.getCurrencyInstance(locale).apply {
        currency = Currency.getInstance(CURRENCY_CODE)
    }
    private val monthYear = DateTimeFormatter.ofPattern("LLLL yyyy", locale)
    private val shortMonthYear = DateTimeFormatter.ofPattern("MMM/yy", locale)
    private val dayMonth = DateTimeFormatter.ofPattern(
        android.text.format.DateFormat.getBestDateTimePattern(locale, "dMMM"),
        locale,
    )
    private val fullDate = DateTimeFormatter.ofPattern(
        android.text.format.DateFormat.getBestDateTimePattern(locale, "ddMMyyyy"),
        locale,
    )
    private val localeForCase = locale
    private val monthShort = DateTimeFormatter.ofPattern("MMM", locale)
    private val compact = android.icu.text.CompactDecimalFormat.getInstance(
        locale,
        android.icu.text.CompactDecimalFormat.CompactStyle.SHORT,
    ).apply { maximumFractionDigits = 1 }
    private val currencySymbol = Currency.getInstance(CURRENCY_CODE).getSymbol(locale)

    fun money(cents: Long): String = synchronized(currency) { currency.format(BigDecimal.valueOf(cents, 2)) }

    fun monthYear(month: YearMonth): String =
        monthYear.format(month).replaceFirstChar { it.titlecase(localeForCase) }

    fun shortMonth(month: YearMonth): String = shortMonthYear.format(month).replace(".", "")

    /** Mês abreviado para eixos de gráfico ("nov", "Nov"). */
    fun monthShort(month: YearMonth): String =
        monthShort.format(month).replace(".", "").take(3).replaceFirstChar { it.titlecase(localeForCase) }

    /** Valor curto para eixos ("R$ 1,2 mil" / "R$1.2K"). */
    fun compactMoney(cents: Long): String =
        "$currencySymbol ${synchronized(compact) { compact.format(cents / 100.0) }}"

    fun dayMonth(date: LocalDate): String = dayMonth.format(date)

    fun fullDate(date: LocalDate): String = fullDate.format(date)

    companion object {
        const val CURRENCY_CODE = "BRL"
    }
}

@Composable
fun rememberFinanceFormatter(): FinanceFormatter {
    val locale = currentLocale()
    return remember(locale) { FinanceFormatter(locale) }
}
