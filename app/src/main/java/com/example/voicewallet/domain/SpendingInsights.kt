package com.example.voicewallet.domain

import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import kotlin.math.abs

/**
 * Пороги правил аналитики. Все в одном месте: их можно прочитать, проверить тестами и подкрутить.
 * Суммы в минорных единицах (100 = 1 сом).
 */
object InsightRules {
    /** Меньше дней истории — выводов не делаем, показываем только итоги. */
    const val MIN_HISTORY_DAYS = 7

    /** Меньше расходов в истории — то же самое. */
    const val MIN_EXPENSES = 5

    /** Рост категории: не меньше этого процента и не меньше этой суммы (и не меньше доли от прошлых расходов). */
    const val GROWTH_MIN_PERCENT = 30
    const val GROWTH_MIN_MINOR = 50_000L
    const val GROWTH_MIN_SHARE_OF_PREVIOUS_TOTAL = 5

    /** Если одна покупка даёт столько процентов суммы категории, рост объясняется ею, а не привычкой. */
    const val ONE_OFF_SHARE_PERCENT = 60

    const val RECURRING_MIN_OCCURRENCES = 3
    const val RECURRING_MAX_WINDOW = 6

    /** Допуск суммы повторяющегося платежа относительно типичной (медианы). */
    const val AMOUNT_TOLERANCE_PERCENT = 15

    /** Необычно крупный расход: от стольки прошлых расходов категории, в стольки раз больше типичного и не меньше суммы. */
    const val UNUSUAL_MIN_SAMPLES = 5
    const val UNUSUAL_FACTOR = 3
    const val UNUSUAL_MIN_MINOR = 100_000L
    const val UNUSUAL_LOOKBACK_DAYS = 180
    const val UNUSUAL_WINDOW_DAYS = 30

    /** Оценка «по текущему темпу»: не раньше, чем через столько дней месяца и по стольки расходам. */
    const val PACE_MIN_DAYS = 7
    const val PACE_MIN_EXPENSES = 5

    /** Ориентир лимита: сколько полных месяцев истории нужно и сколько берём. */
    const val BUDGET_MIN_MONTHS = 2
    const val BUDGET_MAX_MONTHS = 3
    const val MAX_RISES = 3
    const val MAX_UNUSUAL = 2
    const val MAX_RECURRING = 5
}

/** Отрезок дат, обе границы включительно. */
data class DateSpan(val from: LocalDate, val to: LocalDate) {
    val days: Int get() = (ChronoUnit.DAYS.between(from, to) + 1).toInt()
    operator fun contains(day: LocalDate): Boolean = !day.isBefore(from) && !day.isAfter(to)
}

data class CategoryAmount(val categoryKey: String, val amountMinor: Long, val count: Int)

data class PeriodTotals(
    val span: DateSpan,
    val expenseMinor: Long,
    val incomeMinor: Long,
    val expenseCount: Int,
    /** Расходы по категориям, по убыванию. */
    val byCategory: List<CategoryAmount>,
)

enum class OverviewScope { WEEK, MONTH }

enum class ComparisonState {
    /** Есть что сравнивать. */
    OK,

    /** Записей ещё нет. */
    NO_DATA,

    /** История началась позже начала прошлого периода: сравнение было бы нечестным, процентов нет. */
    HISTORY_TOO_SHORT,

    /** В прошлом периоде расходов не было: процент считать не от чего. */
    PREVIOUS_HAS_NO_EXPENSES,
}

enum class DataLevel {
    /** Ни одной операции. */
    EMPTY,

    /** Мало истории: показываем итоги, выводов не делаем. */
    TOO_LITTLE,
    ENOUGH,
}

enum class ChangeKind {
    /** Категория выросла. */
    GROWTH,

    /** В прошлом периоде в категории расходов не было. */
    NEW,

    /** Рост почти целиком из-за одной покупки. */
    ONE_OFF,
}

data class CategoryChange(
    val categoryKey: String,
    val currentMinor: Long,
    val previousMinor: Long,
    val currentCount: Int,
    val previousCount: Int,
    /** null, если в прошлом периоде расходов в категории не было. */
    val percent: Int?,
    val kind: ChangeKind,
    /** Самая крупная операция категории в текущем периоде: по ней видно, что стоит за суммой. */
    val largest: TransactionEntity,
) {
    val deltaMinor: Long get() = currentMinor - previousMinor
}

