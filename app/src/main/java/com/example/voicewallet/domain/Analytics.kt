package com.example.voicewallet.domain

import com.example.voicewallet.data.BalanceAdjustmentEntity
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

enum class AnalyticsPeriod {
    THIS_MONTH, LAST_MONTH, LAST_3_MONTHS, THIS_YEAR, ALL;

    /** [from, to) в миллисекундах; null — без границы. */
    fun range(today: LocalDate, zone: ZoneId): Pair<Long?, Long?> {
        fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val firstOfMonth = today.withDayOfMonth(1)
        return when (this) {
            THIS_MONTH -> ms(firstOfMonth) to ms(firstOfMonth.plusMonths(1))
            LAST_MONTH -> ms(firstOfMonth.minusMonths(1)) to ms(firstOfMonth)
            LAST_3_MONTHS -> ms(firstOfMonth.minusMonths(2)) to ms(firstOfMonth.plusMonths(1))
            THIS_YEAR -> ms(today.withDayOfYear(1)) to ms(today.withDayOfYear(1).plusYears(1))
            ALL -> null to null
        }
    }

    /**
     * Сопоставимый прошлый отрезок. Незаконченный период сравнивается с теми же днями прошлого, а не с целым:
     * иначе в начале месяца любые расходы выглядели бы «сильно меньше». Для «за всё время» сравнивать не с чем.
     */
    fun previousRange(today: LocalDate, zone: ZoneId): Pair<Long, Long>? {
        fun ms(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        val firstOfMonth = today.withDayOfMonth(1)
        val monthDone = today.dayOfMonth == today.lengthOfMonth()
        // Конец (не включая): тот же день [months] месяцев назад; в последний день месяца — конец того месяца.
        fun sameDayBack(months: Long) =
            if (monthDone) firstOfMonth.minusMonths(months - 1) else today.minusMonths(months).plusDays(1)
        return when (this) {
            THIS_MONTH -> ms(firstOfMonth.minusMonths(1)) to ms(sameDayBack(1))
            LAST_MONTH -> ms(firstOfMonth.minusMonths(2)) to ms(firstOfMonth.minusMonths(1))
            LAST_3_MONTHS -> ms(firstOfMonth.minusMonths(5)) to ms(sameDayBack(3))
            THIS_YEAR -> ms(today.withDayOfYear(1).minusYears(1)) to ms(today.minusYears(1).plusDays(1))
            ALL -> null
        }
    }

    /** Текущий период только по сегодня — то, что сравнивается с [previousRange]. */
    fun comparedRange(today: LocalDate, zone: ZoneId): Pair<Long?, Long?> {
        val (from, to) = range(today, zone)
        val tomorrow = today.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return from to (to?.coerceAtMost(tomorrow) ?: tomorrow)
    }
}

/** Можно ли честно сравнить с прошлым отрезком. */
enum class PeriodComparison {
    OK,

    /** За прошлый отрезок записей нет. */
    NO_RECORDS,

    /** Записи начались посреди прошлого отрезка: проценты были бы нечестными. */
    PARTIAL_HISTORY,
}

/** Расходы категории в двух отрезках. */
data class CategoryDelta(val categoryKey: String, val currentMinor: Long, val previousMinor: Long) {
    val deltaMinor: Long get() = currentMinor - previousMinor
}

data class AccountTotal(val accountId: Long, val incomeMinor: Long, val expenseMinor: Long)
data class MonthPoint(val month: YearMonth, val incomeMinor: Long, val expenseMinor: Long)

data class AnalyticsResult(
    val incomeMinor: Long = 0,
    val expenseMinor: Long = 0,
    /** Сумма ручных корректировок за период (со знаком). Показывается отдельно, в доходы/расходы не входит. */
    val adjustmentsMinor: Long = 0,
    val expenseByCategory: List<CategoryTotal> = emptyList(),
    val byAccount: List<AccountTotal> = emptyList(),
    val monthly: List<MonthPoint> = emptyList(),
    val largest: List<TransactionEntity> = emptyList(),
) {
    val differenceMinor: Long get() = incomeMinor - expenseMinor
}

/**
 * Аналитика по операциям. Принимает только доходы/расходы и корректировки.
 * Переводы между своими счетами в функцию не передаются вовсе, поэтому не могут исказить итоги.
 */
object Analytics {

    private const val DAY_MILLIS = 24 * 60 * 60 * 1000L

