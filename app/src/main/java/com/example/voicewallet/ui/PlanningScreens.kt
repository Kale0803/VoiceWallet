package com.example.voicewallet.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.Analytics
import com.example.voicewallet.domain.AnalyticsPeriod
import com.example.voicewallet.domain.BudgetLevel
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.GoalRules
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.OpResult
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.abs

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

@Composable
private fun levelColor(level: BudgetLevel): Color = when (level) {
    BudgetLevel.OK -> MaterialTheme.colorScheme.primary
    BudgetLevel.WARN_80 -> MaterialTheme.colorScheme.tertiary
    BudgetLevel.WARN_90, BudgetLevel.OVER -> MaterialTheme.colorScheme.error
}

@Composable
private fun SectionTitle(text: String) = Text(text, style = MaterialTheme.typography.titleMedium)

@Composable
private fun AmountRow(label: String, minor: Long, currency: String, signed: Boolean = false, color: Color = Color.Unspecified) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyLarge)
        val sign = if (signed && minor > 0) "+" else ""
        Text("$sign${Money.format(minor)} $currency", style = MaterialTheme.typography.titleMedium, color = color)
    }
}

// ---------------------------------------------------------------- Аналитика

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AnalyticsPane(vm: MainViewModel, padding: PaddingValues) {
    val ui by vm.analytics.collectAsStateWithLifecycle()
    val period by vm.analyticsPeriod.collectAsStateWithLifecycle()
    val accountFilter by vm.analyticsAccount.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val currency = stringResource(R.string.currency_symbol)
    val cs = MaterialTheme.colorScheme
    val r = ui.current

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                AnalyticsPeriod.entries.forEach { p ->
                    FilterChip(
                        selected = period == p,
                        onClick = { vm.setAnalyticsPeriod(p) },
                        label = {
                            Text(
                                stringResource(
                                    when (p) {
                                        AnalyticsPeriod.THIS_MONTH -> R.string.an_p_month
                                        AnalyticsPeriod.LAST_MONTH -> R.string.an_p_last
                                        AnalyticsPeriod.LAST_3_MONTHS -> R.string.an_p_3m
                                        AnalyticsPeriod.THIS_YEAR -> R.string.an_p_year
                                        AnalyticsPeriod.ALL -> R.string.an_p_all
                                    }
                                )
                            )
                        },
                    )
                }
            }
        }
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = accountFilter == null,
                    onClick = { vm.setAnalyticsAccount(null) },
                    label = { Text(stringResource(R.string.an_all_accounts)) },
                )
                accounts.forEach { a ->
                    FilterChip(
                        selected = accountFilter == a.account.id,
                        onClick = { vm.setAnalyticsAccount(a.account.id) },
                        label = { Text(a.account.displayName()) },
                    )
                }
            }
        }
        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(cs.surfaceContainerLow, RoundedCornerShape(24.dp))
                    .padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                AmountRow(stringResource(R.string.an_income), r.incomeMinor, currency, color = cs.primary)
                AmountRow(stringResource(R.string.an_expense), r.expenseMinor, currency, color = cs.error)
                AmountRow(stringResource(R.string.an_difference), r.differenceMinor, currency, signed = true)
                val prev = ui.previous
                if (prev == null) {
                    Text(stringResource(R.string.an_no_prev), style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
                } else {
                    Text(stringResource(R.string.an_vs_prev_title), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    ComparisonRow(stringResource(R.string.an_income), r.incomeMinor, prev.incomeMinor, currency, goodWhenUp = true)
                    ComparisonRow(stringResource(R.string.an_expense), r.expenseMinor, prev.expenseMinor, currency, goodWhenUp = false)
                }
                if (r.adjustmentsMinor != 0L) {
                    AmountRow(stringResource(R.string.an_adjustments), r.adjustmentsMinor, currency, signed = true)
                }
                Text(
                    stringResource(R.string.an_transfers_note),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                )
            }
        }

        if (r.expenseByCategory.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.an_by_category)) }
            item {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    DonutChart(items = r.expenseByCategory, modifier = Modifier.size(200.dp)) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text(stringResource(R.string.an_expense), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                            Text(Money.format(r.expenseMinor), style = MaterialTheme.typography.titleLarge)
                            Text(currency, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
                        }
                    }
                }
            }
            items(r.expenseByCategory, key = { "c_" + it.categoryKey }) { CategoryRow(it, currency) }
        }

        if (r.byAccount.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.an_by_account)) }
            items(r.byAccount, key = { "a_" + it.accountId }) { row ->
                val acc = accounts.firstOrNull { it.account.id == row.accountId }
                val share = if (r.expenseMinor > 0) row.expenseMinor.toFloat() / r.expenseMinor else 0f
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(acc?.account?.displayName().orEmpty(), style = MaterialTheme.typography.bodyLarge)
                        Text("−${Money.format(row.expenseMinor)} $currency", color = cs.error)
                    }
                    LinearProgressIndicator(
                        progress = { share.coerceIn(0f, 1f) },
                        color = cs.error,
                        modifier = Modifier.fillMaxWidth().height(6.dp),
                    )
                    if (row.incomeMinor > 0) {
                        Text("+${Money.format(row.incomeMinor)} $currency", style = MaterialTheme.typography.bodySmall, color = cs.primary)
                    }
                }
            }
        }

        if (r.monthly.size > 1) {
            item { SectionTitle(stringResource(R.string.an_monthly)) }
            item { MonthlyBars(r.monthly, currency) }
        }

        if (r.largest.isNotEmpty()) {
            item { SectionTitle(stringResource(R.string.an_largest)) }
            items(r.largest, key = { "t_" + it.id }) { tx -> TransactionRow(tx, onClick = {}) }
        }
    }
}