data class MonthAmount(val month: YearMonth, val amountMinor: Long)

/** Ориентир месячного лимита по полным месяцам истории. Лимит сам не создаётся. */
data class BudgetSuggestion(val limitMinor: Long, val months: List<MonthAmount>)

sealed interface Insight {
    /** Категория заметно выросла по сравнению с таким же по длине прошлым периодом. */
    data class CategoryRise(
        val scope: OverviewScope,
        val change: CategoryChange,
        val currentSpan: DateSpan,
        val previousSpan: DateSpan,
        val budgetSuggestion: BudgetSuggestion?,
    ) : Insight

    /** Платёж повторяется с одинаковым шагом и почти одинаковой суммой. */
    data class RecurringFound(val payment: RecurringCandidate) : Insight

    /** Расход намного крупнее обычных расходов своей категории. */
    data class UnusualExpense(
        val tx: TransactionEntity,
        val typicalMinor: Long,
        val samples: Int,
    ) : Insight

    /** Сколько потрачено к этому дню месяца и сколько это в день. */
    data class MonthPace(
        val spentMinor: Long,
        val elapsedDays: Int,
        val daysInMonth: Int,
        val expenseCount: Int,
        /** Фактический средний расход в день. Сумму на конец месяца не достраиваем: это был бы прогноз. */
        val perDayMinor: Long,
        /** Расходы за весь прошлый месяц; null, если история начинается позже его начала. */
        val previousMonthMinor: Long?,
    ) : Insight
}

data class RecurringCandidate(
    /** Заметка последней операции (как её видел пользователь). */
    val note: String,
    val categoryKey: String,
    val period: RepeatPeriod,
    /** Типичная сумма (медиана). */
    val typicalMinor: Long,
    /** Операции, по которым платёж признан повторяющимся, по времени. */
    val occurrences: List<TransactionEntity>,
    /** Ориентировочная следующая дата: последняя + шаг. Это оценка по истории, а не обещание. */
    val nextExpected: LocalDate,
    /** Уже есть расписание с такой категорией, периодом и суммой. */
    val alreadyScheduled: Boolean,
)

data class SpendingOverview(
    val scope: OverviewScope,
    /** Итоги периода целиком (месяц — с 1-го числа по сегодня; неделя — последние 7 дней). */
    val current: PeriodTotals,
    /** Начало текущего периода той же длины, что и [previous]. Совпадает с [current], если длины равны. */
    val compared: PeriodTotals,
    /** Сопоставимый прошлый период; null, если истории не хватает. */
    val previous: PeriodTotals?,
    val comparison: ComparisonState,
    val expenseChangePercent: Int?,
    /** Прошлый месяц короче: сравниваются первые N дней обоих месяцев. */
    val comparedShorter: Boolean,
    val rises: List<Insight.CategoryRise>,
)

data class AnalysisReport(
    val today: LocalDate,
    val level: DataLevel,
    val historyDays: Int,
    val expenseCount: Int,
    val firstRecordDay: LocalDate?,
    val week: SpendingOverview?,
    val month: SpendingOverview?,
    val recurring: List<Insight.RecurringFound>,
    val unusual: List<Insight.UnusualExpense>,
    val pace: Insight.MonthPace?,
) {
    /** Вывод есть хотя бы один. */
    val hasInsights: Boolean
        get() = recurring.isNotEmpty() || unusual.isNotEmpty() || pace != null ||
            (week?.rises?.isNotEmpty() == true) || (month?.rises?.isNotEmpty() == true)
}

/**
 * Аналитика расходов по истории операций. Чистый Kotlin, ничего не пишет и никуда не отправляет:
 * считает только по переданным операциям (переводы между счетами и корректировки сюда не попадают),
 * категории берёт те, что уже стоят у операций (их выставила обычная категоризация или сам пользователь).
 * Каждый вывод хранит операции и периоды, из которых он получен, чтобы экран мог показать основание.
 */
object SpendingAnalysis {

    private class Dated(val tx: TransactionEntity, val day: LocalDate)

