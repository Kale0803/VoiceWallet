package com.example.voicewallet.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.DatePreset
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.TxSort
import java.time.Instant
import java.time.ZoneId

/** Полная история операций: поиск, фильтры (тип, период, счёт, категория), сортировка. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(vm: MainViewModel, padding: PaddingValues) {
    val all by vm.transactions.collectAsStateWithLifecycle()
    val txs by vm.filteredTransactions.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val preset by vm.datePreset.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val catalog = LocalCategories.current
    val currency = stringResource(R.string.currency_symbol)

    val groups = remember(txs) {
        val zone = ZoneId.systemDefault()
        txs.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }.toList()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
    ) {
        item(key = "title") {
            Text(
                stringResource(R.string.history_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 12.dp),
            )
        }
        item(key = "search") {
            OutlinedTextField(
                value = filter.query,
                onValueChange = { q -> vm.updateFilter { it.copy(query = q) } },
                placeholder = { Text(stringResource(R.string.search_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (filter.query.isNotEmpty()) {
                        IconButton(onClick = { vm.updateFilter { it.copy(query = "") } }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.reset_filters))
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth(),
            )
        }
        item(key = "filters") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.padding(vertical = 8.dp),
            ) {
                item { SortChip(filter.sort) { s -> vm.updateFilter { it.copy(sort = s) } } }
                item {
                    FilterChip(
                        selected = filter.type == null,
                        onClick = { vm.updateFilter { it.copy(type = null) } },
                        label = { Text(stringResource(R.string.filter_all)) },
                    )
                }
                item {
                    FilterChip(
                        selected = filter.type == TxType.EXPENSE,
                        onClick = { vm.updateFilter { it.copy(type = if (it.type == TxType.EXPENSE) null else TxType.EXPENSE) } },
                        label = { Text(stringResource(R.string.expense)) },
                    )
                }
                item {
                    FilterChip(
                        selected = filter.type == TxType.INCOME,
                        onClick = { vm.updateFilter { it.copy(type = if (it.type == TxType.INCOME) null else TxType.INCOME) } },
                        label = { Text(stringResource(R.string.income)) },
                    )
                }
                items(DatePreset.entries.filter { it != DatePreset.ALL }) { p ->
                    FilterChip(
                        selected = preset == p,
                        onClick = { vm.setDatePreset(if (preset == p) DatePreset.ALL else p) },
                        label = { Text(stringResource(p.label())) },
                    )
                }
                items(accounts.filter { !it.account.isArchived }, key = { it.account.id }) { a ->
                    FilterChip(
                        selected = filter.accountId == a.account.id,
                        onClick = { vm.updateFilter { it.copy(accountId = if (it.accountId == a.account.id) null else a.account.id) } },
                        label = { Text(a.account.displayName()) },
                    )
                }
                item {
                    CategoryFilterChip(
                        selectedKey = filter.categoryKey,
                        onSelect = { key -> vm.updateFilter { it.copy(categoryKey = key) } },
                    )
                }
            }
        }

        if (filter.isActive) {
            item(key = "summary") {
                val income = txs.filter { it.type == TxType.INCOME }.sumOf { it.amountMinor }
                val expense = txs.filter { it.type == TxType.EXPENSE }.sumOf { it.amountMinor }
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        stringResource(R.string.found_count, txs.size) +
                            "  +${Money.format(income)}  −${Money.format(expense)} $currency",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = vm::clearFilter) { Text(stringResource(R.string.reset_filters)) }
                }
            }
        }

        if (all.isEmpty()) {
            item(key = "empty") { EmptyState(onExample = { vm.submitPhrase(it) }) }
        } else if (txs.isEmpty()) {
            item(key = "nothing") {
                Box(Modifier.fillMaxWidth().padding(top = 48.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(R.string.nothing_found),
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        } else {
            groups.forEach { (date, list) ->
                stickyHeader(key = "day-$date") { DayHeader(date, list) }
                items(list, key = { it.id }) { tx ->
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
}

private fun DatePreset.label(): Int = when (this) {
    DatePreset.ALL -> R.string.filter_all
    DatePreset.LAST_7_DAYS -> R.string.period_7d
    DatePreset.THIS_MONTH -> R.string.period_month
    DatePreset.LAST_MONTH -> R.string.period_last_month
}

@Composable
private fun SortChip(sort: TxSort, onSelect: (TxSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = sort != TxSort.NEWEST,
            onClick = { open = true },
            leadingIcon = { Icon(Icons.Rounded.SwapVert, contentDescription = null) },
            label = { Text(stringResource(sort.label())) },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            TxSort.entries.forEach { s ->
                DropdownMenuItem(
                    text = { Text(stringResource(s.label())) },
                    onClick = { onSelect(s); open = false },
                )
            }
        }
    }
}

private fun TxSort.label(): Int = when (this) {
    TxSort.NEWEST -> R.string.sort_newest
    TxSort.OLDEST -> R.string.sort_oldest
    TxSort.AMOUNT_DESC -> R.string.sort_amount_desc
    TxSort.AMOUNT_ASC -> R.string.sort_amount_asc
}

@Composable
private fun CategoryFilterChip(selectedKey: String?, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val catalog = LocalCategories.current
    Box {
        FilterChip(
            selected = selectedKey != null,
            onClick = { open = true },
            label = {
                Text(selectedKey?.let { catalog.resolve(it).title() } ?: stringResource(R.string.category))
            },
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text(stringResource(R.string.filter_all)) },
                onClick = { onSelect(null); open = false },
            )
            // В фильтре показываем и скрытые категории: по ним могут быть старые операции.
            catalog.all.sortedWith(compareBy({ it.type }, { it.sortOrder })).forEach { cat ->
                DropdownMenuItem(
                    text = { Text(cat.title()) },
                    leadingIcon = { CategoryIcon(cat, size = 28.dp) },
                    onClick = { onSelect(cat.id); open = false },
                )
            }
        }
    }
}
