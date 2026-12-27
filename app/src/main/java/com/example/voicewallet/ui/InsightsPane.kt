package com.example.voicewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.domain.AnalysisReport
import com.example.voicewallet.domain.ChangeKind
import com.example.voicewallet.domain.ComparisonState
import com.example.voicewallet.domain.DataLevel
import com.example.voicewallet.domain.DateSpan
import com.example.voicewallet.domain.Fx
import com.example.voicewallet.domain.Insight
import com.example.voicewallet.domain.InsightRules
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.OverviewScope
import com.example.voicewallet.domain.SpendingOverview
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale

private fun dayText(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("d MMM", Locale.getDefault()))

private fun dayYearText(d: LocalDate): String = d.format(DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault()))

private fun monthText(m: YearMonth): String =
    m.atDay(1).format(DateTimeFormatter.ofPattern("LLLL yyyy", Locale.getDefault()))

@Composable
private fun spanText(span: DateSpan): String = stringResource(R.string.in_range, dayText(span.from), dayText(span.to))

/** Название операции для основания вывода: заметка, а если её нет, категория. */
private fun txTitle(tx: TransactionEntity, categoryName: (String) -> String): String =
    Fx.withoutTag(tx.note).trim().ifBlank { categoryName(tx.categoryKey) }

/**
 * Блок «Разбор расходов» в начале аналитики. Всё считается на устройстве (см. SpendingAnalysis);
 * у каждого вывода есть раскрывающееся «Почему такой вывод» с периодами, суммами и операциями.
 */