    fun build(
        txs: List<TransactionEntity>,
        schedules: List<RecurringEntity>,
        categoriesWithBudget: Set<String>,
        today: LocalDate,
        zone: ZoneId,
    ): AnalysisReport {
        val dated = txs
            .map { Dated(it, Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate()) }
            .filter { !it.day.isAfter(today) }
        if (dated.isEmpty()) {
            return AnalysisReport(today, DataLevel.EMPTY, 0, 0, null, null, null, emptyList(), emptyList(), null)
        }
        val first = LocalDate.ofEpochDay(dated.minOf { it.day.toEpochDay() })
        val historyDays = (ChronoUnit.DAYS.between(first, today) + 1).toInt()
        val expenseCount = dated.count { it.tx.type == TxType.EXPENSE }
        val enough = historyDays >= InsightRules.MIN_HISTORY_DAYS && expenseCount >= InsightRules.MIN_EXPENSES
        val level = if (enough) DataLevel.ENOUGH else DataLevel.TOO_LITTLE

        // Регулярные платежи ищутся раньше роста: платёж, выпавший на один из двух периодов, ростом не считается.
        val recurring = if (enough) recurringPayments(dated, schedules, today) else emptyList()
        val week = overview(OverviewScope.WEEK, dated, first, today, enough, categoriesWithBudget, recurring)
        val month = overview(OverviewScope.MONTH, dated, first, today, enough, categoriesWithBudget, recurring)

        if (!enough) {
            return AnalysisReport(today, level, historyDays, expenseCount, first, week, month, emptyList(), emptyList(), null)
        }

        val oneOffIds = (week.rises + month.rises).filter { it.change.kind == ChangeKind.ONE_OFF }.map { it.change.largest.id }.toSet()
        return AnalysisReport(
            today = today,
            level = level,
            historyDays = historyDays,
            expenseCount = expenseCount,
            firstRecordDay = first,
            week = week,
            month = month,
            recurring = recurring.map { Insight.RecurringFound(it) },
            unusual = unusualExpenses(dated, today).filter { it.tx.id !in oneOffIds },
            pace = monthPace(dated, first, today),
        )
    }

    // ---- итоги и сравнение ----

    private fun totals(dated: List<Dated>, span: DateSpan): PeriodTotals {
        val inSpan = dated.filter { it.day in span }
        val expenses = inSpan.filter { it.tx.type == TxType.EXPENSE }
        val byCategory = expenses.groupBy { it.tx.categoryKey }
            .map { (key, list) -> CategoryAmount(key, list.sumOf { it.tx.amountMinor }, list.size) }
            .sortedWith(compareByDescending<CategoryAmount> { it.amountMinor }.thenBy { it.categoryKey })
        return PeriodTotals(
            span = span,
            expenseMinor = expenses.sumOf { it.tx.amountMinor },
            incomeMinor = inSpan.filter { it.tx.type == TxType.INCOME }.sumOf { it.tx.amountMinor },
            expenseCount = expenses.size,
            byCategory = byCategory,
        )
    }

