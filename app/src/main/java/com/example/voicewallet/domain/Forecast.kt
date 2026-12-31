package com.example.voicewallet.domain

import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

enum class ForecastHorizon {
    MONTH_END, DAYS_30, DAYS_90, YEAR;

    /** Последний день периода включительно. */
    fun end(today: LocalDate): LocalDate = when (this) {
        MONTH_END -> today.withDayOfMonth(today.lengthOfMonth())
        DAYS_30 -> today.plusDays(30)
        DAYS_90 -> today.plusDays(90)
        YEAR -> today.plusYears(1)
    }
}

/** Один ожидаемый платёж или доход. Просроченный (не подтверждён) учитывается как ожидаемый сегодня. */
data class ForecastEvent(val schedule: RecurringEntity, val date: LocalDate, val overdue: Boolean)

data class Forecast(
    val endDate: LocalDate,
    /** Факт: текущий остаток по записанным операциям. */
    val startMinor: Long,
    val incomeMinor: Long = 0,
    val expenseMinor: Long = 0,
    val events: List<ForecastEvent> = emptyList(),
    /** Самый низкий остаток внутри периода и его дата. */
    val lowestMinor: Long = startMinor,
    val lowestDate: LocalDate? = null,
    /** Первый день, когда остаток уходит в минус. */
    val negativeFrom: LocalDate? = null,
    val overdueCount: Int = 0,
    val pausedCount: Int = 0,
    /** Расписания на архивных счетах: не учитываются. */
    val archivedCount: Int = 0,
    val noOperations: Boolean = false,
    /** Средние расходы в день вне расписаний; null, если истории меньше [Forecasting.MIN_HISTORY_DAYS] дней. */
    val otherPerDayMinor: Long? = null,
    val historyDays: Int = 0,
) {
    val endMinor: Long get() = startMinor + incomeMinor - expenseMinor

    /** Есть из чего строить прогноз. Без этого остаток в будущем не показываем. */
    val hasData: Boolean get() = events.isNotEmpty()
    val noIncome: Boolean get() = events.none { it.schedule.type == TxType.INCOME }
    val noExpense: Boolean get() = events.none { it.schedule.type == TxType.EXPENSE }
}

/**
 * Прогноз = факт + только то, что пользователь сам внёс в расписания. Обычные траты в остаток
 * не подмешиваются: они выводятся отдельно как ориентир.
 */
object Forecasting {
    const val MIN_HISTORY_DAYS = 30
    private const val HISTORY_WINDOW = 90

    fun build(
        today: LocalDate,
        horizon: ForecastHorizon,
        balanceMinor: Long,
        schedules: List<RecurringEntity>,
        activeAccounts: Set<Long>,
        transactions: List<TransactionEntity>,
        fromSchedules: Set<Long>,
        zone: ZoneId,
        /** Разовые платежи, которые уже записаны или пропущены: это не «пауза». */
        finished: Set<Long> = emptySet(),
        /** Другой последний день прогноза (помощник: «через полгода», «до зарплаты»). */
        endOverride: LocalDate? = null,
    ): Forecast {
        val end = endOverride ?: horizon.end(today)
        val (usable, archived) = schedules.filter { it.isEnabled }.partition { it.accountId in activeAccounts }
        val events = usable.flatMap { s ->
            val anchor = LocalDate.ofEpochDay(s.anchorDay)
            Recurrence.between(anchor, s.period, LocalDate.ofEpochDay(s.nextDay), end)
                .map { ForecastEvent(s, maxOf(it, today), overdue = it.isBefore(today)) }
        }.sortedWith(
            // В один день расходы раньше доходов: так нехватка денег не прячется.
            compareBy<ForecastEvent>({ it.date }, { it.schedule.type == TxType.INCOME }, { it.schedule.id }),
        )

        var running = balanceMinor
        var lowest = balanceMinor
        var lowestDate: LocalDate? = null
        var negativeFrom: LocalDate? = if (balanceMinor < 0) today else null
        for (e in events) {
            running += if (e.schedule.type == TxType.INCOME) e.schedule.amountMinor else -e.schedule.amountMinor
            if (running < lowest) {
                lowest = running
                lowestDate = e.date
            }
            if (running < 0 && negativeFrom == null) negativeFrom = e.date
        }

        // Платёж из расписания, внесённый вручную, тоже не относится к «прочим тратам».
        val scheduled = schedules.filter { it.type == TxType.EXPENSE }.map { it.categoryKey to it.amountMinor }.toSet()
        val dated = transactions.map { it to Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
        val first = dated.minOfOrNull { it.second }
        val historyDays = if (first == null) 0 else (ChronoUnit.DAYS.between(first, today).toInt() + 1).coerceAtLeast(0)
        val perDay = if (historyDays < MIN_HISTORY_DAYS) null else {
            val window = minOf(historyDays, HISTORY_WINDOW)
            val from = today.minusDays(window - 1L)
            dated.filter { (tx, date) ->
                tx.type == TxType.EXPENSE && tx.id !in fromSchedules && (tx.categoryKey to tx.amountMinor) !in scheduled && !date.isBefore(from) && !date.isAfter(today)
            }.sumOf { it.first.amountMinor } / window
        }

        return Forecast(
            endDate = end,
            startMinor = balanceMinor,
            incomeMinor = events.filter { it.schedule.type == TxType.INCOME }.sumOf { it.schedule.amountMinor },
            expenseMinor = events.filter { it.schedule.type == TxType.EXPENSE }.sumOf { it.schedule.amountMinor },
            events = events,
            lowestMinor = lowest,
            lowestDate = lowestDate,
            negativeFrom = negativeFrom,
            overdueCount = events.count { it.overdue },
            pausedCount = schedules.count { !it.isEnabled && it.id !in finished },
            archivedCount = archived.size,
            noOperations = transactions.isEmpty(),
            otherPerDayMinor = perDay,
            historyDays = historyDays,
        )
    }
}
