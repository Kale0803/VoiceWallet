package com.example.voicewallet.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.AccountType
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.MonthStats
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.StatsCalculator
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    vm: MainViewModel,
    padding: PaddingValues,
    onOpenHistory: () -> Unit,
    onOpenAccounts: () -> Unit,
    onTransfer: () -> Unit,
) {
    val txs by vm.transactions.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val total by vm.totalBalance.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()

    val active = accounts.filter { !it.account.isArchived }
    val cash = active.filter { it.account.type == AccountType.CASH }.sumOf { it.balanceMinor }
    val banks = active.filter { it.account.type != AccountType.CASH }.sumOf { it.balanceMinor }
    val recent = remember(txs) { txs.take(5) }
    val monthStats = remember(txs) { StatsCalculator.forMonth(txs, TxType.EXPENSE, YearMonth.now()) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 120.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") {
            Text(
                stringResource(R.string.home_title),
                style = MaterialTheme.typography.headlineMedium,
            )
        }

        item(key = "balance") {
            BalanceCard(total, cash, banks, summary.income, summary.expense)
        }

        item(key = "accounts") {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(active, key = { it.account.id }) { item ->
                    AccountChip(item, onClick = onOpenAccounts)
                }
            }
        }

        item(key = "quick") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                QuickAction(Icons.Rounded.Remove, stringResource(R.string.expense), Modifier.weight(1f)) {
                    vm.newManualDraft(TxType.EXPENSE)
                }
                QuickAction(Icons.Rounded.Add, stringResource(R.string.income), Modifier.weight(1f)) {
                    vm.newManualDraft(TxType.INCOME)
                }
                QuickAction(
                    Icons.Rounded.SwapHoriz,
                    stringResource(R.string.transfer),
                    Modifier.weight(1f),
                    enabled = active.size >= 2,
                    onClick = onTransfer,
                )
            }
        }

        if (monthStats.items.isNotEmpty()) {
            item(key = "stats") { QuickStats(monthStats, expense = summary.expense) }
        }

        item(key = "recent-title") {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.recent_ops), style = MaterialTheme.typography.titleLarge)
                if (txs.isNotEmpty()) {
                    TextButton(onClick = onOpenHistory) { Text(stringResource(R.string.see_all)) }
                }
            }
        }

        if (txs.isEmpty()) {
            item(key = "empty") { EmptyState(onExample = { vm.submitPhrase(it) }) }
        } else {
            items(recent, key = { it.id }) { tx ->
                SwipeRow(
                    tx = tx,
                    onClick = { vm.edit(tx) },
                    onDelete = { vm.delete(tx) },
                    modifier = Modifier.animateItem(),
                )
            }
        }
    }
}

