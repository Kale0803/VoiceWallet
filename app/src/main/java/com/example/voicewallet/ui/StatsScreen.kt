package com.example.voicewallet.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import androidx.compose.foundation.clickable
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.CategoryTotal
import com.example.voicewallet.domain.Money
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

/** Вкладка «Статистика»: обзор месяца, аналитика, бюджеты и цели. */
@Composable
fun StatsScreen(vm: MainViewModel, padding: PaddingValues) {
    var section by rememberSaveable { mutableIntStateOf(0) }
    val titles = listOf(R.string.overview_title, R.string.analytics_title, R.string.budgets_title, R.string.goals_title)
    Column(Modifier.fillMaxSize()) {
        Text(
            stringResource(R.string.stats_title),
            style = MaterialTheme.typography.headlineMedium,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = padding.calculateTopPadding() + 8.dp),
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(4.dp),
        ) {
            titles.forEachIndexed { i, t ->
                val selected = section == i
                Box(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (selected) MaterialTheme.colorScheme.primary else Color.Transparent)
                        .clickable { section = i }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(t),
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
        val inner = PaddingValues(top = 0.dp, bottom = padding.calculateBottomPadding())
        Box(Modifier.weight(1f)) {
            when (section) {
                0 -> StatsOverview(vm, inner)
                1 -> AnalyticsPane(vm, inner)
                2 -> BudgetsPane(vm, inner)
                else -> GoalsPane(vm, inner)
            }
        }
    }
}

@Composable
private fun StatsOverview(vm: MainViewModel, padding: PaddingValues) {
    val stats by vm.stats.collectAsStateWithLifecycle()
    val month by vm.statsMonth.collectAsStateWithLifecycle()
    val type by vm.statsType.collectAsStateWithLifecycle()
    val currency = stringResource(R.string.currency_symbol)

    val canGoNext = month.isBefore(YearMonth.now())
    val locale = Locale.getDefault()
    val monthLabel = remember(month) {
        month.atDay(1)
            .format(DateTimeFormatter.ofPattern("LLLL yyyy", locale))
            .replaceFirstChar { it.titlecase(locale) }
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { vm.shiftStatsMonth(-1) }) {
                    Icon(Icons.Rounded.ChevronLeft, contentDescription = null)
                }
                Text(monthLabel, style = MaterialTheme.typography.titleMedium)
                IconButton(onClick = { vm.shiftStatsMonth(1) }, enabled = canGoNext) {
                    Icon(Icons.Rounded.ChevronRight, contentDescription = null)
                }
            }
        }

        item { TypeToggle(type, vm::setStatsType) }

        item {
            Column(
                Modifier
                    .fillMaxWidth()
                    .appCard(RoundedCornerShape(24.dp))
                    .padding(20.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                DonutChart(
                    items = stats.items,
                    modifier = Modifier.size(220.dp),
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            stringResource(if (type == TxType.EXPENSE) R.string.expense else R.string.income),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        AnimatedMoney(
                            minor = stats.total,
                            style = MaterialTheme.typography.headlineMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            currency,
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }

                if (stats.items.isNotEmpty()) {
                    Spacer(Modifier.height(16.dp))
                    CategoryLegend(stats.items.take(6))
                }

                if (stats.total > 0) {
                    val today = LocalDate.now()
                    val days = if (month == YearMonth.from(today)) today.dayOfMonth else month.lengthOfMonth()
                    Spacer(Modifier.height(16.dp))
                    Text(
                        "${stringResource(R.string.avg_per_day)}: ${Money.format(stats.total / days)} $currency",
                        style = MaterialTheme.typography.bodyLarge,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }

        if (stats.items.isEmpty()) {
            item {
                Text(
                    stringResource(R.string.no_data),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 16.dp),
                )
            }
        } else {
            items(stats.items, key = { it.categoryKey }) { item ->
                Box(Modifier.fillMaxWidth().appCard(RoundedCornerShape(16.dp)).padding(12.dp)) { CategoryRow(item, currency) }
            }
        }
    }
}

/** Легенда диаграммы: цвет, название и доля крупнейших категорий. */
@OptIn(androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
internal fun CategoryLegend(items: List<CategoryTotal>) {
    val catalog = LocalCategories.current
    androidx.compose.foundation.layout.FlowRow(
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        items.forEach { item ->
            val category = catalog.resolve(item.categoryKey)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(10.dp).clip(CircleShape).background(category.style().color))
                Spacer(Modifier.width(6.dp))
                Text(
                    "${category.title()} ${(item.share * 100).roundToInt()}%",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
internal fun CategoryRow(item: CategoryTotal, currency: String) {
    val category = LocalCategories.current.resolve(item.categoryKey)
    val color = category.style().color
    Row(
        Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(category, size = 44.dp)
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Row(
                Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(category.title(), style = MaterialTheme.typography.titleMedium)
                Text(
                    "${Money.format(item.amountMinor)} $currency",
                    style = MaterialTheme.typography.titleMedium,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier
                        .weight(1f)
                        .height(6.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    Box(
                        Modifier
                            .fillMaxHeight()
                            .fillMaxWidth(item.share.coerceIn(0.02f, 1f))
                            .clip(CircleShape)
                            .background(color),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    "${(item.share * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
internal fun DonutChart(
    items: List<CategoryTotal>,
    modifier: Modifier = Modifier,
    center: @Composable () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(items) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(800))
    }
    val track = MaterialTheme.colorScheme.surfaceVariant
    val catalog = LocalCategories.current
    val colors = items.map { catalog.resolve(it.categoryKey).style().color }

    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val strokeWidth = 26.dp.toPx()
            val diameter = min(size.width, size.height) - strokeWidth
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            drawArc(
                color = track,
                startAngle = 0f,
                sweepAngle = 360f,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(strokeWidth),
            )

            val gap = if (items.size > 1) 3f else 0f
            var start = -90f
            items.forEachIndexed { index, item ->
                val full = 360f * item.share * progress.value
                val sweep = (full - gap).coerceAtLeast(0f)
                if (sweep > 0f) {
                    drawArc(
                        color = colors[index],
                        startAngle = start + gap / 2f,
                        sweepAngle = sweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(strokeWidth),
                    )
                }
                start += full
            }
        }
        center()
    }
}