    /**
     * Неделя: последние 7 дней против предыдущих 7. Месяц: с 1-го числа по сегодня против тех же дней
     * прошлого месяца; если прошлый месяц короче, берутся его первые дни и столько же первых дней текущего.
     */
    private fun overview(
        scope: OverviewScope,
        dated: List<Dated>,
        first: LocalDate,
        today: LocalDate,
        enough: Boolean,
        categoriesWithBudget: Set<String>,
        recurring: List<RecurringCandidate>,
    ): SpendingOverview {
        val (currentSpan, comparedSpan, previousSpan) = when (scope) {
            OverviewScope.WEEK -> {
                val week = DateSpan(today.minusDays(6), today)
                Triple(week, week, DateSpan(today.minusDays(13), today.minusDays(7)))
            }
            OverviewScope.MONTH -> {
                val start = today.withDayOfMonth(1)
                val prevMonth = YearMonth.from(today).minusMonths(1)
                val n = minOf(today.dayOfMonth, prevMonth.lengthOfMonth())
                Triple(
                    DateSpan(start, today),
                    DateSpan(start, start.plusDays(n - 1L)),
                    DateSpan(prevMonth.atDay(1), prevMonth.atDay(n)),
                )
            }
        }
        val current = totals(dated, currentSpan)
        val compared = if (comparedSpan == currentSpan) current else totals(dated, comparedSpan)
        val covered = !first.isAfter(previousSpan.from)
        val previous = if (covered) totals(dated, previousSpan) else null
        val state = when {
            previous == null -> ComparisonState.HISTORY_TOO_SHORT
            previous.expenseMinor == 0L -> ComparisonState.PREVIOUS_HAS_NO_EXPENSES
            else -> ComparisonState.OK
        }
        val percent = if (state == ComparisonState.OK && previous != null) {
            Analytics.changePercent(compared.expenseMinor, previous.expenseMinor)
        } else {
            null
        }
        val rises = if (enough && state == ComparisonState.OK && previous != null) {
            categoryRises(scope, dated, first, today, compared, previous, categoriesWithBudget, recurring)
        } else {
            emptyList()
        }
        return SpendingOverview(
            scope = scope,
            current = current,
            compared = compared,
            previous = previous,
            comparison = state,
            expenseChangePercent = percent,
            comparedShorter = compared.span != current.span,
            rises = rises,
        )
    }

    // ---- рост по категориям ----

    private fun categoryRises(
        scope: OverviewScope,
        dated: List<Dated>,
        first: LocalDate,
        today: LocalDate,
        compared: PeriodTotals,
        previous: PeriodTotals,
        categoriesWithBudget: Set<String>,
        recurring: List<RecurringCandidate>,
    ): List<Insight.CategoryRise> {
        // Операции регулярных платежей, у которых в прошлом периоде не было ни одного списания.
        val previousIds = dated.filter { it.day in previous.span }.map { it.tx.id }.toSet()
        val onlyNow = recurring
            .filter { r -> r.occurrences.none { it.id in previousIds } }
            .flatMap { r -> r.occurrences.map { it.id } }
            .toSet()
        val previousByKey = previous.byCategory.associateBy { it.categoryKey }
        val minDelta = maxOf(
            InsightRules.GROWTH_MIN_MINOR,
            previous.expenseMinor * InsightRules.GROWTH_MIN_SHARE_OF_PREVIOUS_TOTAL / 100,
        )
        val result = ArrayList<Insight.CategoryRise>()
        for (now in compared.byCategory) {
            val before = previousByKey[now.categoryKey]
            val previousMinor = before?.amountMinor ?: 0L
            val delta = now.amountMinor - previousMinor
            if (delta < minDelta) continue
            // Процент считается целыми числами: без ошибок округления на границе порога.
            if (previousMinor > 0 && delta * 100 < previousMinor * InsightRules.GROWTH_MIN_PERCENT) continue

            val inCategory = dated.filter {
                it.tx.type == TxType.EXPENSE && it.tx.categoryKey == now.categoryKey && it.day in compared.span
            }.map { it.tx }
            // Без обычного регулярного списания заметного роста не остаётся: это расписание, а не изменение.
            val scheduled = inCategory.filter { it.id in onlyNow }.sumOf { it.amountMinor }
            if (delta - scheduled < minDelta) continue
            val largest = inCategory.maxWithOrNull(compareBy<TransactionEntity> { it.amountMinor }.thenBy { it.id }) ?: continue
            val oneOff = largest.amountMinor * 100 >= now.amountMinor * InsightRules.ONE_OFF_SHARE_PERCENT
            val kind = when {
                oneOff -> ChangeKind.ONE_OFF
                previousMinor == 0L -> ChangeKind.NEW
                else -> ChangeKind.GROWTH
            }
            result += Insight.CategoryRise(
                scope = scope,
                change = CategoryChange(
                    categoryKey = now.categoryKey,
                    currentMinor = now.amountMinor,
                    previousMinor = previousMinor,
                    currentCount = now.count,
                    previousCount = before?.count ?: 0,
                    percent = Analytics.changePercent(now.amountMinor, previousMinor),
                    kind = kind,
                    largest = largest,
                ),
                currentSpan = compared.span,
                previousSpan = previous.span,
                budgetSuggestion = if (now.categoryKey in categoriesWithBudget) null else budgetSuggestion(dated, now.categoryKey, first, today),
            )
        }
        return result.sortedByDescending { it.change.deltaMinor }.take(InsightRules.MAX_RISES)
    }

