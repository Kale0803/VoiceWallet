package com.example.voicewallet.domain

import com.example.voicewallet.data.BalanceAdjustmentEntity
import com.example.voicewallet.data.BudgetEntity
import com.example.voicewallet.data.GoalContributionEntity
import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.OccurrenceEntity
import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/** Снимок данных для ответа. Только чтение: изменить базу через него нельзя. */
data class FinanceSnapshot(
    val today: LocalDate,
    val zone: ZoneId,
    val balanceMinor: Long,
    val activeAccounts: Set<Long>,
    val transactions: List<TransactionEntity>,
    val adjustments: List<BalanceAdjustmentEntity> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val goals: List<GoalProgress> = emptyList(),
    val contributions: List<GoalContributionEntity> = emptyList(),
    val schedules: List<RecurringEntity> = emptyList(),
    val occurrences: List<OccurrenceEntity> = emptyList(),
)

/** Фразы ответов. Тексты на трёх языках лежат в ресурсах. */
enum class Msg {
    NO_DATA, OVERVIEW, COMPARE_MORE, COMPARE_LESS, COMPARE_SAME, COMPARE_NONE, TOP_CATEGORIES, BALANCE_CHANGE,
    BALANCE_PARTS, GROWTH, NO_GROWTH, TREND, AVERAGE, AVERAGE_SHORT, PATTERN_REPEAT, PATTERN_UNUSUAL, NO_PATTERNS,
    NO_BUDGETS, NO_BUDGET_FOR, BUDGETS, BUDGET_ONE, NONE_OVER, OVER, PACE_OK, PACE_RISK,
    NO_GOALS, GOAL, GOAL_DONE, GOAL_MONTHLY, GOAL_ETA, GOAL_NO_PACE, CAPACITY, NO_CAPACITY, PLAN_CUT, AFFORD_YES, AFFORD_NO,
    FORECAST_ESTIMATE, FORECAST_NO_SCHEDULES, FORECAST_OTHER, FORECAST_NO_HISTORY, FORECAST_NEGATIVE, FORECAST_OVERDUE,
    NO_SALARY, UNTIL_SALARY, SCENARIO, SCENARIO_NO_DATA, NO_PAYMENTS, PAYMENTS, PAYMENT_LOAD, PAYMENT_OVERDUE, PAYMENT_CHANGED,
    ALL_EXPENSES, ROW_INCOME, ROW_EXPENSE, ROW_BALANCE, ROW_GOALS, ROW_ADJUSTMENTS,
}

fun interface Texts {
    fun get(msg: Msg, vararg args: Any): String
}

/** Строка компактной карточки. [progress] 0..1 рисуется полоской. */
data class AnswerRow(val label: String, val value: String, val progress: Float? = null)

data class Answer(val text: String, val rows: List<AnswerRow> = emptyList(), val section: ReportSection? = null)

/**
 * Считает ответы по настоящим данным. Ничего не выдумывает: если данных мало, так и говорит.
 * Переводы между своими счетами сюда не попадают и не искажают доходы и расходы.
 */