@Composable
private fun MonthlyBars(points: List<com.example.voicewallet.domain.MonthPoint>, currency: String) = Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
    val cs = MaterialTheme.colorScheme
    val max = points.maxOf { maxOf(it.incomeMinor, it.expenseMinor) }.coerceAtLeast(1L)
    val locale = Locale.getDefault()
    Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).background(cs.primary, CircleShape))
        Text(stringResource(R.string.an_income), style = MaterialTheme.typography.labelMedium)
        Box(Modifier.size(10.dp).background(cs.error, CircleShape))
        Text(stringResource(R.string.an_expense), style = MaterialTheme.typography.labelMedium)
    }
    Text(
        stringResource(R.string.an_chart_max, Money.format(max), currency),
        style = MaterialTheme.typography.labelSmall,
        color = cs.onSurfaceVariant,
    )
    Row(
        Modifier
            .fillMaxWidth()
            .height(150.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        points.forEach { pt ->
            Column(Modifier.weight(1f).fillMaxHeight(), horizontalAlignment = Alignment.CenterHorizontally) {
                Row(
                    Modifier.weight(1f).fillMaxWidth(),
                    verticalAlignment = Alignment.Bottom,
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Box(
                        Modifier.weight(1f).fillMaxHeight((pt.incomeMinor.toFloat() / max).coerceIn(0.01f, 1f))
                            .background(cs.primary, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    )
                    Box(
                        Modifier.weight(1f).fillMaxHeight((pt.expenseMinor.toFloat() / max).coerceIn(0.01f, 1f))
                            .background(cs.error, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                    )
                }
                Text(
                    pt.month.month.getDisplayName(TextStyle.SHORT_STANDALONE, locale),
                    style = MaterialTheme.typography.labelSmall,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun ComparisonRow(label: String, current: Long, previous: Long, currency: String, goodWhenUp: Boolean) {
    val cs = MaterialTheme.colorScheme
    val change = Analytics.changePercent(current, previous)
    val good = change == null || change == 0 || (change > 0) == goodWhenUp
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text(label, style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(R.string.an_was, Money.format(previous), currency),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        Text(
            if (change == null) "—" else (if (change > 0) "+" else "") + "$change%",
            style = MaterialTheme.typography.titleMedium,
            color = if (good) cs.primary else cs.error,
        )
    }
}

// ---------------------------------------------------------------- Бюджеты

@Composable
fun BudgetsPane(vm: MainViewModel, padding: PaddingValues) {
    val items by vm.budgetItems.collectAsStateWithLifecycle()
    val currency = stringResource(R.string.currency_symbol)
    var dialogFor by remember { mutableStateOf<String?>(null) } // "" — новая; иначе id категории
    var showDialog by remember { mutableStateOf(false) }
    val cs = MaterialTheme.colorScheme

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item {
            Button(onClick = { dialogFor = ""; showDialog = true }) { Text(stringResource(R.string.add_budget)) }
        }
        if (items.isEmpty()) {
            item { Text(stringResource(R.string.budget_none), color = cs.onSurfaceVariant) }
        }
        items(items, key = { it.categoryId }) { item ->
            val st = item.status
            val category = LocalCategories.current.resolve(item.categoryId)
            val color = levelColor(st.level)
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(cs.surfaceContainerLow, RoundedCornerShape(20.dp))
                    .clickable { dialogFor = item.categoryId; showDialog = true }
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryIcon(category, size = 40.dp)
                    Column(Modifier.weight(1f).padding(start = 12.dp)) {
                        Text(category.title(), style = MaterialTheme.typography.titleMedium)
                        Text(
                            stringResource(R.string.budget_spent_of, "${Money.format(st.spentMinor)} $currency", "${Money.format(st.limitMinor)} $currency"),
                            style = MaterialTheme.typography.bodyMedium,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    Text("${st.percent}%", style = MaterialTheme.typography.titleMedium, color = color)
                }
                LinearProgressIndicator(
                    progress = { (st.percent / 100f).coerceIn(0f, 1f) },
                    color = color,
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                )
                Text(
                    if (st.leftMinor >= 0) stringResource(R.string.budget_left, "${Money.format(st.leftMinor)} $currency")
                    else stringResource(R.string.budget_over_by, "${Money.format(-st.leftMinor)} $currency"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = color,
                )
            }
        }
    }

    if (showDialog) {
        val existing = items.firstOrNull { it.categoryId == dialogFor }
        BudgetDialog(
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
private fun BudgetDialog(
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
    val limit = Money.toMinor(text)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.budgets_title)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                if (fixedCategoryId == null) {
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        choices.forEach { c ->
                            FilterChip(selected = categoryId == c.id, onClick = { categoryId = c.id }, label = { Text(c.title()) })
                        }
                    }
                } else {
                    Text(catalog.resolve(fixedCategoryId).title(), style = MaterialTheme.typography.titleMedium)
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' || it == ',' } },
                    label = { Text(stringResource(R.string.budget_limit)) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(planningError(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = categoryId != null && limit != null && limit > 0,
                onClick = {
                    vm.setBudget(categoryId!!, limit!!) { res ->
                        if (res is OpResult.Err) error = res.error else onDismiss()
                    }
                },
            ) { Text(stringResource(R.string.save)) }
        },
        dismissButton = {
            Row {
                if (hasBudget) {
                    TextButton(onClick = { vm.removeBudget(fixedCategoryId!!); onDismiss() }) {
                        Text(stringResource(R.string.remove))
                    }
                }
                TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) }
            }
        },
    )
}

// ---------------------------------------------------------------- Цели

@Composable
fun GoalsPane(vm: MainViewModel, padding: PaddingValues) {
    val goals by vm.goals.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val currency = stringResource(R.string.currency_symbol)
    val cs = MaterialTheme.colorScheme
    var showNew by remember { mutableStateOf(false) }
    var contribution by remember { mutableStateOf<Pair<GoalProgress, Boolean>?>(null) } // цель, возврат?

    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = padding.calculateBottomPadding() + 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item { Button(onClick = { showNew = true }) { Text(stringResource(R.string.goal_new)) } }
        item { Text(stringResource(R.string.goal_note), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant) }
        if (goals.isEmpty()) item { Text(stringResource(R.string.goal_none), color = cs.onSurfaceVariant) }
        items(goals, key = { it.goal.id }) { g ->
            val pct = GoalRules.percent(g.savedMinor, g.goal.targetMinor)
            val reached = GoalRules.isReached(g.savedMinor, g.goal.targetMinor)
            Column(
                Modifier
                    .fillMaxWidth()
                    .background(cs.surfaceContainerLow, RoundedCornerShape(20.dp))
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(g.goal.name, style = MaterialTheme.typography.titleMedium)
                    Text("$pct%", style = MaterialTheme.typography.titleMedium, color = if (reached) cs.primary else cs.onSurface)
                }
                LinearProgressIndicator(
                    progress = { (pct / 100f).coerceIn(0f, 1f) },
                    modifier = Modifier.fillMaxWidth().height(8.dp),
                )
                Text(
                    stringResource(R.string.goal_saved_of, "${Money.format(g.savedMinor)} $currency", "${Money.format(g.goal.targetMinor)} $currency"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = cs.onSurfaceVariant,
                )
                if (reached) Text(stringResource(R.string.goal_reached), color = cs.primary)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = { contribution = g to false }) { Text(stringResource(R.string.goal_topup)) }
                    OutlinedButton(onClick = { contribution = g to true }, enabled = g.savedMinor > 0) {
                        Text(stringResource(R.string.goal_takeback))
                    }
                }
            }
        }
    }

    if (showNew) NewGoalDialog(vm, onDismiss = { showNew = false })
    contribution?.let { (g, withdraw) ->
        ContributeDialog(vm, g, withdraw, accounts.filter { !it.account.isArchived }, onDismiss = { contribution = null })
    }
}

@Composable
private fun NewGoalDialog(vm: MainViewModel, onDismiss: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var target by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<FinanceError?>(null) }
    val minor = Money.toMinor(target)
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goal_new)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name, onValueChange = { name = it },
                    label = { Text(stringResource(R.string.goal_name)) }, singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                OutlinedTextField(
                    value = target,
                    onValueChange = { v -> target = v.filter { it.isDigit() || it == '.' || it == ',' } },
                    label = { Text(stringResource(R.string.goal_target)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(planningError(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = name.isNotBlank() && minor != null && minor > 0,
                onClick = { vm.createGoal(name, minor!!) { res -> if (res is OpResult.Err) error = res.error else onDismiss() } },
            ) { Text(stringResource(R.string.create)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ContributeDialog(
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
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(goal.goal.name) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.goal_account), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { a ->
                        FilterChip(
                            selected = accountId == a.account.id,
                            onClick = { accountId = a.account.id },
                            label = { Text(a.account.displayName()) },
                        )
                    }
                }
                OutlinedTextField(
                    value = text,
                    onValueChange = { v -> text = v.filter { it.isDigit() || it == '.' || it == ',' } },
                    label = { Text(stringResource(R.string.amount)) }, singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.fillMaxWidth(),
                )
                error?.let { Text(planningError(it), color = MaterialTheme.colorScheme.error) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = accountId != null && minor != null && minor > 0,
                onClick = {
                    val signed = if (withdraw) -minor!! else minor!!
                    vm.contributeToGoal(goal.goal.id, accountId!!, signed) { res ->
                        if (res is OpResult.Err) error = res.error else onDismiss()
                    }
                },
            ) { Text(stringResource(if (withdraw) R.string.goal_takeback else R.string.goal_topup)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}
