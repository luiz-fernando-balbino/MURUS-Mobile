package com.luizfb.myapplication.finance.domain

/**
 * Converte o texto digitado em centavos, sem passar por ponto flutuante.
 *
 * Aceita "23,99", "23.99", "1.234,56", "1,234.56", "R$ 50" e "50". Quando há
 * vírgula e ponto, o último separador é o decimal. Com um único tipo de
 * separador, ele é tratado como milhar se aparecer mais de uma vez ou se vier
 * seguido de exatamente três dígitos ("1.234" = mil duzentos e trinta e quatro;
 * "12,5" = doze reais e cinquenta centavos).
 */
object MoneyParser {

    private const val MAX_CENTS = 99_999_999_999L // R$ 999.999.999,99

    fun parseCents(input: String): Long? {
        val cleaned = input.filter { it.isDigit() || it == ',' || it == '.' || it == '-' }
        if (cleaned.isEmpty() || '-' in cleaned) return null

        val lastComma = cleaned.lastIndexOf(',')
        val lastDot = cleaned.lastIndexOf('.')
        val decimalIndex = when {
            lastComma >= 0 && lastDot >= 0 -> maxOf(lastComma, lastDot)
            lastComma >= 0 -> decimalIndexFor(cleaned, ',')
            lastDot >= 0 -> decimalIndexFor(cleaned, '.')
            else -> -1
        }

        val integerPart: String
        val fractionPart: String
        if (decimalIndex >= 0) {
            integerPart = cleaned.substring(0, decimalIndex).filter(Char::isDigit)
            fractionPart = cleaned.substring(decimalIndex + 1).filter(Char::isDigit)
        } else {
            integerPart = cleaned.filter(Char::isDigit)
            fractionPart = ""
        }
        if (fractionPart.length > 2) return null
        if (integerPart.isEmpty() && fractionPart.isEmpty()) return null
        if (integerPart.length > 12) return null

        val reais = integerPart.ifEmpty { "0" }.toLong()
        val cents = fractionPart.padEnd(2, '0').toLong()
        val total = reais * 100 + cents
        return total.takeIf { it in 0..MAX_CENTS }
    }

    /** Índice do separador decimal quando só um tipo de separador aparece, ou -1 se for de milhar. */
    private fun decimalIndexFor(text: String, separator: Char): Int {
        val occurrences = text.count { it == separator }
        val last = text.lastIndexOf(separator)
        if (occurrences > 1) return -1
        val digitsAfter = text.length - last - 1
        val digitsBefore = last
        val looksLikeThousands = digitsAfter == 3 && digitsBefore in 1..3 && text[0] != '0'
        return if (looksLikeThousands) -1 else last
    }
}