class FinanceReports(
    private val data: FinanceSnapshot,
    private val texts: Texts,
    private val categoryName: (String) -> String,
) {
    private val today = data.today
    private fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(data.zone).toLocalDate()
    private fun money(v: Long) = Money.format(v)
    private fun date(d: LocalDate) = d.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    private fun say(msg: Msg, vararg args: Any) = texts.get(msg, *args)
    private fun join(vararg parts: String?) = parts.filterNotNull().joinToString(" ")

    private val dated = data.transactions.map { it to dateOf(it.timestamp) }
    private val firstDay: LocalDate? = dated.minOfOrNull { it.second }

    private fun expenses(span: DateSpan, category: String? = null) = dated.filter { (tx, d) ->
        tx.type == TxType.EXPENSE && d in span && (category == null || tx.categoryKey == category)
    }.map { it.first }

    private fun spent(span: DateSpan, category: String? = null) = expenses(span, category).sumOf { it.amountMinor }
    private fun income(span: DateSpan) = dated.filter { it.first.type == TxType.INCOME && it.second in span }.sumOf { it.first.amountMinor }
    private fun byCategory(span: DateSpan) =
        expenses(span).groupBy { it.categoryKey }.mapValues { e -> e.value.sumOf { it.amountMinor } }

    /** Выбранный период и сопоставимый предыдущий: у текущего месяца это те же дни прошлого. */
    fun spans(period: Period?): Pair<DateSpan, DateSpan?> {
        val first = today.withDayOfMonth(1)
        return when (period ?: Period.THIS_MONTH) {
            Period.TODAY -> DateSpan(today, today) to DateSpan(today.minusDays(1), today.minusDays(1))
            Period.YESTERDAY -> today.minusDays(1).let { DateSpan(it, it) to DateSpan(it.minusDays(1), it.minusDays(1)) }
            Period.THIS_WEEK -> {
                val monday = today.minusDays(today.dayOfWeek.value - 1L)
                DateSpan(monday, today) to DateSpan(monday.minusWeeks(1), today.minusWeeks(1))
            }
            Period.THIS_MONTH -> DateSpan(first, today) to
                DateSpan(first.minusMonths(1), today.minusMonths(1))
            Period.LAST_MONTH -> DateSpan(first.minusMonths(1), first.minusDays(1)) to
                DateSpan(first.minusMonths(2), first.minusMonths(1).minusDays(1))
            Period.THIS_YEAR -> DateSpan(today.withDayOfYear(1), today) to
                DateSpan(today.withDayOfYear(1).minusYears(1), today.minusYears(1))
            Period.ALL -> DateSpan(firstDay ?: today, today) to null
        }
    }

    private fun comparison(period: Period?, category: String?): String {
        val (now, before) = spans(period)
        // Сравнивать честно можно, только если история покрывает прошлый период целиком.
        val first = firstDay
        if (before == null || first == null || first.isAfter(before.from)) return say(Msg.COMPARE_NONE)
        val a = spent(now, category)
        val b = spent(before, category)
        val span = "${date(before.from)}–${date(before.to)}"
        return when {
            a > b -> say(Msg.COMPARE_MORE, money(a - b), span, money(b))
            a < b -> say(Msg.COMPARE_LESS, money(b - a), span, money(b))
            else -> say(Msg.COMPARE_SAME, span)
        }
    }

    private fun categoryRows(totals: Map<String, Long>, limit: Int = 4): List<AnswerRow> {
        val sum = totals.values.sum()
        return totals.entries.sortedByDescending { it.value }.take(limit).map {
            AnswerRow(categoryName(it.key), money(it.value), if (sum > 0) it.value.toFloat() / sum else 0f)
        }
    }

    fun answer(r: FinanceRequest, category: String?): Answer {
        val body = when (r.topic) {
            Topic.OVERVIEW -> overview(r.period)
            Topic.BALANCE_CHANGE -> balanceChange(r.period)
            Topic.TOP_CATEGORIES -> top(r.period)
            Topic.CATEGORY_GROWTH -> growth(r.period)
            Topic.COMPARE -> {
                val span = spans(r.period).first
                Answer(join(say(Msg.AVERAGE_SHORT, label(category), money(spent(span, category))), comparison(r.period, category)))
            }
            Topic.TREND -> trend(r.months ?: 3, category)
            Topic.AVERAGE -> average(category)
            Topic.PATTERNS -> patterns()
            Topic.BUDGETS, Topic.BUDGET_OVER, Topic.BUDGET_PACE -> budgets(r.topic, category)
            Topic.GOALS, Topic.GOAL_PLAN -> goals(r)
            Topic.SAVING_PLAN -> savingPlan()
            Topic.AFFORD -> afford(r.amountMinor ?: 0, r.months ?: 1)
            Topic.FORECAST -> forecast(r.months)
            Topic.UNTIL_SALARY -> untilSalary()
            Topic.SCENARIO -> scenario(category, r.percent, r.months ?: 1)
            Topic.PAYMENTS -> payments(r.name)
            Topic.PAYMENT_LOAD -> paymentLoad()
            else -> Answer(say(Msg.NO_DATA))
        }
        return body.copy(section = r.target)
    }

    private fun label(category: String?) = category?.let(categoryName) ?: say(Msg.ALL_EXPENSES)

    private fun overview(period: Period?): Answer {
        val (span, _) = spans(period)
        if (dated.isEmpty()) return Answer(say(Msg.NO_DATA))
        val out = spent(span)
        val inc = income(span)
        val rows = listOf(
            AnswerRow(say(Msg.ROW_INCOME), money(inc)),
            AnswerRow(say(Msg.ROW_EXPENSE), money(out)),
            AnswerRow(say(Msg.ROW_BALANCE), money(data.balanceMinor)),
        ) + categoryRows(byCategory(span), 3)
        return Answer(join(say(Msg.OVERVIEW, date(span.from), date(span.to), money(inc), money(out)), comparison(period, null)), rows)
    }

    private fun top(period: Period?): Answer {
        val (span, _) = spans(period)
        val totals = byCategory(span)
        val best = totals.maxByOrNull { it.value } ?: return Answer(say(Msg.NO_DATA))
        val share = best.value * 100 / totals.values.sum()
        return Answer(say(Msg.TOP_CATEGORIES, categoryName(best.key), money(best.value), share.toInt()), categoryRows(totals))
    }

    private fun balanceChange(period: Period?): Answer {
        val (span, _) = spans(period)
        val inc = income(span)
        val out = spent(span)
        val goals = data.contributions.filter { dateOf(it.timestamp) in span && it.accountId in data.activeAccounts }.sumOf { it.amountMinor }
        val adj = data.adjustments.filter { dateOf(it.timestamp) in span && it.accountId in data.activeAccounts }.sumOf { it.deltaMinor }
        val net = inc - out - goals + adj
        val signed = (if (net < 0) "−" else "+") + money(kotlin.math.abs(net))
        val rows = listOf(
            AnswerRow(say(Msg.ROW_INCOME), "+" + money(inc)),
            AnswerRow(say(Msg.ROW_EXPENSE), "−" + money(out)),
            AnswerRow(say(Msg.ROW_GOALS), money(-goals)),
            AnswerRow(say(Msg.ROW_ADJUSTMENTS), money(adj)),
        )
        val big = byCategory(span).maxByOrNull { it.value }
        return Answer(
            join(say(Msg.BALANCE_CHANGE, date(span.from), signed), big?.let { say(Msg.BALANCE_PARTS, categoryName(it.key), money(it.value)) }),
            rows,
        )
    }

    private fun growth(period: Period?): Answer {
        val (now, before) = spans(period)
        val first = firstDay
        if (before == null || first == null || first.isAfter(before.from)) return Answer(say(Msg.COMPARE_NONE))
        val old = byCategory(before)
        val rises = byCategory(now).map { it.key to it.value - (old[it.key] ?: 0) }.filter { it.second > 0 }.sortedByDescending { it.second }
        val best = rises.firstOrNull() ?: return Answer(say(Msg.NO_GROWTH))
        return Answer(
            say(Msg.GROWTH, categoryName(best.first), money(best.second), date(before.from), date(before.to)),
            rises.take(4).map { AnswerRow(categoryName(it.first), "+" + money(it.second)) },
        )
    }

    private fun trend(months: Int, category: String?): Answer {
        val first = firstDay ?: return Answer(say(Msg.NO_DATA))
        val current = YearMonth.from(today)
        val list = (months.coerceIn(2, 12) - 1 downTo 0).map { current.minusMonths(it.toLong()) }
            .filter { !it.isBefore(YearMonth.from(first)) }
        val values = list.map { it to spent(DateSpan(it.atDay(1), minOf(it.atEndOfMonth(), today)), category) }
        val max = values.maxOf { it.second }
        return Answer(
            say(Msg.TREND, label(category), list.size),
            values.map { (m, v) ->
                AnswerRow("%02d.%d".format(m.monthValue, m.year) + if (m == current) " *" else "", money(v), if (max > 0) v.toFloat() / max else 0f)
            },
        )
    }

    /** Полные календарные месяцы с начала истории, не больше трёх. */
    private fun fullMonths(): List<DateSpan> {
        val first = firstDay ?: return emptyList()
        return (1L..3L).map { YearMonth.from(today).minusMonths(it) }
            .filter { !it.atDay(1).isBefore(first) }
            .map { DateSpan(it.atDay(1), it.atEndOfMonth()) }
    }

    /** Обычный расход за месяц; null, если истории меньше 30 дней. */
    private fun monthlySpend(category: String?): Pair<Long, Int>? {
        val full = fullMonths()
        if (full.isNotEmpty()) return full.sumOf { spent(it, category) } / full.size to full.size
        val first = firstDay ?: return null
        if (ChronoUnit.DAYS.between(first, today) < 29) return null
        return spent(DateSpan(today.minusDays(29), today), category) to 1
    }

    /** Сколько в среднем остаётся за полный месяц: доходы минус расходы. */
    private fun capacity(): Long? {
        val full = fullMonths().filter { income(it) > 0 }
        return if (full.isEmpty()) null else full.sumOf { income(it) - spent(it) } / full.size
    }

    private fun average(category: String?): Answer {
        val (value, months) = monthlySpend(category)
            ?: return Answer(say(Msg.AVERAGE_SHORT, label(category), money(spent(spans(null).first, category))))
        return Answer(say(Msg.AVERAGE, label(category), money(value), months))
    }

    private fun patterns(): Answer {
        val report = SpendingAnalysis.build(
            data.transactions, data.schedules, data.budgets.map { it.categoryId }.toSet(), today, data.zone,
        )
        val lines = report.recurring.map { say(Msg.PATTERN_REPEAT, it.payment.note, money(it.payment.typicalMinor)) } +
            report.unusual.map { say(Msg.PATTERN_UNUSUAL, categoryName(it.tx.categoryKey), money(it.tx.amountMinor)) }
        return Answer(if (lines.isEmpty()) say(Msg.NO_PATTERNS) else lines.joinToString("\n"))
    }

    private fun budgets(topic: Topic, category: String?): Answer {
        if (data.budgets.isEmpty()) return Answer(say(Msg.NO_BUDGETS))
        val month = YearMonth.from(today)
        if (category != null && data.budgets.none { it.categoryId == category }) {
            return Answer(say(Msg.NO_BUDGET_FOR, categoryName(category)))
        }
        val items = data.budgets.filter { category == null || it.categoryId == category }.map {
            it.categoryId to BudgetRules.status(BudgetRules.spentInMonth(data.transactions, it.categoryId, month, data.zone), it.limitMinor)
        }.sortedByDescending { it.second.percent }
        val rows = items.take(6).map { (id, s) ->
            AnswerRow(categoryName(id), money(s.spentMinor) + " / " + money(s.limitMinor), (s.percent / 100f).coerceAtMost(1f))
        }
        val text = when (topic) {
            Topic.BUDGET_OVER -> items.filter { it.second.spentMinor > it.second.limitMinor }.let { over ->
                if (over.isEmpty()) say(Msg.NONE_OVER)
                else over.joinToString(" ") { say(Msg.OVER, categoryName(it.first), money(-it.second.leftMinor)) }
            }
            Topic.BUDGET_PACE -> items.joinToString("\n") { (id, s) ->
                // Только факты: сколько уходило в день и сколько в день остаётся. Конец месяца не предсказываем.
                val perDay = BudgetRules.perDayMinor(s.leftMinor, today)
                when {
                    s.isOver -> say(Msg.OVER, categoryName(id), money(-s.leftMinor))
                    perDay == null -> say(Msg.BUDGET_ONE, categoryName(id), money(s.spentMinor), money(s.limitMinor), money(s.leftMinor))
                    else -> {
                        val average = s.spentMinor / today.dayOfMonth
                        say(if (average <= perDay) Msg.PACE_OK else Msg.PACE_RISK, categoryName(id), money(average), money(perDay))
                    }
                }
            }
            else -> items.singleOrNull()?.let { (id, s) ->
                say(Msg.BUDGET_ONE, categoryName(id), money(s.spentMinor), money(s.limitMinor), money(s.leftMinor))
            } ?: BudgetRules.summary(items.map { it.second }).let { total ->
                val line = say(Msg.BUDGETS, money(total.spentMinor), money(total.remainingMinor))
                val over = items.filter { it.second.isOver }
                    .joinToString("") { " " + say(Msg.OVER, categoryName(it.first), money(-it.second.leftMinor)) }
                line + over
            }
        }
        return Answer(text, rows)
    }

    /** Цель, названную в вопросе, иначе все. */
    fun matchGoals(text: String?): List<GoalProgress> {
        val words = text.orEmpty().lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.length >= 3 }
        val hit = data.goals.filter { g ->
            g.goal.name.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).any { n ->
                n.length >= 3 && words.any { it.startsWith(n.take(maxOf(3, n.length - 2))) }
            }
        }
        return hit.ifEmpty { data.goals }
    }

    private fun goals(r: FinanceRequest): Answer {
        if (data.goals.isEmpty()) return Answer(say(Msg.NO_GOALS))
        val list = matchGoals(r.name ?: r.categoryText)
        val rows = list.map {
            AnswerRow(it.goal.name, money(it.savedMinor) + " / " + money(it.goal.targetMinor), (GoalRules.percent(it.savedMinor, it.goal.targetMinor) / 100f).coerceAtMost(1f))
        }
        val lines = list.map { g ->
            val left = g.goal.targetMinor - g.savedMinor
            if (left <= 0) return@map say(Msg.GOAL_DONE, g.goal.name)
            val base = say(Msg.GOAL, g.goal.name, GoalRules.percent(g.savedMinor, g.goal.targetMinor), money(left))
            if (r.topic != Topic.GOAL_PLAN) return@map base
            val months = r.months
            if (months != null) return@map join(base, say(Msg.GOAL_MONTHLY, money(ceil(left, months.toLong())), months))
            // Темп — по настоящим взносам в эту цель за 90 дней.
            val recent = data.contributions.filter { it.goalId == g.goal.id && !dateOf(it.timestamp).isBefore(today.minusDays(89)) }
            val since = recent.minOfOrNull { dateOf(it.timestamp) }
            val pace = if (since == null) 0L else {
                recent.sumOf { it.amountMinor } * 30 / (ChronoUnit.DAYS.between(since, today) + 1).coerceAtLeast(30)
            }
            join(
                base,
                if (pace > 0) say(Msg.GOAL_ETA, money(pace), ceil(left, pace).toInt()) else say(Msg.GOAL_NO_PACE),
                say(Msg.GOAL_MONTHLY, money(ceil(left, 6)), 6),
            )
        }
        val extra = if (r.topic == Topic.GOAL_PLAN) capacityLine() else null
        return Answer(join(lines.joinToString("\n"), extra), rows)
    }

    private fun ceil(a: Long, b: Long) = (a + b - 1) / b

    private fun capacityLine(): String {
        val free = capacity() ?: return say(Msg.NO_CAPACITY)
        return say(Msg.CAPACITY, (if (free < 0) "−" else "") + money(kotlin.math.abs(free)))
    }

    private fun savingPlan(): Answer {
        val goal = data.goals.firstOrNull { it.savedMinor < it.goal.targetMinor }
        // Сокращать предлагаем только необязательное и только по настоящим суммам.
        val cuts = listOf("fun", "shopping", "food").mapNotNull { id ->
            val value = monthlySpend(id)?.first ?: return@mapNotNull null
            if (value <= 0) null else id to value * 15 / 100
        }.sortedByDescending { it.second }
        val lines = listOfNotNull(
            goal?.let { say(Msg.GOAL, it.goal.name, GoalRules.percent(it.savedMinor, it.goal.targetMinor), money(it.goal.targetMinor - it.savedMinor)) }
                ?: say(Msg.NO_GOALS),
            capacityLine(),
            if (cuts.isEmpty()) say(Msg.SCENARIO_NO_DATA) else say(Msg.PLAN_CUT, money(cuts.sumOf { it.second })),
        )
        return Answer(lines.joinToString("\n"), cuts.map { AnswerRow(categoryName(it.first), "−" + money(it.second)) })
    }

    private fun afford(target: Long, months: Int): Answer {
        val free = capacity() ?: return Answer(say(Msg.NO_CAPACITY))
        val total = free.coerceAtLeast(0) * months
        val need = ceil(target, months.toLong())
        return Answer(say(if (total >= target) Msg.AFFORD_YES else Msg.AFFORD_NO, money(target), months, money(need), money(free.coerceAtLeast(0))))
    }

    private fun build(end: LocalDate) = Forecasting.build(
        today = today, horizon = ForecastHorizon.MONTH_END, balanceMinor = data.balanceMinor, schedules = data.schedules,
        activeAccounts = data.activeAccounts, transactions = data.transactions,
        fromSchedules = data.occurrences.mapNotNull { it.transactionId }.toSet(), zone = data.zone, endOverride = end,
    )

    private fun forecastAnswer(f: Forecast, head: String? = null): Answer {
        val days = ChronoUnit.DAYS.between(today, f.endDate)
        val parts = listOfNotNull(
            head,
            if (f.hasData) say(Msg.FORECAST_ESTIMATE, date(f.endDate), money(f.endMinor), money(f.incomeMinor), money(f.expenseMinor))
            else say(Msg.FORECAST_NO_SCHEDULES, money(data.balanceMinor)),
            f.otherPerDayMinor?.let { say(Msg.FORECAST_OTHER, money(it), money(f.endMinor - it * days)) } ?: say(Msg.FORECAST_NO_HISTORY),
            f.negativeFrom?.let { say(Msg.FORECAST_NEGATIVE, date(it)) },
            if (f.overdueCount > 0) say(Msg.FORECAST_OVERDUE, f.overdueCount) else null,
        )
        val rows = listOf(
            AnswerRow(say(Msg.ROW_BALANCE), money(f.startMinor)),
            AnswerRow(say(Msg.ROW_INCOME), "+" + money(f.incomeMinor)),
            AnswerRow(say(Msg.ROW_EXPENSE), "−" + money(f.expenseMinor)),
        )
        return Answer(parts.joinToString(" "), rows)
    }

    private fun forecast(months: Int?): Answer =
        forecastAnswer(build(if (months == null) today.withDayOfMonth(today.lengthOfMonth()) else today.plusMonths(months.toLong())))

    private fun untilSalary(): Answer {
        val salary = data.schedules.filter { it.isEnabled && it.type == TxType.INCOME && it.accountId in data.activeAccounts }
            .sortedWith(compareBy<RecurringEntity>({ it.categoryKey != "salary" }, { it.nextDay })).firstOrNull()
            ?: return Answer(say(Msg.NO_SALARY))
        val day = maxOf(LocalDate.ofEpochDay(salary.nextDay), today)
        // Деньги нужны до поступления: сам день зарплаты не считаем.
        val f = build(maxOf(today, day.minusDays(1)))
        return forecastAnswer(f, say(Msg.UNTIL_SALARY, salary.title, date(day)))
    }

    private fun scenario(category: String?, percent: Int?, months: Int): Answer {
        val (value, _) = monthlySpend(category) ?: return Answer(say(Msg.SCENARIO_NO_DATA))
        if (value <= 0) return Answer(say(Msg.SCENARIO_NO_DATA))
        val options = percent?.let { listOf(it) } ?: listOf(10, 20, 30)
        val rows = options.map { p ->
            val diff = value * kotlin.math.abs(p) / 100 * months
            AnswerRow("${if (p >= 0) "−" else "+"}${kotlin.math.abs(p)}%", (if (p >= 0) "+" else "−") + money(diff))
        }
        return Answer(say(Msg.SCENARIO, label(category), money(value), months), rows)
    }

    private val active get() = data.schedules.filter { it.isEnabled }

    fun matchPayments(name: String?): List<RecurringEntity> {
        val stem = name?.lowercase()?.let { it.take(maxOf(3, it.length - 1)) } ?: return data.schedules
        return data.schedules.filter { stem in it.title.lowercase() }
    }

    private fun payments(name: String?): Answer {
        val named = if (name == null) emptyList() else matchPayments(name).filter { it.isEnabled }
        val list = named.ifEmpty { active.filter { it.type == TxType.EXPENSE } }.sortedBy { it.nextDay }.take(5)
        if (list.isEmpty()) return Answer(say(Msg.NO_PAYMENTS))
        val rows = list.map { AnswerRow("${date(LocalDate.ofEpochDay(it.nextDay))} · ${it.title}", money(it.amountMinor)) }
        val notes = list.mapNotNull { s ->
            val last = data.occurrences.filter { it.scheduleId == s.id && it.transactionId != null }.maxByOrNull { it.dueDay }
                ?.let { o -> data.transactions.firstOrNull { it.id == o.transactionId } }
            when {
                s.nextDay < today.toEpochDay() -> say(Msg.PAYMENT_OVERDUE, s.title)
                last != null && last.amountMinor != s.amountMinor -> say(Msg.PAYMENT_CHANGED, s.title, money(last.amountMinor), money(s.amountMinor))
                else -> null
            }
        }
        val head = list.first()
        return Answer(
            join(say(Msg.PAYMENTS, head.title, date(LocalDate.ofEpochDay(head.nextDay)), money(head.amountMinor)), notes.joinToString(" ").ifEmpty { null }),
            rows,
        )
    }

    private fun perMonth(s: RecurringEntity): Long = when (s.period) {
        RepeatPeriod.ONCE -> 0
        RepeatPeriod.DAILY -> s.amountMinor * 365 / 12
        RepeatPeriod.WEEKLY -> s.amountMinor * 52 / 12
        RepeatPeriod.MONTHLY -> s.amountMinor
        RepeatPeriod.YEARLY -> s.amountMinor / 12
    }

    private fun paymentLoad(): Answer {
        val list = active.filter { it.type == TxType.EXPENSE && it.period != RepeatPeriod.ONCE }.sortedByDescending(::perMonth)
        if (list.isEmpty()) return Answer(say(Msg.NO_PAYMENTS))
        return Answer(
            say(Msg.PAYMENT_LOAD, money(list.sumOf(::perMonth)), list.size),
            list.take(6).map { AnswerRow(it.title, money(perMonth(it))) },
        )
    }
}
