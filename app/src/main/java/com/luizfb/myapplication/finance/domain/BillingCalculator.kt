package com.luizfb.myapplication.finance.domain

import com.luizfb.myapplication.finance.domain.model.FinancialEntity
import java.time.LocalDate
import java.time.YearMonth

/**
 * Regras de ciclo de fatura.
 *
 * Convenção: a fatura é identificada pelo mês do **vencimento** (como os bancos
 * brasileiros fazem: "fatura de novembro" vence em novembro).
 *
 * Com fechamento dia 20 e vencimento dia 27:
 * - compra em 10/out → fecha 20/out → vence 27/out → fatura de outubro;
 * - compra em 20/out ou depois → fecha 20/nov → fatura de novembro
 *   (o dia do fechamento já pertence à fatura seguinte, como o "melhor dia de compra").
 *
 * Se o vencimento for antes do fechamento no calendário (ex.: fecha 28, vence 5),
 * a fatura vence no mês seguinte ao fechamento.
 *
 * Dias maiores que o tamanho do mês (ex.: 31 em fevereiro) usam o último dia do mês.
 */
object BillingCalculator {

    /** Mês em que uma compra feita em [purchaseDate] é cobrada. */
    fun billingMonth(entity: FinancialEntity, purchaseDate: LocalDate): YearMonth {
        val purchaseMonth = YearMonth.from(purchaseDate)
        if (!entity.hasBillingCycle) return purchaseMonth
        val closingDay = entity.closingDay!!
        val closingThisMonth = purchaseMonth.atClampedDay(closingDay)
        val closingMonth = if (purchaseDate.isBefore(closingThisMonth)) purchaseMonth else purchaseMonth.plusMonths(1)
        return if (dueFallsInClosingMonth(entity)) closingMonth else closingMonth.plusMonths(1)
    }

    /** Data de fechamento da fatura de [invoiceMonth]. */
    fun closingDate(entity: FinancialEntity, invoiceMonth: YearMonth): LocalDate {
        require(entity.hasBillingCycle) { "Entity ${entity.id} has no billing cycle" }
        val closingMonth = if (dueFallsInClosingMonth(entity)) invoiceMonth else invoiceMonth.minusMonths(1)
        return closingMonth.atClampedDay(entity.closingDay!!)
    }

    /** Data de vencimento da fatura de [invoiceMonth]. */
    fun dueDate(entity: FinancialEntity, invoiceMonth: YearMonth): LocalDate {
        require(entity.hasBillingCycle) { "Entity ${entity.id} has no billing cycle" }
        return invoiceMonth.atClampedDay(entity.dueDay!!)
    }

    private fun dueFallsInClosingMonth(entity: FinancialEntity) = entity.dueDay!! > entity.closingDay!!

    private fun YearMonth.atClampedDay(day: Int): LocalDate = atDay(day.coerceIn(1, lengthOfMonth()))
}
