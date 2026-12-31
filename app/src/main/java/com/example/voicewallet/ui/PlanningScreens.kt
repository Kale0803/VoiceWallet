package com.example.voicewallet.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Savings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.domain.BudgetRules
import com.example.voicewallet.domain.BudgetStatus
import com.example.voicewallet.domain.CategoryDelta
import com.example.voicewallet.domain.CategoryTotal
import com.example.voicewallet.domain.PeriodComparison
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.Analytics
import com.example.voicewallet.domain.AnalyticsPeriod
import com.example.voicewallet.domain.BudgetLevel
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.GoalRules
import com.example.voicewallet.domain.MonthPoint
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.OpResult
import com.example.voicewallet.domain.OverviewScope
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.time.LocalDate

@Composable
private fun planningError(e: FinanceError): String = stringResource(
    when (e) {
        FinanceError.INVALID_AMOUNT -> R.string.err_amount
        FinanceError.INSUFFICIENT_FUNDS -> R.string.err_insufficient
        FinanceError.INSUFFICIENT_GOAL_FUNDS -> R.string.err_goal_funds
        FinanceError.BLANK_NAME -> R.string.name_required
        else -> R.string.err_generic
    }
)

/** «Осталось», «израсходован» или «превышение на» — одинаково на главной и в бюджетах. */
@Composable
internal fun budgetLeftText(st: BudgetStatus, currency: String): String = when {
    st.isOver -> stringResource(R.string.budget_over_by, "${Money.format(-st.leftMinor)} $currency")
    st.isExhausted -> stringResource(R.string.budget_state_full)
    else -> stringResource(R.string.budget_left, "${Money.format(st.leftMinor)} $currency")
}

@Composable
internal fun levelColor(level: BudgetLevel): Color = when (level) {
    BudgetLevel.OK -> MaterialTheme.colorScheme.primary
    BudgetLevel.WARN_80 -> MaterialTheme.colorScheme.tertiary
    BudgetLevel.WARN_90, BudgetLevel.OVER -> appColors.expense
}

private fun paneContent(padding: PaddingValues) =
    PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = padding.calculateBottomPadding() + 24.dp)

// ---------------------------------------------------------------- Аналитика

