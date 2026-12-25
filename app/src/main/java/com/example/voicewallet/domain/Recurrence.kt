package com.example.voicewallet.domain

import com.example.voicewallet.data.RepeatPeriod
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Даты расписания. Каждая считается от исходной даты (anchor), а не от предыдущей:
 * 31 января → 28 (29) февраля → 31 марта; 29 февраля → 28 февраля в обычный год и снова 29-го в високосный.
 */
object Recurrence {
    /** [index]-я дата расписания, 0 — сама [anchor]. */
    fun occurrence(anchor: LocalDate, period: RepeatPeriod, index: Long): LocalDate = when (period) {
        RepeatPeriod.ONCE -> anchor
        RepeatPeriod.DAILY -> anchor.plusDays(index)
        RepeatPeriod.WEEKLY -> anchor.plusWeeks(index)
        RepeatPeriod.MONTHLY -> anchor.plusMonths(index)
        RepeatPeriod.YEARLY -> anchor.plusYears(index)
    }

    /** Первая дата расписания не раньше [day]; null, если разовая дата уже прошла. */
    fun firstOnOrAfter(anchor: LocalDate, period: RepeatPeriod, day: LocalDate): LocalDate? {
        if (!anchor.isBefore(day)) return anchor
        val unit = when (period) {
            RepeatPeriod.ONCE -> return null
            RepeatPeriod.DAILY -> ChronoUnit.DAYS
            RepeatPeriod.WEEKLY -> ChronoUnit.WEEKS
            RepeatPeriod.MONTHLY -> ChronoUnit.MONTHS
            RepeatPeriod.YEARLY -> ChronoUnit.YEARS
        }
        // Оценка снизу, дальше шагаем: из-за коротких месяцев between может отстать на один период.
        var index = maxOf(0L, unit.between(anchor, day) - 1)
        while (occurrence(anchor, period, index).isBefore(day)) index++
        return occurrence(anchor, period, index)
    }

    /** Следующая дата строго после [day]. */
    fun after(anchor: LocalDate, period: RepeatPeriod, day: LocalDate): LocalDate? =
        firstOnOrAfter(anchor, period, day.plusDays(1))

    /** Все даты от [from] до [to] включительно, не больше [limit]. */
    fun between(anchor: LocalDate, period: RepeatPeriod, from: LocalDate, to: LocalDate, limit: Int = 1_000): List<LocalDate> {
        val out = ArrayList<LocalDate>()
        var date = firstOnOrAfter(anchor, period, from)
        while (date != null && !date.isAfter(to) && out.size < limit) {
            out += date
            date = after(anchor, period, date)
        }
        return out
    }
}