    fun compute(
        txs: List<TransactionEntity>,
        adjustments: List<BalanceAdjustmentEntity>,
        accountId: Long?,
        fromMillis: Long?,
        toMillis: Long?,
        zone: ZoneId,
        largestLimit: Int = 5,
        maxMonths: Int = 12,
    ): AnalyticsResult {
        fun inRange(t: Long) = (fromMillis == null || t >= fromMillis) && (toMillis == null || t < toMillis)
        val selected = txs.filter { (accountId == null || it.accountId == accountId) && inRange(it.timestamp) }
        val expenses = selected.filter { it.type == TxType.EXPENSE }
        val income = selected.filter { it.type == TxType.INCOME }
        val expenseTotal = expenses.sumOf { it.amountMinor }

        val byCategory = expenses.groupBy { it.categoryKey }.map { (key, list) ->
            val sum = list.sumOf { it.amountMinor }
            CategoryTotal(key, sum, if (expenseTotal > 0) sum.toFloat() / expenseTotal else 0f)
        }.sortedByDescending { it.amountMinor }

        val byAccount = selected.groupBy { it.accountId }.map { (id, list) ->
            AccountTotal(
                id,
                list.filter { it.type == TxType.INCOME }.sumOf { it.amountMinor },
                list.filter { it.type == TxType.EXPENSE }.sumOf { it.amountMinor },
            )
        }.sortedByDescending { it.expenseMinor }

        val adjSum = adjustments
            .filter { (accountId == null || it.accountId == accountId) && inRange(it.timestamp) }
            .sumOf { it.deltaMinor }

        return AnalyticsResult(
            incomeMinor = income.sumOf { it.amountMinor },
            expenseMinor = expenseTotal,
            adjustmentsMinor = adjSum,
            expenseByCategory = byCategory,
            byAccount = byAccount,
            monthly = monthly(selected, zone, maxMonths),
            largest = expenses.sortedByDescending { it.amountMinor }.take(largestLimit),
        )
    }

    /** Помесячная динамика: непрерывный ряд месяцев от первой до последней операции (не больше [maxMonths] последних). */
    fun monthly(txs: List<TransactionEntity>, zone: ZoneId, maxMonths: Int = 12): List<MonthPoint> {
        if (txs.isEmpty()) return emptyList()
        fun ym(t: Long) = YearMonth.from(Instant.ofEpochMilli(t).atZone(zone))
        val byMonth = txs.groupBy { ym(it.timestamp) }
        val first = byMonth.keys.min()
        val last = byMonth.keys.max()
        val result = ArrayList<MonthPoint>()
        var m = first
        while (!m.isAfter(last)) {
            val list = byMonth[m].orEmpty()
            result += MonthPoint(
                m,
                list.filter { it.type == TxType.INCOME }.sumOf { it.amountMinor },
                list.filter { it.type == TxType.EXPENSE }.sumOf { it.amountMinor },
            )
            m = m.plusMonths(1)
        }
        return result.takeLast(maxMonths)
    }

    fun comparison(firstRecordMillis: Long?, previousFrom: Long, previousTo: Long): PeriodComparison = when {
        firstRecordMillis == null || firstRecordMillis >= previousTo -> PeriodComparison.NO_RECORDS
        firstRecordMillis >= previousFrom + DAY_MILLIS -> PeriodComparison.PARTIAL_HISTORY
        else -> PeriodComparison.OK
    }

    /** Все категории обоих отрезков, включая исчезнувшие; сначала самые большие изменения. */
    fun compareCategories(current: List<CategoryTotal>, previous: List<CategoryTotal>): List<CategoryDelta> {
        val now = current.associate { it.categoryKey to it.amountMinor }
        val before = previous.associate { it.categoryKey to it.amountMinor }
        return (now.keys + before.keys)
            .map { CategoryDelta(it, now[it] ?: 0, before[it] ?: 0) }
            .sortedWith(compareByDescending<CategoryDelta> { kotlin.math.abs(it.deltaMinor) }.thenBy { it.categoryKey })
    }

    /** Расходы, записанные подтверждением расписаний, за отрезок [from, to). */
    fun recordedBySchedule(
        txs: List<TransactionEntity>,
        linkedIds: Set<Long>,
        accountId: Long?,
        fromMillis: Long?,
        toMillis: Long?,
    ): List<TransactionEntity> = txs.filter {
        it.type == TxType.EXPENSE && it.id in linkedIds && (accountId == null || it.accountId == accountId) &&
            (fromMillis == null || it.timestamp >= fromMillis) && (toMillis == null || it.timestamp < toMillis)
    }

    /** Изменение в процентах относительно прежнего значения; null, если сравнивать не с чем (прежнее = 0). */
    fun changePercent(current: Long, previous: Long): Int? =
        if (previous <= 0) null else ((current - previous) * 100 / previous).toInt()
}
