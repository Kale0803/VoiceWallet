package com.example.voicewallet.domain

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat

object Money {
    /** Предел одной суммы (10 млрд сомов): защита от переполнения; тот же предел проверяет резервная копия. */
    const val MAX_MINOR = 1_000_000_000_000L

    /**
     * "1 250,5" -> 125050. Возвращает null, если строка не число, больше [MAX_MINOR] или в ней больше двух
     * знаков после разделителя: «1,200» иначе молча превратилось бы в 1,2 сома.
     */
    fun toMinor(text: String): Long? {
        val value = text.replace(Regex("[\\s\u00A0]"), "")
            .replace(',', '.')
            .toBigDecimalOrNull() ?: return null
        if (value.scale() > 2 || value.abs() > BigDecimal.valueOf(MAX_MINOR, 2)) return null
        return value.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
    }

    /** Для поля ввода: 125050 -> "1250.5". */
    fun plain(minor: Long): String =
        BigDecimal(minor).movePointLeft(2).stripTrailingZeros().toPlainString()

    /** Для отображения: 125050 -> "1,250.5" (по локали устройства). */
    fun format(minor: Long): String =
        DecimalFormat("#,##0.##").format(BigDecimal(minor).movePointLeft(2))

    /** Точки вместо суммы, когда включено «скрывать баланс». */
    const val MASK = "• • • •"

    /** [format], но вместо цифр — [MASK], если [hidden]. Сама сумма при этом никуда не логируется. */
    fun masked(minor: Long, hidden: Boolean): String = if (hidden) MASK else format(minor)
}
