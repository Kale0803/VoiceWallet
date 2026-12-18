package com.example.voicewallet.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import java.time.Instant
import java.time.ZoneId

/** Полная история операций, сгруппированная по дням. Поиск и фильтры — этап 4. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HistoryScreen(vm: MainViewModel, padding: PaddingValues) {
    val txs by vm.transactions.collectAsStateWithLifecycle()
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
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        if (txs.isEmpty()) {
            item(key = "empty") { EmptyState(onExample = { vm.submitPhrase(it) }) }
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
