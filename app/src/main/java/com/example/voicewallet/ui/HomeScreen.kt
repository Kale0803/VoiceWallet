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
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.ui.draw.alpha
import androidx.compose.material.icons.rounded.AccountBalanceWallet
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

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 120.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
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
                QuickAction(Icons.Rounded.Remove, stringResource(R.string.action_expense), MaterialTheme.colorScheme.error, Modifier.weight(1f)) {
                    vm.newManualDraft(TxType.EXPENSE)
                }
                QuickAction(Icons.Rounded.Add, stringResource(R.string.action_income), MaterialTheme.colorScheme.primary, Modifier.weight(1f)) {
                    vm.newManualDraft(TxType.INCOME)
                }
                QuickAction(
                    Icons.Rounded.SwapHoriz,
                    stringResource(R.string.transfer),
                    MaterialTheme.colorScheme.onSurfaceVariant,
                    Modifier.weight(1f),
                    enabled = active.size >= 2,
                    onClick = onTransfer,
                )
            }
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
            item(key = "recent") {
                DayCard(null, recent, onClick = { vm.edit(it) }, onDelete = { vm.delete(it) })
            }
        }
    }
}

@Composable
private fun BalanceCard(total: Long, cash: Long, banks: Long, income: Long, expense: Long) {
    val currency = stringResource(R.string.currency_symbol)
    val cs = MaterialTheme.colorScheme
    Box(
        Modifier
            .fillMaxWidth()
            .appCard(RoundedCornerShape(24.dp))
            .background(
                androidx.compose.ui.graphics.Brush.linearGradient(
                    listOf(Color.Transparent, cs.primary.copy(alpha = 0.10f)),
                    start = androidx.compose.ui.geometry.Offset(0f, Float.POSITIVE_INFINITY),
                    end = androidx.compose.ui.geometry.Offset(Float.POSITIVE_INFINITY, 0f),
                ),
                RoundedCornerShape(24.dp),
            )
            .padding(20.dp),
    ) {
        Column {
            Text(
                stringResource(R.string.total_balance),
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(6.dp))
            AnimatedMoney(
                minor = total,
                style = MaterialTheme.typography.displaySmall,
                color = cs.onSurface,
                suffix = " $currency",
            )
            Spacer(Modifier.height(6.dp))
            Text(
                "${stringResource(R.string.cash_label)} ${Money.format(cash)} · " +
                    "${stringResource(R.string.banks_label)} ${Money.format(banks)}",
                style = MaterialTheme.typography.bodyMedium,
                color = cs.onSurfaceVariant,
            )
            Spacer(Modifier.height(16.dp))
            HorizontalDivider(color = cs.outlineVariant)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                StatPill(
                    icon = { Icon(Icons.Rounded.ArrowDownward, null, tint = cs.primary, modifier = Modifier.size(18.dp)) },
                    label = stringResource(R.string.income),
                    value = "+${Money.format(income)}",
                    accent = cs.primary,
                    modifier = Modifier.weight(1f),
                )
                StatPill(
                    icon = { Icon(Icons.Rounded.ArrowUpward, null, tint = cs.error, modifier = Modifier.size(18.dp)) },
                    label = stringResource(R.string.expense),
                    value = "−${Money.format(expense)}",
                    accent = cs.error,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

@Composable
private fun AccountChip(item: AccountBalance, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val name = item.account.displayName()
    Row(
        Modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .appCard(RoundedCornerShape(16.dp))
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.size(32.dp).clip(CircleShape).background(cs.surfaceContainerHigh),
            contentAlignment = Alignment.Center,
        ) {
            if (item.account.type == AccountType.CASH) {
                Icon(Icons.Rounded.AccountBalanceWallet, null, tint = cs.onSurfaceVariant, modifier = Modifier.size(16.dp))
            } else {
                Text(name.take(1).uppercase(), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(10.dp))
        Column {
            Text(name, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant, maxLines = 1)
            Text(Money.format(item.balanceMinor), style = MaterialTheme.typography.titleSmall, maxLines = 1)
        }
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .clip(RoundedCornerShape(16.dp))
            .appCard(RoundedCornerShape(16.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 12.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(22.dp).clip(CircleShape).background(tint), contentAlignment = Alignment.Center) {
            Icon(icon, null, tint = if (tint == Color.Unspecified) cs.onSurface else cs.background, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.labelLarge, color = cs.onSurface, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun StatPill(
    icon: @Composable () -> Unit,
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                icon()
                Spacer(Modifier.width(6.dp))
            Text(
                value,
                style = MaterialTheme.typography.titleLarge,
                color = accent,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            }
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

/** Карточка-контейнер с операциями за один день (заголовок «Сегодня», «Вчера» или дата) либо без заголовка. */
@Composable
internal fun DayCard(
    date: LocalDate?,
    list: List<TransactionEntity>,
    onClick: (TransactionEntity) -> Unit,
    onDelete: (TransactionEntity) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val currency = stringResource(R.string.currency_symbol)
    Column(
        Modifier
            .fillMaxWidth()
            .appCard(RoundedCornerShape(20.dp))
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        if (date != null) {
            val net = list.sumOf { if (it.type == TxType.INCOME) it.amountMinor else -it.amountMinor }
            Row(
                Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(dayLabel(date), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                Text(
                    (if (net >= 0) "+" else "−") + Money.format(kotlin.math.abs(net)) + " $currency",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (net >= 0) cs.primary else cs.error,
                )
            }
        }
        list.forEachIndexed { i, tx ->
            if (i > 0 || date != null) HorizontalDivider(color = cs.outlineVariant)
            SwipeRow(tx = tx, onClick = { onClick(tx) }, onDelete = { onDelete(tx) }, showTime = date != null)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun SwipeRow(
    tx: TransactionEntity,
    onClick: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
    showTime: Boolean = false,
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
            // Красный фон с корзиной рисуем только во время смахивания, иначе он просвечивает из-под строки.
            if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) Box(
                Modifier
                    .fillMaxSize()
                    .clip(RoundedCornerShape(12.dp))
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
        TransactionRow(tx, onClick, showTime)
    }
}

@Composable
internal fun TransactionRow(tx: TransactionEntity, onClick: () -> Unit, showTime: Boolean = false) {
    val currency = stringResource(R.string.currency_symbol)
    val isIncome = tx.type == TxType.INCOME
    val category = LocalCategories.current.resolve(tx.categoryKey)
    val categoryName = category.title()

    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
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
            val accountName = LocalAccountNames.current[tx.accountId]
            val time = if (showTime) {
                java.time.Instant.ofEpochMilli(tx.timestamp).atZone(ZoneId.systemDefault())
                    .format(DateTimeFormatter.ofPattern("HH:mm"))
            } else null
            Text(
                listOfNotNull(categoryName, accountName, time).joinToString(" · "),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            (if (isIncome) "+" else "−") + Money.format(tx.amountMinor) + " $currency",
            style = MaterialTheme.typography.titleMedium,
            color = if (isIncome) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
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
            .padding(top = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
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