    /**
     * Ориентир лимита: среднее по последним полным месяцам (до трёх), начиная с первого месяца,
     * который история покрывает целиком. Нужны минимум два таких месяца и траты в категории хотя бы в двух из них.
     */
    private fun budgetSuggestion(rows: List<Dated>, categoryKey: String, first: LocalDate, today: LocalDate): BudgetSuggestion? {
        val thisMonth = YearMonth.from(today)
        val firstFullMonth = if (first.dayOfMonth == 1) YearMonth.from(first) else YearMonth.from(first).plusMonths(1)
        val months = generateSequence(thisMonth.minusMonths(1)) { it.minusMonths(1) }
            .takeWhile { !it.isBefore(firstFullMonth) }
            .take(InsightRules.BUDGET_MAX_MONTHS)
            .toList()
            .reversed()
        if (months.size < InsightRules.BUDGET_MIN_MONTHS) return null
        val amounts = months.map { month ->
            MonthAmount(
                month,
                rows.filter {
                    it.tx.type == TxType.EXPENSE && it.tx.categoryKey == categoryKey && YearMonth.from(it.day) == month
                }.sumOf { it.tx.amountMinor },
            )
        }
        if (amounts.count { it.amountMinor > 0 } < InsightRules.BUDGET_MIN_MONTHS) return null
        val average = amounts.sumOf { it.amountMinor } / amounts.size
        // Округление до целых 100 сомов, чтобы ориентир читался как число, а не как расчёт.
        val rounded = ((average + 5_000) / 10_000) * 10_000
        if (rounded <= 0) return null
        return BudgetSuggestion(rounded, amounts)
    }

    // ---- повторяющиеся платежи ----

    private fun median(values: List<Long>): Long = values.sorted()[values.size / 2]

    private fun withinTolerance(amount: Long, typical: Long): Boolean =
        abs(amount - typical) * 100 <= typical * InsightRules.AMOUNT_TOLERANCE_PERCENT

    /** Шаг между датами: каждая пара соседних дат подходит под неделю (6–8 дней) или месяц (25–36 дней). */
    private fun periodOf(days: List<LocalDate>): RepeatPeriod? {
        val gaps = days.zipWithNext { a, b -> ChronoUnit.DAYS.between(a, b) }
        return when {
            gaps.all { it in 6L..8L } -> RepeatPeriod.WEEKLY
            gaps.all { it in 25L..36L } -> RepeatPeriod.MONTHLY
            else -> null
        }
    }

    /**
     * Повторяющийся платёж: одинаковая заметка, минимум три операции подряд с одним шагом и суммой в пределах допуска.
     * Платёж, по которому давно нет операций, не показывается. Расписания сами не создаются.
     */
    private fun recurringPayments(dated: List<Dated>, schedules: List<RecurringEntity>, today: LocalDate): List<RecurringCandidate> {
        val groups = dated.filter { it.tx.type == TxType.EXPENSE }
            .groupBy { HistoryLearner.normalize(it.tx.note) }
            .filterKeys { it.isNotEmpty() }
        val result = ArrayList<RecurringCandidate>()
        for ((_, group) in groups) {
            val sorted = group.sortedWith(compareBy<Dated>({ it.tx.timestamp }, { it.tx.id }))
            var found: RecurringCandidate? = null
            var size = minOf(sorted.size, InsightRules.RECURRING_MAX_WINDOW)
            while (size >= InsightRules.RECURRING_MIN_OCCURRENCES && found == null) {
                val window = sorted.takeLast(size)
                val period = periodOf(window.map { it.day })
                val typical = median(window.map { it.tx.amountMinor })
                if (period != null && typical > 0 && window.all { withinTolerance(it.tx.amountMinor, typical) }) {
                    val last = window.last()
                    val next = if (period == RepeatPeriod.WEEKLY) last.day.plusWeeks(1) else last.day.plusMonths(1)
                    // Без операций уже два шага подряд — платёж, скорее всего, закончился.
                    val stale = if (period == RepeatPeriod.WEEKLY) next.plusWeeks(1) else next.plusMonths(1)
                    if (!today.isAfter(stale)) {
                        val category = window.groupingBy { it.tx.categoryKey }.eachCount().maxByOrNull { it.value }?.key ?: last.tx.categoryKey
                        found = RecurringCandidate(
                            note = Fx.withoutTag(last.tx.note).trim(),
                            categoryKey = category,
                            period = period,
                            typicalMinor = typical,
                            occurrences = window.map { it.tx },
                            nextExpected = next,
                            alreadyScheduled = schedules.any { s ->
                                s.type == TxType.EXPENSE && s.period == period && (
                                    (s.categoryKey == category && withinTolerance(s.amountMinor, typical)) ||
                                        HistoryLearner.normalize(s.title) == HistoryLearner.normalize(last.tx.note)
                                    )
                            },
                        )
                    }
                }
                size--
            }
            found?.let { result += it }
        }
        return result
            .sortedWith(compareBy<RecurringCandidate> { it.alreadyScheduled }.thenByDescending { it.typicalMinor })
            .take(InsightRules.MAX_RECURRING)
    }