@Composable
private fun BalanceCard(total: Long, cash: Long, banks: Long, income: Long, expense: Long) {
    val currency = stringResource(R.string.currency_symbol)
    val locale = Locale.getDefault()
    val monthName = remember {
        YearMonth.now().atDay(1)
            .format(DateTimeFormatter.ofPattern("LLLL", locale))
            .replaceFirstChar { it.titlecase(locale) }
    }

    Box(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(28.dp))
            .background(Brush.linearGradient(listOf(Color(0xFF10B981), Color(0xFF047857))))
            .padding(24.dp),
    ) {
        Column {
            Text(
                stringResource(R.string.total_balance),
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(6.dp))
            AnimatedMoney(
                minor = total,
                style = MaterialTheme.typography.displaySmall,
                color = Color.White,
                suffix = " $currency",
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${stringResource(R.string.cash_label)} ${Money.format(cash)} · " +
                    "${stringResource(R.string.banks_label)} ${Money.format(banks)}",
                style = MaterialTheme.typography.bodyMedium,
                color = Color.White.copy(alpha = 0.85f),
            )
            Spacer(Modifier.height(20.dp))
            Text(
                monthName,
                style = MaterialTheme.typography.labelLarge,
                color = Color.White.copy(alpha = 0.8f),
            )
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatPill(
                    icon = { Icon(Icons.Rounded.ArrowDownward, null, tint = Color.White, modifier = Modifier.size(16.dp)) },
                    label = stringResource(R.string.income),
                    value = "+${Money.format(income)}",
                    modifier = Modifier.weight(1f),
                )
                StatPill(
                    icon = { Icon(Icons.Rounded.ArrowUpward, null, tint = Color.White, modifier = Modifier.size(16.dp)) },
                    label = stringResource(R.string.expense),
                    value = "−${Money.format(expense)}",
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AccountChip(item: AccountBalance, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(
        Modifier
            .clip(RoundedCornerShape(18.dp))
            .background(cs.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
    ) {
        Text(item.account.displayName(), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
        Text(Money.format(item.balanceMinor), style = MaterialTheme.typography.titleMedium)
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 14.dp),
        modifier = modifier,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null)
            Spacer(Modifier.height(4.dp))
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
private fun QuickStats(stats: MonthStats, expense: Long) {
    val cs = MaterialTheme.colorScheme
    val currency = stringResource(R.string.currency_symbol)
    val top = stats.items.first()
    val perDay = expense / LocalDate.now().dayOfMonth.coerceAtLeast(1)
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(cs.surfaceContainerLow)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.top_category), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Text(LocalCategories.current.resolve(top.categoryKey).title(), style = MaterialTheme.typography.titleMedium)
            Text(Money.format(top.amountMinor) + " $currency", style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        }
        Column(Modifier.weight(1f)) {
            Text(stringResource(R.string.spent_per_day), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            Text(Money.format(perDay) + " $currency", style = MaterialTheme.typography.titleMedium)
        }
    }
}

@Composable
private fun StatPill(
    icon: @Composable () -> Unit,
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Color.White.copy(alpha = 0.16f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(30.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.2f)),
            contentAlignment = Alignment.Center,
        ) { icon() }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(label, style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.8f))
            Text(
                value,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
internal fun dayLabel(date: LocalDate): String {
    val today = LocalDate.now()
    val todayLabel = stringResource(R.string.today)
    val yesterdayLabel = stringResource(R.string.yesterday)
    return when (date) {
        today -> todayLabel
        today.minusDays(1) -> yesterdayLabel
        else -> remember(date) {
            val pattern = if (date.year == today.year) "d MMMM" else "d MMMM yyyy"
            DateTimeFormatter.ofPattern(pattern, Locale.getDefault()).format(date)
        }
    }
}

@Composable
internal fun DayHeader(date: LocalDate, list: List<TransactionEntity>) {
    val net = list.sumOf { if (it.type == TxType.INCOME) it.amountMinor else -it.amountMinor }
    Row(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .padding(top = 20.dp, bottom = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(
            dayLabel(date),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Text(
            (if (net >= 0) "+" else "−") + Money.format(kotlin.math.abs(net)),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeRow(
    tx: TransactionEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val state = rememberSwipeToDismissBoxState(
        confirmValueChange = { value ->
            if (value == SwipeToDismissBoxValue.EndToStart) {
                onDelete()
                true
            } else {
                false
            }
        },
    )
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(20.dp))
                    .background(MaterialTheme.colorScheme.errorContainer)
                    .padding(end = 24.dp),
                contentAlignment = Alignment.CenterEnd,
            ) {
                Icon(
                    Icons.Rounded.Delete,
                    contentDescription = stringResource(R.string.delete),
                    tint = MaterialTheme.colorScheme.onErrorContainer,
                )
            }
        },
    ) {
        TransactionRow(tx, onClick)
    }
}

@Composable
internal fun TransactionRow(tx: TransactionEntity, onClick: () -> Unit) {
    val currency = stringResource(R.string.currency_symbol)
    val isIncome = tx.type == TxType.INCOME
    val category = LocalCategories.current.resolve(tx.categoryKey)
    val categoryName = category.title()

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(MaterialTheme.colorScheme.background)
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(category)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                tx.note.ifBlank { categoryName },
                style = MaterialTheme.typography.titleMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                categoryName,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            (if (isIncome) "+" else "−") + Money.format(tx.amountMinor) + " $currency",
            style = MaterialTheme.typography.titleMedium,
            color = if (isIncome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
internal fun EmptyState(onExample: (String) -> Unit) {
    val examples = listOf(
        stringResource(R.string.ex_coffee),
        stringResource(R.string.ex_taxi),
        stringResource(R.string.ex_salary),
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 48.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .size(80.dp)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                Icons.Rounded.Mic,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(36.dp),
            )
        }
        Spacer(Modifier.height(20.dp))
        Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(8.dp))
        Text(
            stringResource(R.string.empty_subtitle),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(16.dp))
        examples.forEach { example ->
            SuggestionChip(
                onClick = { onExample(example) },
                label = { Text("«$example»", fontWeight = FontWeight.Medium) },
                modifier = Modifier.padding(vertical = 2.dp),
            )
        }
    }
}