@Composable
fun AnalyticsPane(vm: MainViewModel, padding: PaddingValues, onOpenPayments: () -> Unit = {}) {
    val ui by vm.analytics.collectAsStateWithLifecycle()
    val period by vm.analyticsPeriod.collectAsStateWithLifecycle()
    val accountFilter by vm.analyticsAccount.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val insights by vm.insights.collectAsStateWithLifecycle()
    // Названия категорий в выводах обновляются, когда список категорий загрузился или изменился.
    val categoryList by vm.categories.collectAsStateWithLifecycle()
    val insightCategoryName: (String) -> String = remember(categoryList) { { key -> vm.categoryName(key) } }
    var insightsScope by rememberSaveable { mutableStateOf(OverviewScope.MONTH) }
    val currency = stringResource(R.string.currency_symbol)
    val cs = MaterialTheme.colorScheme
    val r = ui.current
    val schedules by vm.recurring.collectAsStateWithLifecycle()
    val occurrences by vm.occurrences.collectAsStateWithLifecycle()
    val txs by vm.transactions.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    // Регулярные расходы — только по расписаниям пользователя; разовые платежи сюда не входят.
    val regular = schedules.filter {
        it.type == TxType.EXPENSE && it.isEnabled && it.period != RepeatPeriod.ONCE &&
            (accountFilter == null || it.accountId == accountFilter)
    }.sortedBy { it.nextDay }
    val recorded = remember(txs, occurrences, accountFilter, period, today) {
        val (from, to) = period.range(today, ZoneId.systemDefault())
        Analytics.recordedBySchedule(txs, occurrences.mapNotNull { it.transactionId }.toSet(), accountFilter, from, to)
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = paneContent(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        insightsItems(
            report = insights,
            scope = insightsScope,
            onScope = { insightsScope = it },
            categoryName = insightCategoryName,
        )
        item(key = "details_header") { PaneSection(stringResource(R.string.in_details_title)) }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnalyticsPeriod.entries.forEach { p ->
                    Pill(
                        stringResource(
                            when (p) {
                                AnalyticsPeriod.THIS_MONTH -> R.string.an_p_month
                                AnalyticsPeriod.LAST_MONTH -> R.string.an_p_last
                                AnalyticsPeriod.LAST_3_MONTHS -> R.string.an_p_3m
                                AnalyticsPeriod.THIS_YEAR -> R.string.an_p_year
                                AnalyticsPeriod.ALL -> R.string.an_p_all
                            }
                        ),
                        selected = period == p,
                        onClick = { vm.setAnalyticsPeriod(p) },
                    )
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(
                    stringResource(R.string.an_all_accounts),
                    selected = accountFilter == null,
                    onClick = { vm.setAnalyticsAccount(null) },
                )
                accounts.forEach { a ->
                    Pill(
                        a.account.displayName(),
                        selected = accountFilter == a.account.id,
                        onClick = { vm.setAnalyticsAccount(a.account.id) },
                    )
                }
            }
        }
        item {
            val prev = ui.previous
            AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    StatTile(
                        Icons.Rounded.ArrowDownward, stringResource(R.string.an_income), r.incomeMinor, currency,
                        appColors.income, appColors.incomeSoft, Modifier.weight(1f),
                    )
                    StatTile(
                        Icons.Rounded.ArrowUpward, stringResource(R.string.an_expense), r.expenseMinor, currency,
                        appColors.expense, appColors.expenseSoft, Modifier.weight(1f),
                    )
                }
                AmountRow(stringResource(R.string.an_difference), r.differenceMinor, currency)
                if (r.adjustmentsMinor != 0L) {
                    AmountRow(stringResource(R.string.an_adjustments), r.adjustmentsMinor, currency)
                }
                val span = ui.previousSpan
                if (prev == null || span == null) {
                    Text(stringResource(R.string.an_no_prev), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                } else {
                    Text(stringResource(R.string.an_vs_prev_title), style = MaterialTheme.typography.titleSmall)
                    Text(
                        stringResource(R.string.an_compare_dates, dateText(span.first), dateText(span.second)),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                    if (ui.comparison == PeriodComparison.NO_RECORDS) {
                        Text(stringResource(R.string.an_prev_none), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                    } else {
                        val partial = ui.comparison == PeriodComparison.PARTIAL_HISTORY
                        ComparisonRow(stringResource(R.string.an_income), ui.compared.incomeMinor, prev.incomeMinor, currency, goodWhenUp = true, percent = !partial)
                        ComparisonRow(stringResource(R.string.an_expense), ui.compared.expenseMinor, prev.expenseMinor, currency, goodWhenUp = false, percent = !partial)
                        if (partial) {
                            Text(
                                stringResource(R.string.an_prev_partial, ui.firstRecordDay?.let { dateText(it) }.orEmpty()),
                                style = MaterialTheme.typography.bodySmall,
                                color = cs.onSurfaceVariant,
                            )
                        }
                    }
                }
                Text(
                    stringResource(R.string.an_transfers_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        // Изменения по категориям — только когда прошлый отрезок полностью покрыт записями.
        val deltas = ui.previous?.takeIf { ui.comparison == PeriodComparison.OK }
            ?.let { Analytics.compareCategories(ui.compared.expenseByCategory, it.expenseByCategory) }
            .orEmpty()

        if (r.expenseByCategory.isNotEmpty() || deltas.isNotEmpty()) {
            item { PaneSection(stringResource(R.string.an_facts_title)) }
            item { FactsCard(r.expenseByCategory.firstOrNull(), deltas, currency) }
        }

        if (r.expenseByCategory.isNotEmpty()) {
            item { PaneSection(stringResource(R.string.an_by_category)) }
            item {
                // Кольцо уже есть на «Обзоре»: здесь достаточно списка с долями.
                CategoryBreakdown(
                    r.expenseByCategory, r.expenseMinor, stringResource(R.string.an_expense), currency,
                    showChart = false,
                    note = { total ->
                        deltas.firstOrNull { it.categoryKey == total.categoryKey }?.let { d ->
                            val amount = "${Money.format(kotlin.math.abs(d.deltaMinor))} $currency"
                            when {
                                d.previousMinor == 0L -> stringResource(R.string.an_cat_new)
                                d.deltaMinor > 0 -> stringResource(R.string.an_cat_up, amount)
                                d.deltaMinor < 0 -> stringResource(R.string.an_cat_down, amount)
                                else -> stringResource(R.string.an_cat_same)
                            }
                        }
                    },
                )
            }
        }

        if (regular.isNotEmpty() || recorded.isNotEmpty()) {
            item { PaneSection(stringResource(R.string.an_regular_title)) }
            item { RegularCard(regular, recorded, today, currency, onOpenPayments) }
        }

        if (r.byAccount.isNotEmpty()) {
            item { PaneSection(stringResource(R.string.an_by_account)) }
            item {
                AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    r.byAccount.forEach { row ->
                        val acc = accounts.firstOrNull { it.account.id == row.accountId }
                        val share = if (r.expenseMinor > 0) row.expenseMinor.toFloat() / r.expenseMinor else 0f
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            acc?.let { AccountBadge(it.account, size = 40.dp) }
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(Modifier.fillMaxWidth()) {
                                    Text(
                                        acc?.account?.displayName().orEmpty(),
                                        style = MaterialTheme.typography.titleSmall,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f),
                                    )
                                    Text("−${Money.format(row.expenseMinor)} $currency", style = MaterialTheme.typography.titleSmall)
                                }
                                ProgressBar(share, acc?.account?.accent() ?: cs.primary, height = 5.dp)
                                if (row.incomeMinor > 0) {
                                    Text("+${Money.format(row.incomeMinor)} $currency", style = MaterialTheme.typography.bodySmall, color = appColors.income)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (r.monthly.size > 1) {
            item { PaneSection(stringResource(R.string.an_monthly)) }
            item { MonthlyBars(r.monthly, currency) }
        }

        if (r.largest.isNotEmpty()) {
            item { PaneSection(stringResource(R.string.an_largest)) }
            item {
                Column(Modifier.fillMaxWidth().appCard(CardShape).clip(CardShape).padding(vertical = 4.dp)) {
                    r.largest.forEach { tx -> TransactionRow(tx, onClick = { vm.edit(tx) }) }
                }
            }
        }
    }
}

@Composable
private fun PaneSection(title: String) = SectionHeader(title, modifier = Modifier.padding(top = 8.dp))

@Composable
private fun StatTile(
    icon: ImageVector,
    label: String,
    minor: Long,
    currency: String,
    color: Color,
    background: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier.clip(RoundedCornerShape(18.dp)).background(background).padding(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(4.dp))
        AnimatedMoney(
            minor = minor,
            style = if (isNarrowScreen()) MaterialTheme.typography.titleMedium else MaterialTheme.typography.titleLarge,
            color = color,
            suffix = " $currency",
        )
    }
}

@Composable
private fun AmountRow(label: String, minor: Long, currency: String) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        val sign = if (minor > 0) "+" else ""
        Text("$sign${Money.format(minor)} $currency", style = MaterialTheme.typography.titleMedium)
    }
}

/** Доходы и расходы по месяцам. Нажатие на месяц показывает его суммы. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MonthlyBars(points: List<MonthPoint>, currency: String) {
    val cs = MaterialTheme.colorScheme
    val colors = appColors
    val max = points.maxOf { maxOf(it.incomeMinor, it.expenseMinor) }.coerceAtLeast(1L)
    val locale = Locale.getDefault()
    var selected by remember(points) { mutableIntStateOf(points.lastIndex) }
    val grow = remember { Animatable(0f) }
    LaunchedEffect(points) {
        grow.snapTo(0f)
        grow.animateTo(1f, tween(600))
    }
    val scroll = rememberScrollState()
    val scrollable = points.size > 8
    // Длинная история: прокручиваем к свежим месяцам.
    LaunchedEffect(points.size, scroll.maxValue) { if (scrollable) scroll.scrollTo(scroll.maxValue) }

    AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LegendKey(colors.incomeFill, stringResource(R.string.an_income))
            Spacer(Modifier.width(16.dp))
            LegendKey(colors.expenseFill, stringResource(R.string.an_expense))
        }
        val point = points[selected.coerceIn(0, points.lastIndex)]
        val monthTitle = DateTimeFormatter.ofPattern("LLLL yyyy", locale).format(point.month.atDay(1))
            .replaceFirstChar { it.titlecase(locale) }
        Column {
            Text(monthTitle, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            // FlowRow: крупные суммы при большом шрифте переносятся на вторую строку.
            FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Text("+${Money.format(point.incomeMinor)} $currency", style = MaterialTheme.typography.titleMedium, color = colors.income)
                Text("−${Money.format(point.expenseMinor)} $currency", style = MaterialTheme.typography.titleMedium, color = colors.expense)
            }
        }
        Row(
            Modifier
                .fillMaxWidth()
                .height(150.dp)
                .then(if (scrollable) Modifier.horizontalScroll(scroll) else Modifier),
        ) {
            points.forEachIndexed { index, pt ->
                val column = if (scrollable) Modifier.width(44.dp) else Modifier.weight(1f)
                Column(
                    column
                        .fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (index == selected) cs.surfaceContainer else Color.Transparent)
                        .clickable { selected = index }
                        .padding(vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(
                        Modifier.weight(1f),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Bar(pt.incomeMinor.toFloat() / max * grow.value, colors.incomeFill)
                        Bar(pt.expenseMinor.toFloat() / max * grow.value, colors.expenseFill)
                    }
                    Text(
                        pt.month.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                        style = MaterialTheme.typography.labelSmall,
                        color = if (index == selected) cs.onSurface else cs.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }
        Text(
            stringResource(R.string.an_chart_max, Money.format(max), currency),
            style = MaterialTheme.typography.labelSmall,
            color = cs.onSurfaceVariant,
        )
    }
}

@Composable
private fun Bar(fraction: Float, color: Color) {
    Box(
        Modifier
            .width(11.dp)
            .fillMaxHeight(fraction.coerceIn(0.01f, 1f))
            .background(color, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp)),
    )
}

@Composable
private fun LegendKey(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(color, CircleShape))
        Spacer(Modifier.width(6.dp))
        Text(label, style = MaterialTheme.typography.labelMedium)
    }
}

@Composable
private fun ComparisonRow(
    label: String,
    current: Long,
    previous: Long,
    currency: String,
    goodWhenUp: Boolean,
    percent: Boolean = true,
) {
    val cs = MaterialTheme.colorScheme
    val change = if (percent) Analytics.changePercent(current, previous) else null
    val good = change == null || change == 0 || (change > 0) == goodWhenUp
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                "${Money.format(current)} $currency",
                style = MaterialTheme.typography.titleSmall,
            )
            Text(
                stringResource(R.string.an_was, Money.format(previous), currency),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        Text(
            if (change == null) "—" else (if (change > 0) "+" else "") + "$change%",
            style = MaterialTheme.typography.labelLarge,
            color = when {
                change == null -> cs.onSurfaceVariant
                good -> appColors.income
                else -> appColors.expense
            },
            modifier = Modifier
                .clip(CircleShape)
                .background(
                    when {
                        change == null -> cs.surfaceContainer
                        good -> appColors.incomeSoft
                        else -> appColors.expenseSoft
                    },
                )
                .padding(horizontal = 10.dp, vertical = 4.dp),
        )
    }
}

/** Простые выводы из записей: только то, что прямо следует из сумм. */
@Composable
private fun FactsCard(top: CategoryTotal?, deltas: List<CategoryDelta>, currency: String) {
    val catalog = LocalCategories.current
    val up = deltas.filter { it.deltaMinor > 0 }.maxByOrNull { it.deltaMinor }
    val down = deltas.filter { it.deltaMinor < 0 }.minByOrNull { it.deltaMinor }
    AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        top?.let {
            Text(
                stringResource(
                    R.string.an_fact_top, catalog.resolve(it.categoryKey).title(),
                    "${Money.format(it.amountMinor)} $currency", (it.share * 100).roundToInt(),
                ),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        up?.let {
            Text(
                stringResource(R.string.an_fact_up, catalog.resolve(it.categoryKey).title(), "${Money.format(it.deltaMinor)} $currency"),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
        down?.let {
            Text(
                stringResource(R.string.an_fact_down, catalog.resolve(it.categoryKey).title(), "${Money.format(-it.deltaMinor)} $currency"),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

private const val SHOWN_SCHEDULES = 5

@Composable
private fun RegularCard(
    schedules: List<RecurringEntity>,
    recorded: List<TransactionEntity>,
    today: LocalDate,
    currency: String,
    onOpen: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(stringResource(R.string.an_regular_note), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        schedules.take(SHOWN_SCHEDULES).forEach { s ->
            val next = LocalDate.ofEpochDay(s.nextDay)
            Column {
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        s.title, style = MaterialTheme.typography.titleSmall, maxLines = 1,
                        overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 8.dp),
                    )
                    Text("${Money.format(s.amountMinor)} $currency", style = MaterialTheme.typography.titleSmall)
                }
                val date = if (next.isBefore(today)) stringResource(R.string.rp_overdue_since, dateText(next))
                else stringResource(R.string.rp_next, dateText(next))
                Text(
                    "${periodName(s.period)} · $date",
                    style = MaterialTheme.typography.bodySmall,
                    color = if (next.isBefore(today)) appColors.expense else cs.onSurfaceVariant,
                )
            }
        }
        if (schedules.size > SHOWN_SCHEDULES) {
            Text(
                stringResource(R.string.an_regular_more, schedules.size - SHOWN_SCHEDULES),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        Text(
            stringResource(
                R.string.an_regular_recorded,
                "${Money.format(recorded.sumOf { it.amountMinor })} $currency", recorded.size,
            ),
            style = MaterialTheme.typography.bodyMedium,
        )
        TextButton(onClick = onOpen) { Text(stringResource(R.string.an_regular_open)) }
    }
}

// ---------------------------------------------------------------- Бюджеты

@Composable
fun BudgetsPane(vm: MainViewModel, padding: PaddingValues) {
    val items by vm.budgetItems.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val currency = stringResource(R.string.currency_symbol)
    var dialogFor by remember { mutableStateOf<String?>(null) } // "" — новая; иначе id категории
    var showDialog by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = paneContent(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (items.isEmpty()) {
            item {
                EmptyBlock(
                    icon = Icons.Rounded.Savings,
                    title = stringResource(R.string.budget_none),
                    subtitle = stringResource(R.string.budget_empty_sub),
                    actionLabel = stringResource(R.string.add_budget),
                    onAction = { dialogFor = ""; showDialog = true },
                )
            }
        } else {
            item {
                val total = BudgetRules.summary(items.map { it.status })
                val accent = if (total.spentMinor > total.limitMinor) appColors.expense else cs.primary
                val month = today.month.getDisplayName(TextStyle.FULL_STANDALONE, Locale.getDefault())
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                stringResource(R.string.budget_month_spent, month),
                                style = MaterialTheme.typography.labelLarge,
                                color = cs.onSurfaceVariant,
                            )
                            Text("${Money.format(total.spentMinor)} $currency", style = MaterialTheme.typography.headlineMedium)
                            Text(
                                stringResource(R.string.budget_of_limit, "${Money.format(total.limitMinor)} $currency"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        if (total.limitMinor > 0) {
                            Text("${total.spentMinor * 100 / total.limitMinor}%", style = MaterialTheme.typography.titleLarge, color = accent)
                        }
                    }
                    ProgressBar(if (total.limitMinor > 0) total.spentMinor.toFloat() / total.limitMinor else 0f, accent)
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        // Остаток и перерасход считаются по каждой категории и не гасят друг друга.
                        Text(
                            stringResource(R.string.budget_left, "${Money.format(total.remainingMinor)} $currency"),
                            style = MaterialTheme.typography.labelLarge,
                        )
                        if (total.overMinor > 0) {
                            Text(
                                stringResource(R.string.budget_sum_over, "${Money.format(total.overMinor)} $currency"),
                                style = MaterialTheme.typography.labelLarge,
                                color = appColors.expense,
                            )
                        }
                        val notes = buildList {
                            if (total.overCount > 0) add(stringResource(R.string.budget_count_over, total.overCount))
                            if (total.exhaustedCount > 0) add(stringResource(R.string.budget_count_full, total.exhaustedCount))
                            if (total.nearCount > 0) add(stringResource(R.string.budget_count_near, total.nearCount))
                            if (isEmpty()) add(stringResource(R.string.budget_all_ok))
                        }
                        notes.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
                    }
                }
            }
        }
        items(items, key = { it.categoryId }) { item ->
            val st = item.status
            val category = LocalCategories.current.resolve(item.categoryId)
            val color = levelColor(st.level)
            AppCard(
                Modifier.fillMaxWidth(),
                onClick = { dialogFor = item.categoryId; showDialog = true },
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryIcon(category, size = 40.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(category.title(), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.budget_spent_of, "${Money.format(st.spentMinor)} $currency", "${Money.format(st.limitMinor)} $currency"),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Text("${st.percent}%", style = MaterialTheme.typography.titleMedium, color = color)
                }
                ProgressBar(st.percent / 100f, color)
                val state = when {
                    st.isOver -> R.string.budget_state_over
                    st.isExhausted -> R.string.budget_state_full
                    st.level != BudgetLevel.OK -> R.string.budget_state_near
                    else -> R.string.budget_state_ok
                }
                Text(stringResource(state), style = MaterialTheme.typography.labelLarge, color = color)
                if (!st.isExhausted) {
                    Text(budgetLeftText(st, currency), style = MaterialTheme.typography.bodyMedium)
                }
                BudgetRules.perDayMinor(st.leftMinor, today)?.let { perDay ->
                    Text(
                        stringResource(R.string.budget_per_day, "${Money.format(perDay)} $currency", BudgetRules.daysLeft(today)),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
        }
        if (items.isNotEmpty()) {
            item {
                SecondaryButton(
                    stringResource(R.string.add_budget),
                    onClick = { dialogFor = ""; showDialog = true },
                    modifier = Modifier.fillMaxWidth(),
                    icon = Icons.Rounded.Add,
                )
            }
        }
    }

    if (showDialog) {
        val existing = items.firstOrNull { it.categoryId == dialogFor }
        BudgetForm(
            vm = vm,
            fixedCategoryId = dialogFor?.takeIf { it.isNotEmpty() },
            initialLimitMinor = existing?.status?.limitMinor,
            hasBudget = existing != null,
            takenIds = items.map { it.categoryId }.toSet(),
            onDismiss = { showDialog = false },
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun BudgetForm(
    vm: MainViewModel,
    fixedCategoryId: String?,
    initialLimitMinor: Long?,
    hasBudget: Boolean,
    takenIds: Set<String>,
    onDismiss: () -> Unit,
) {
    val catalog = LocalCategories.current
    val choices = remember(catalog, takenIds) { catalog.visible(TxType.EXPENSE).filter { it.id !in takenIds } }
    var categoryId by remember { mutableStateOf(fixedCategoryId ?: choices.firstOrNull()?.id) }
    var text by remember { mutableStateOf(initialLimitMinor?.let { Money.plain(it) }.orEmpty()) }
    var error by remember { mutableStateOf<FinanceError?>(null) }
    var removing by remember { mutableStateOf(false) }
    val limit = Money.toMinor(text)

    FormSheet(
        title = stringResource(R.string.budgets_title),
        confirmLabel = stringResource(R.string.save),
        confirmEnabled = categoryId != null && limit != null && limit > 0,
        onConfirm = {
            vm.setBudget(categoryId!!, limit!!) { res ->
                if (res is OpResult.Err) error = res.error else onDismiss()
            }
        },
        onDismiss = onDismiss,
        extra = if (hasBudget) {
            {
                // Лимит убирается только со второго нажатия, чтобы не потерять его случайно.
                TextButton(
                    onClick = { if (removing) { vm.removeBudget(fixedCategoryId!!); onDismiss() } else removing = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(if (removing) R.string.budget_remove_confirm else R.string.remove), color = appColors.expense)
                }
            }
        } else null,
    ) {
        if (fixedCategoryId == null) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                choices.forEach { c ->
                    Pill(c.title(), selected = categoryId == c.id, onClick = { categoryId = c.id })
                }
            }
        } else {
            Text(catalog.resolve(fixedCategoryId).title(), style = MaterialTheme.typography.titleMedium)
        }
        AppTextField(
            value = text,
            onValueChange = { text = amountInput(it) },
            label = stringResource(R.string.budget_limit),
            keyboardType = KeyboardType.Decimal,
        )
        error?.let { FormError(planningError(it)) }
    }
}

// ---------------------------------------------------------------- Цели

@Composable
fun GoalsPane(vm: MainViewModel, padding: PaddingValues) {
    val goals by vm.goals.collectAsStateWithLifecycle()
    val activity by vm.goalActivity.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val currency = stringResource(R.string.currency_symbol)
    val cs = MaterialTheme.colorScheme
    var showNew by remember { mutableStateOf(false) }
    var contribution by remember { mutableStateOf<Pair<GoalProgress, Boolean>?>(null) } // цель, возврат?
    var deleting by remember { mutableStateOf<GoalProgress?>(null) }

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = paneContent(padding),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (goals.isEmpty()) {
            item {
                EmptyBlock(
                    icon = Icons.Rounded.Flag,
                    title = stringResource(R.string.goal_none),
                    subtitle = stringResource(R.string.goal_note),
                    actionLabel = stringResource(R.string.goal_new),
                    onAction = { showNew = true },
                )
            }
        }
        if (goals.isNotEmpty()) {
            item {
                val total = GoalRules.summary(goals)
                AppCard(Modifier.fillMaxWidth(), contentPadding = PaddingValues(20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(stringResource(R.string.goal_sum_title), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                            Text("${Money.format(total.savedMinor)} $currency", style = MaterialTheme.typography.headlineMedium)
                            Text(
                                stringResource(R.string.budget_of_limit, "${Money.format(total.targetMinor)} $currency"),
                                style = MaterialTheme.typography.bodyMedium,
                                color = cs.onSurfaceVariant,
                            )
                        }
                        Text("${total.percent}%", style = MaterialTheme.typography.titleLarge, color = cs.primary)
                    }
                    ProgressBar(total.percent / 100f, cs.primary)
                    Text(
                        stringResource(R.string.goal_sum_reached, total.reached, total.count),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
            }
        }
        items(goals, key = { it.goal.id }) { g ->
            val pct = GoalRules.percent(g.savedMinor, g.goal.targetMinor)
            val reached = GoalRules.isReached(g.savedMinor, g.goal.targetMinor)
            val accent = if (reached) appColors.income else cs.primary
            AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconBadge(Icons.Rounded.Flag, accent)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(g.goal.name, style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.goal_saved_of, "${Money.format(g.savedMinor)} $currency", "${Money.format(g.goal.targetMinor)} $currency"),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Text("$pct%", style = MaterialTheme.typography.titleMedium, color = accent)
                    IconButton(onClick = { deleting = g }) {
                        Icon(Icons.Rounded.DeleteOutline, stringResource(R.string.goal_delete, g.goal.name), tint = cs.onSurfaceVariant)
                    }
                }
                ProgressBar(pct / 100f, accent)
                if (reached) {
                    Text(stringResource(R.string.goal_reached), style = MaterialTheme.typography.labelLarge, color = appColors.income)
                } else {
                    Text(
                        stringResource(R.string.goal_left, "${Money.format(g.goal.targetMinor - g.savedMinor)} $currency"),
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                    )
                }
                val history = activity[g.goal.id]
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    if (g.savedMinor > g.goal.targetMinor) {
                        Text(
                            stringResource(R.string.goal_over, "${Money.format(g.savedMinor - g.goal.targetMinor)} $currency"),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    if (history != null && history.monthNetMinor != 0L) {
                        val sign = if (history.monthNetMinor > 0) "+" else ""
                        Text(
                            stringResource(R.string.goal_month, "$sign${Money.format(history.monthNetMinor)} $currency"),
                            style = MaterialTheme.typography.bodySmall,
                        )
                    }
                    val last = history?.lastTopUpAt
                    Text(
                        if (last == null) stringResource(R.string.goal_no_topups)
                        else stringResource(
                            R.string.goal_last_topup,
                            dateText(Instant.ofEpochMilli(last).atZone(ZoneId.systemDefault()).toLocalDate()),
                        ),
                        style = MaterialTheme.typography.bodySmall,
                        color = cs.onSurfaceVariant,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    PrimaryButton(stringResource(R.string.goal_topup), onClick = { contribution = g to false }, modifier = Modifier.weight(1f))
                    // Пока в цели пусто, забирать нечего.
                    if (g.savedMinor > 0) {
                        SecondaryButton(
                            stringResource(R.string.goal_takeback),
                            onClick = { contribution = g to true },
                            modifier = Modifier.weight(1f),
                        )
                    }
                }
            }
        }
        if (goals.isNotEmpty()) {
            item {
                SecondaryButton(stringResource(R.string.goal_new), onClick = { showNew = true }, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Add)
            }
        item {
            Text(
                stringResource(R.string.goal_note),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            )
        }
        }
    }

    if (showNew) NewGoalForm(vm, onDismiss = { showNew = false })
    deleting?.let { g ->
        DeleteGoalForm(vm, g, accounts.filter { !it.account.isArchived }, onDismiss = { deleting = null })
    }
    contribution?.let { (g, withdraw) ->
        ContributeForm(vm, g, withdraw, accounts.filter { !it.account.isArchived }, onDismiss = { contribution = null })
    }
}

@Composable
private fun NewGoalForm(vm: MainViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<FinanceError?>(null) }
    val minor = Money.toMinor(target)
    FormSheet(
        title = stringResource(R.string.goal_new),
        confirmLabel = stringResource(R.string.create),
        confirmEnabled = name.isNotBlank() && minor != null && minor > 0,
        onConfirm = { vm.createGoal(name, minor!!) { res -> if (res is OpResult.Err) error = res.error else onDismiss() } },
        onDismiss = onDismiss,
    ) {
        AppTextField(value = name, onValueChange = { name = it }, label = stringResource(R.string.goal_name))
        AppTextField(
            value = target,
            onValueChange = { target = amountInput(it) },
            label = stringResource(R.string.goal_target),
            keyboardType = KeyboardType.Decimal,
        )
        error?.let { FormError(planningError(it)) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContributeForm(
    vm: MainViewModel,
    goal: GoalProgress,
    withdraw: Boolean,
    accounts: List<AccountBalance>,
    onDismiss: () -> Unit,
) {
    // Счёт не подставляется молча: пользователь выбирает его сам.
    var accountId by remember { mutableStateOf<Long?>(null) }
    var text by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<FinanceError?>(null) }
    val minor = Money.toMinor(text)
    FormSheet(
        title = goal.goal.name,
        confirmLabel = stringResource(if (withdraw) R.string.goal_takeback else R.string.goal_topup),
        confirmEnabled = accountId != null && minor != null && minor > 0,
        onConfirm = {
            val signed = if (withdraw) -minor!! else minor!!
            vm.contributeToGoal(goal.goal.id, accountId!!, signed) { res ->
                if (res is OpResult.Err) error = res.error else onDismiss()
            }
        },
        onDismiss = onDismiss,
    ) {
        Text(stringResource(R.string.goal_account), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            accounts.forEach { a ->
                Pill(a.account.displayName(), selected = accountId == a.account.id, onClick = { accountId = a.account.id })
            }
        }
        AppTextField(
            value = text,
            onValueChange = { text = amountInput(it) },
            label = stringResource(R.string.amount),
            keyboardType = KeyboardType.Decimal,
        )
        error?.let { FormError(planningError(it)) }
    }
}

/** Подтверждение удаления цели. Если в цели есть деньги, пользователь сам решает, что с ними делать. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DeleteGoalForm(
    vm: MainViewModel,
    goal: GoalProgress,
    accounts: List<AccountBalance>,
    onDismiss: () -> Unit,
) {
    val hasMoney = goal.savedMinor > 0
    val currency = stringResource(R.string.currency_symbol)
    val cs = MaterialTheme.colorScheme
    // Ни вариант, ни счёт не подставляются молча: речь о деньгах.
    var giveBack by remember { mutableStateOf<Boolean?>(null) }
    var accountId by remember { mutableStateOf<Long?>(null) }
    var error by remember { mutableStateOf<FinanceError?>(null) }
    var busy by remember { mutableStateOf(false) }
    FormSheet(
        title = stringResource(R.string.goal_delete_title, goal.goal.name),
        confirmLabel = stringResource(R.string.remove),
        confirmEnabled = !hasMoney || giveBack == false || (giveBack == true && accountId != null),
        onConfirm = {
            busy = true
            vm.deleteGoal(goal.goal.id, accountId.takeIf { giveBack == true }) { res ->
                busy = false
                if (res is OpResult.Err) error = res.error else onDismiss()
            }
        },
        onDismiss = onDismiss,
        busy = busy,
    ) {
        if (!hasMoney) {
            Text(stringResource(R.string.goal_delete_empty), color = cs.onSurfaceVariant)
        } else {
            Text(stringResource(R.string.goal_delete_saved, "${Money.format(goal.savedMinor)} $currency"), color = cs.onSurfaceVariant)
            Pill(stringResource(R.string.goal_delete_return), selected = giveBack == true, onClick = { giveBack = true })
            Pill(stringResource(R.string.goal_delete_keep), selected = giveBack == false, onClick = { giveBack = false })
            if (giveBack == true) {
                Text(stringResource(R.string.goal_account), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { a ->
                        Pill(a.account.displayName(), selected = accountId == a.account.id, onClick = { accountId = a.account.id })
                    }
                }
            }
            if (giveBack == false) {
                Text(stringResource(R.string.goal_delete_keep_hint), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        error?.let { FormError(planningError(it)) }
    }
}
