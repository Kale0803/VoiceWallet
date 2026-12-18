package com.example.voicewallet.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat

object Money {
    /** "1 250,5" -> 125050. Возвращает null, если строка не число. */
    fun toMinor(text: String): Long? =
        text.replace(Regex("[\\s\u00A0]"), "")
            .replace(',', '.')
            .toBigDecimalOrNull()
            ?.movePointRight(2)
            ?.setScale(0, RoundingMode.HALF_UP)
            ?.toLong()

    /** Для поля ввода: 125050 -> "1250.5". */
    fun plain(minor: Long): String =
        BigDecimal(minor).movePointLeft(2).stripTrailingZeros().toPlainString()

    /** Для отображения: 125050 -> "1,250.5" (по локали устройства). */
    fun format(minor: Long): String =
        DecimalFormat("#,##0.##").format(BigDecimal(minor).movePointLeft(2))
}