fun LazyListScope.insightsItems(
    report: AnalysisReport?,
    scope: OverviewScope,
    onScope: (OverviewScope) -> Unit,
    categoryName: (String) -> String,
) {
    item(key = "insights_header") {
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            SectionHeader(stringResource(R.string.in_title))
            Text(
                stringResource(R.string.in_privacy),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
    if (report == null) {
        item(key = "insights_loading") { SkeletonBlock(Modifier.fillMaxWidth().height(120.dp)) }
        return
    }
    if (report.level == DataLevel.EMPTY) {
        item(key = "insights_empty") {
            AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.in_empty_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.in_empty_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    item(key = "insights_scope") {
        SegmentedControl(
            labels = listOf(stringResource(R.string.in_scope_week), stringResource(R.string.in_scope_month)),
            selected = scope.ordinal,
            onSelect = { onScope(OverviewScope.entries[it]) },
        )
    }
    val overview = if (scope == OverviewScope.WEEK) report.week else report.month
    if (overview != null) {
        item(key = "insights_overview_${scope.name}") { OverviewCard(overview, report.firstRecordDay) }
    }

    if (report.level == DataLevel.TOO_LITTLE) {
        item(key = "insights_little") {
            AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.in_little_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(
                        R.string.in_little_body,
                        InsightRules.MIN_HISTORY_DAYS, InsightRules.MIN_EXPENSES, report.historyDays, report.expenseCount,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        return
    }

    val rises = overview?.rises.orEmpty()
    val pace = if (scope == OverviewScope.MONTH) report.pace else null
    rises.forEach { rise ->
        item(key = "rise_${rise.scope.name}_${rise.change.categoryKey}") { RiseCard(rise, categoryName) }
    }
    if (pace != null) item(key = "insights_pace") { PaceCard(pace, report.today) }
    report.unusual.forEach { u ->
        item(key = "unusual_${u.tx.id}") { UnusualCard(u, categoryName) }
    }
    report.recurring.forEach { r ->
        item(key = "recurring_${r.payment.occurrences.last().id}") { RecurringCard(r.payment, categoryName) }
    }
    if (rises.isEmpty() && pace == null && report.unusual.isEmpty() && report.recurring.isEmpty()) {
        item(key = "insights_none") {
            AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(stringResource(R.string.in_none_title), style = MaterialTheme.typography.titleSmall)
                Text(
                    stringResource(R.string.in_none_body),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    item(key = "insights_footer") {
        Text(
            stringResource(R.string.in_footer),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
    }
}

// ---------------------------------------------------------------- Итоги периода

@Composable
private fun OverviewCard(o: SpendingOverview, firstRecordDay: LocalDate?) {
    val currency = stringResource(R.string.currency_symbol)
    val cs = MaterialTheme.colorScheme
    AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(
            stringResource(if (o.scope == OverviewScope.WEEK) R.string.in_week_title else R.string.in_month_title) +
                " · " + spanText(o.current.span),
            style = MaterialTheme.typography.titleSmall,
        )
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.an_expense), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                Text("${Money.format(o.current.expenseMinor)} $currency", style = MaterialTheme.typography.titleMedium)
            }
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.an_income), style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                Text("${Money.format(o.current.incomeMinor)} $currency", style = MaterialTheme.typography.titleMedium)
            }
        }
        Text(
            stringResource(R.string.in_ops_count, o.current.expenseCount),
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )

        val previous = o.previous
        val comparable = previous != null &&
            (o.comparison == ComparisonState.OK || o.comparison == ComparisonState.PREVIOUS_HAS_NO_EXPENSES)
        if (previous != null && comparable) {
            Text(stringResource(R.string.in_cmp_title, spanText(previous.span)), style = MaterialTheme.typography.titleSmall)
            CompareLine(stringResource(R.string.in_cmp_now, spanText(o.compared.span)), o.compared.expenseMinor, currency)
            CompareLine(stringResource(R.string.in_cmp_before, spanText(previous.span)), previous.expenseMinor, currency)
            val percent = o.expenseChangePercent
            if (percent != null) {
                Text(
                    (if (percent > 0) "+" else "") + "$percent%",
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(cs.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                )
            } else {
                Text(stringResource(R.string.in_cmp_prev_empty), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
            if (o.comparedShorter) {
                Text(
                    stringResource(R.string.in_cmp_shorter, o.compared.span.days),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        } else {
            Text(
                stringResource(R.string.in_cmp_short_history, firstRecordDay?.let { dayYearText(it) }.orEmpty()),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun CompareLine(label: String, minor: Long, currency: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text("${Money.format(minor)} $currency", style = MaterialTheme.typography.bodyMedium)
    }
}

// ---------------------------------------------------------------- Карточки выводов

/** Карточка вывода: что найдено, что можно сделать, и раскрывающееся основание вывода. */
@Composable
private fun InsightCard(
    stateKey: String,
    title: String,
    body: String,
    advice: String?,
    evidence: List<String>,
    extra: String? = null,
) {
    var open by rememberSaveable(key = stateKey) { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme
    AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(title, style = MaterialTheme.typography.titleSmall)
        Text(body, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        if (advice != null) {
            Text(advice, style = MaterialTheme.typography.bodyMedium)
        }
        if (extra != null) {
            Text(extra, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        TextButton(onClick = { open = !open }) {
            Text(stringResource(if (open) R.string.in_why_hide else R.string.in_why_show))
        }
        if (open) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                evidence.forEach { line ->
                    Text("• $line", style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun RiseCard(r: Insight.CategoryRise, categoryName: (String) -> String) {
    val currency = stringResource(R.string.currency_symbol)
    val c = r.change
    val name = categoryName(c.categoryKey)
    val title = when (c.kind) {
        ChangeKind.GROWTH -> stringResource(R.string.in_rise_growth, name, Money.format(c.deltaMinor), currency, c.percent ?: 0)
        ChangeKind.NEW -> stringResource(R.string.in_rise_new, name, Money.format(c.currentMinor), currency)
        ChangeKind.ONE_OFF -> stringResource(R.string.in_rise_one_off, name, Money.format(c.deltaMinor), currency)
    }
    val body = stringResource(
        R.string.in_rise_body,
        Money.format(c.currentMinor), currency, spanText(r.currentSpan),
        Money.format(c.previousMinor), spanText(r.previousSpan),
    )
    val advice = stringResource(
        when (c.kind) {
            ChangeKind.GROWTH -> R.string.in_advice_growth
            ChangeKind.NEW -> R.string.in_advice_new
            ChangeKind.ONE_OFF -> R.string.in_advice_one_off
        },
    )
    val suggestion = r.budgetSuggestion
    val extra = suggestion?.let {
        stringResource(R.string.in_advice_budget, it.months.size, Money.format(it.limitMinor), currency)
    }
    val largest = c.largest
    val evidence = buildList {
        add(stringResource(R.string.in_ev_now, spanText(r.currentSpan), Money.format(c.currentMinor), currency, c.currentCount))
        add(stringResource(R.string.in_ev_before, spanText(r.previousSpan), Money.format(c.previousMinor), currency, c.previousCount))
        add(
            stringResource(
                R.string.in_ev_largest,
                txTitle(largest, categoryName), Money.format(largest.amountMinor), currency,
                dayText(java.time.Instant.ofEpochMilli(largest.timestamp).atZone(java.time.ZoneId.systemDefault()).toLocalDate()),
            ),
        )
        if (c.kind == ChangeKind.NEW) {
            add(stringResource(R.string.in_ev_rule_new, Money.format(InsightRules.GROWTH_MIN_MINOR), currency))
        } else {
            add(stringResource(R.string.in_ev_rule_growth, InsightRules.GROWTH_MIN_PERCENT, Money.format(InsightRules.GROWTH_MIN_MINOR), currency))
        }
        if (c.kind == ChangeKind.ONE_OFF) {
            add(stringResource(R.string.in_ev_rule_one_off, InsightRules.ONE_OFF_SHARE_PERCENT))
        }
        suggestion?.months?.forEach { m ->
            add(stringResource(R.string.in_ev_budget_month, monthText(m.month), Money.format(m.amountMinor), currency))
        }
    }
    InsightCard("rise_${r.scope.name}_${c.categoryKey}", title, body, advice, evidence, extra)
}

@Composable
private fun PaceCard(p: Insight.MonthPace, today: LocalDate) {
    val currency = stringResource(R.string.currency_symbol)
    val title = stringResource(R.string.in_pace_title)
    val body = stringResource(
        R.string.in_pace_body,
        Money.format(p.spentMinor), currency, p.elapsedDays, p.daysInMonth, Money.format(p.projectedMinor),
    )
    val extra = p.previousMonthMinor?.let { stringResource(R.string.in_pace_prev, Money.format(it), currency) }
    val start = today.withDayOfMonth(1)
    val evidence = listOf(
        stringResource(R.string.in_ev_pace_ops, p.expenseCount, dayText(start), dayText(today)),
        stringResource(
            R.string.in_ev_pace_calc,
            Money.format(p.spentMinor), p.elapsedDays, p.daysInMonth, Money.format(p.projectedMinor), currency,
        ),
        stringResource(R.string.in_ev_pace_rule, InsightRules.PACE_MIN_DAYS, InsightRules.PACE_MIN_EXPENSES),
    )
    InsightCard("pace", title, body, stringResource(R.string.in_pace_caveat), evidence, extra)
}

@Composable
private fun UnusualCard(u: Insight.UnusualExpense, categoryName: (String) -> String) {
    val currency = stringResource(R.string.currency_symbol)
    val tx = u.tx
    val date = java.time.Instant.ofEpochMilli(tx.timestamp).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
    val ratio = if (u.typicalMinor > 0) (tx.amountMinor / u.typicalMinor).toInt() else 0
    val title = stringResource(R.string.in_unusual_title, txTitle(tx, categoryName))
    val body = stringResource(
        R.string.in_unusual_body,
        Money.format(tx.amountMinor), currency, dayText(date), ratio, categoryName(tx.categoryKey), Money.format(u.typicalMinor),
    )
    val evidence = listOf(
        stringResource(R.string.in_ev_unusual_base, u.samples, InsightRules.UNUSUAL_LOOKBACK_DAYS, Money.format(u.typicalMinor), currency),
        stringResource(
            R.string.in_ev_unusual_rule,
            InsightRules.UNUSUAL_FACTOR, Money.format(InsightRules.UNUSUAL_MIN_MINOR), currency,
        ),
    )
    InsightCard("unusual_${tx.id}", title, body, stringResource(R.string.in_unusual_advice), evidence)
}

@Composable
private fun RecurringCard(p: com.example.voicewallet.domain.RecurringCandidate, categoryName: (String) -> String) {
    val currency = stringResource(R.string.currency_symbol)
    val every = stringResource(if (p.period == RepeatPeriod.WEEKLY) R.string.in_every_week else R.string.in_every_month)
    val title = stringResource(R.string.in_recurring_title, p.note.ifBlank { categoryName(p.categoryKey) })
    val body = stringResource(
        R.string.in_recurring_body,
        Money.format(p.typicalMinor), currency, every, dayText(p.nextExpected),
    )
    val advice = stringResource(if (p.alreadyScheduled) R.string.in_recurring_scheduled else R.string.in_recurring_advice)
    val evidence = buildList {
        add(stringResource(R.string.in_ev_recurring_found, p.occurrences.size))
        p.occurrences.forEach { tx ->
            val date = java.time.Instant.ofEpochMilli(tx.timestamp).atZone(java.time.ZoneId.systemDefault()).toLocalDate()
            add("${dayText(date)}, ${date.year}: ${Money.format(tx.amountMinor)} $currency")
        }
        add(
            stringResource(
                R.string.in_ev_recurring_rule,
                InsightRules.RECURRING_MIN_OCCURRENCES, InsightRules.AMOUNT_TOLERANCE_PERCENT,
            ),
        )
    }
    InsightCard("recurring_${p.occurrences.last().id}", title, body, advice, evidence)
}