    // ---- необычные расходы ----

    private fun unusualExpenses(dated: List<Dated>, today: LocalDate): List<Insight.UnusualExpense> {
        val windowStart = today.minusDays(InsightRules.UNUSUAL_WINDOW_DAYS - 1L)
        val lookbackStart = today.minusDays(InsightRules.UNUSUAL_LOOKBACK_DAYS.toLong())
        val expenses = dated.filter { it.tx.type == TxType.EXPENSE && !it.day.isBefore(lookbackStart) }
        val byCategory = expenses.groupBy { it.tx.categoryKey }
        val result = ArrayList<Pair<Int, Insight.UnusualExpense>>()
        for (d in expenses) {
            if (d.day.isBefore(windowStart)) continue
            if (d.tx.amountMinor < InsightRules.UNUSUAL_MIN_MINOR) continue
            // Сравниваем только с тем, что было раньше этой операции: позднее «типичное» её не оправдывает.
            val earlier = byCategory.getValue(d.tx.categoryKey).filter {
                it.tx.id != d.tx.id && (it.tx.timestamp < d.tx.timestamp || (it.tx.timestamp == d.tx.timestamp && it.tx.id < d.tx.id))
            }
            if (earlier.size < InsightRules.UNUSUAL_MIN_SAMPLES) continue
            val typical = median(earlier.map { it.tx.amountMinor })
            if (typical <= 0 || d.tx.amountMinor < typical * InsightRules.UNUSUAL_FACTOR) continue
            result += (d.tx.amountMinor / typical).toInt() to Insight.UnusualExpense(d.tx, typical, earlier.size)
        }
        return result.sortedByDescending { it.first }.map { it.second }.take(InsightRules.MAX_UNUSUAL)
    }

    // ---- темп месяца ----

    private fun monthPace(dated: List<Dated>, first: LocalDate, today: LocalDate): Insight.MonthPace? {
        val elapsed = today.dayOfMonth
        val daysInMonth = today.lengthOfMonth()
        if (elapsed < InsightRules.PACE_MIN_DAYS || elapsed >= daysInMonth) return null
        val start = today.withDayOfMonth(1)
        // Месяц считается с 1-го числа: если запись началась позже, темп был бы занижен.
        if (first.isAfter(start)) return null
        val spent = dated.filter { it.tx.type == TxType.EXPENSE && it.day in DateSpan(start, today) }
        if (spent.size < InsightRules.PACE_MIN_EXPENSES) return null
        val sum = spent.sumOf { it.tx.amountMinor }
        val prevMonth = YearMonth.from(today).minusMonths(1)
        val previousTotal = if (first.isAfter(prevMonth.atDay(1))) {
            null
        } else {
            dated.filter { it.tx.type == TxType.EXPENSE && YearMonth.from(it.day) == prevMonth }.sumOf { it.tx.amountMinor }
        }
        return Insight.MonthPace(
            spentMinor = sum,
            elapsedDays = elapsed,
            daysInMonth = daysInMonth,
            expenseCount = spent.size,
            perDayMinor = sum / elapsed,
            previousMonthMinor = previousTotal,
        )
    }
}
