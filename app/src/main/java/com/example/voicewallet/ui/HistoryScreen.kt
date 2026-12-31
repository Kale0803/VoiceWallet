package com.example.voicewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SearchOff
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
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
@Composable
fun HistoryScreen(vm: MainViewModel, padding: PaddingValues) {
    val all by vm.transactions.collectAsStateWithLifecycle()
    val txs by vm.filteredTransactions.collectAsStateWithLifecycle()
    val filter by vm.filter.collectAsStateWithLifecycle()
    val preset by vm.datePreset.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val ready by vm.ready.collectAsStateWithLifecycle()
    val currency = stringResource(R.string.currency_symbol)

    val groups = remember(txs) {
        val zone = ZoneId.systemDefault()
        txs.groupBy { Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }.toList()
    }
    val side = Modifier.padding(horizontal = 16.dp)

    val hints = homeHints()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "title") {
            ScreenHeader(
                stringResource(R.string.history_title),
                modifier = Modifier.padding(horizontal = 20.dp),
            )
        }
        item(key = "search") {
            TextField(
                value = filter.query,
                onValueChange = { q -> vm.updateFilter { it.copy(query = q) } },
                placeholder = { Text(stringResource(R.string.search_hint), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    if (filter.query.isNotEmpty()) {
                        IconButton(onClick = { vm.updateFilter { it.copy(query = "") } }) {
                            Icon(Icons.Rounded.Close, contentDescription = stringResource(R.string.reset_filters))
                        }
                    }
                },
                singleLine = true,
                shape = CircleShape,
                colors = appFieldColors().copy(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                ),
                modifier = side.fillMaxWidth().appCard(CircleShape),
            )
        }
        item(key = "filters") {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = PaddingValues(horizontal = 16.dp),
            ) {
                item { SortPill(filter.sort) { s -> vm.updateFilter { it.copy(sort = s) } } }
                item {
                    Pill(
                        stringResource(R.string.filter_all),
                        selected = filter.type == null,
                        onClick = { vm.updateFilter { it.copy(type = null) } },
                    )
                }
                item {
                    Pill(
                        stringResource(R.string.expense),
                        selected = filter.type == TxType.EXPENSE,
                        onClick = { vm.updateFilter { it.copy(type = if (it.type == TxType.EXPENSE) null else TxType.EXPENSE) } },
                    )
                }
                item {
                    Pill(
                        stringResource(R.string.income),
                        selected = filter.type == TxType.INCOME,
                        onClick = { vm.updateFilter { it.copy(type = if (it.type == TxType.INCOME) null else TxType.INCOME) } },
                    )
                }
                items(DatePreset.entries.filter { it != DatePreset.ALL }) { p ->
                    Pill(
                        stringResource(p.label()),
                        selected = preset == p,
                        onClick = { vm.setDatePreset(if (preset == p) DatePreset.ALL else p) },
                    )
                }
                items(accounts.filter { !it.account.isArchived }, key = { it.account.id }) { a ->
                    Pill(
                        a.account.displayName(),
                        selected = filter.accountId == a.account.id,
                        onClick = { vm.updateFilter { it.copy(accountId = if (it.accountId == a.account.id) null else a.account.id) } },
                    )
                }
                item {
                    CategoryFilterPill(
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
                AppCard(modifier = side.fillMaxWidth(), contentPadding = PaddingValues(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.found_count, txs.size),
                            style = MaterialTheme.typography.titleSmall,
                            modifier = Modifier.weight(1f),
                        )
                        TextButton(onClick = vm::clearFilter) { Text(stringResource(R.string.reset_filters)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text("+${Money.format(income)} $currency", style = MaterialTheme.typography.titleMedium, color = appColors.income)
                        Text("−${Money.format(expense)} $currency", style = MaterialTheme.typography.titleMedium, color = appColors.expense)
                    }
                }
            }
        }

        if (!ready && all.isEmpty()) {
            item(key = "skeleton") { Box(side) { SkeletonList(6) } }
        } else if (all.isEmpty()) {
            item(key = "empty") { Box(side) { EmptyState(hints, onExample = { vm.submitPhrase(it) }, onAdd = { vm.newManualDraft(TxType.EXPENSE) }) } }
        } else if (txs.isEmpty()) {
            item(key = "nothing") {
                EmptyBlock(
                    icon = Icons.Rounded.SearchOff,
                    title = stringResource(R.string.nothing_found),
                    actionLabel = if (filter.isActive) stringResource(R.string.reset_filters) else null,
                    onAction = vm::clearFilter,
                )
            }
        } else {
            groups.forEach { (date, list) ->
                item(key = "day-$date") {
                    DayCard(
                        date, list,
                        onClick = { vm.edit(it) },
                        onDelete = { vm.delete(it) },
                        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp),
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
private fun SortPill(sort: TxSort, onSelect: (TxSort) -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Pill(
            stringResource(sort.label()),
            selected = sort != TxSort.NEWEST,
            onClick = { open = true },
            leading = { Icon(Icons.Rounded.SwapVert, contentDescription = null, modifier = Modifier.size(18.dp)) },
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
private fun CategoryFilterPill(selectedKey: String?, onSelect: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val catalog = LocalCategories.current
    Box {
        Pill(
            selectedKey?.let { catalog.resolve(it).title() } ?: stringResource(R.string.category),
            selected = selectedKey != null,
            onClick = { open = true },
            leading = { Icon(Icons.Rounded.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp)) },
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
