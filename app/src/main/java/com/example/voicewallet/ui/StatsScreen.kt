package com.example.voicewallet.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.PieChart
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.CategoryTotal
import com.example.voicewallet.domain.Money
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

/** Вкладка «Статистика»: обзор месяца, аналитика, бюджеты и цели. */
@Composable
fun StatsScreen(vm: MainViewModel, padding: PaddingValues, section: Int, onSection: (Int) -> Unit) {
    val titles = listOf(R.string.overview_title, R.string.analytics_title, R.string.budgets_title, R.string.goals_title, R.string.plans_title)
    Column(Modifier.fillMaxSize().padding(top = padding.calculateTopPadding() + 8.dp)) {
        ScreenHeader(stringResource(R.string.tab_stats), modifier = Modifier.padding(horizontal = 20.dp))
        SegmentedControl(
            labels = titles.map { stringResource(it) },
            selected = section,
            onSelect = onSection,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
        val inner = PaddingValues(top = 0.dp, bottom = padding.calculateBottomPadding())
        Crossfade(section, modifier = Modifier.weight(1f), label = "statsSection") { current ->
            when (current) {
                0 -> StatsOverview(vm, inner)
                1 -> AnalyticsPane(vm, inner, onOpenPayments = { vm.setPlansPage(1); onSection(4) })
                2 -> BudgetsPane(vm, inner)
                3 -> GoalsPane(vm, inner)
                else -> PlansPane(vm, inner)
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
            top = padding.calculateTopPadding() + 4.dp,
            bottom = padding.calculateBottomPadding() + 24.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                MonthArrow(back = true, enabled = true) { vm.shiftStatsMonth(-1) }
                AnimatedContent(monthLabel, modifier = Modifier.weight(1f), label = "month") { label ->
                    Text(
                        label,
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.fillMaxWidth(),
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
                MonthArrow(back = false, enabled = canGoNext) { vm.shiftStatsMonth(1) }
            }
        }

        item { TypeToggle(type, vm::setStatsType) }

        // Пустая диаграмма с нулём ничего не сообщает: вместо неё объяснение и действие.
        if (stats.items.isEmpty()) {
            item {
                AppCard(Modifier.fillMaxWidth()) {
                    EmptyBlock(
                        icon = Icons.Rounded.PieChart,
                        title = stringResource(R.string.no_data),
                        // Новая операция получает сегодняшнюю дату, поэтому в прошлых месяцах кнопки нет.
                        actionLabel = if (canGoNext) null else stringResource(R.string.add_manually),
                        onAction = { vm.newManualDraft(type) },
                    )
                }
            }
        } else {
            item {
                CategoryBreakdown(
                    items = stats.items,
                    total = stats.total,
                    totalLabel = stringResource(if (type == TxType.EXPENSE) R.string.expense else R.string.income),
                    currency = currency,
                ) {
                    if (stats.total > 0) {
                        val today = LocalDate.now()
                        val days = if (month == YearMonth.from(today)) today.dayOfMonth else month.lengthOfMonth()
                        Spacer(Modifier.height(14.dp))
                        Text(
                            "${stringResource(R.string.avg_per_day)}: ${Money.format(stats.total / days)} $currency",
                            style = MaterialTheme.typography.labelLarge,
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MonthArrow(back: Boolean, enabled: Boolean, onClick: () -> Unit) {
    FilledTonalIconButton(
        onClick = onClick,
        enabled = enabled,
        colors = IconButtonDefaults.filledTonalIconButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ),
    ) {
        Icon(if (back) Icons.Rounded.ChevronLeft else Icons.Rounded.ChevronRight, contentDescription = null)
    }
}

/**
 * Кольцевая диаграмма со списком категорий под ней. Список служит легендой;
 * нажатие на строку или сектор выделяет категорию и показывает её сумму в центре.
 */
@Composable
internal fun CategoryBreakdown(
    items: List<CategoryTotal>,
    total: Long,
    totalLabel: String,
    currency: String,
    modifier: Modifier = Modifier,
    showChart: Boolean = true,
    /** Подпись под категорией (например, изменение к прошлому периоду). */
    note: (@Composable (CategoryTotal) -> String?)? = null,
    footer: @Composable () -> Unit = {},
) {
    var selected by remember(items) { mutableStateOf<String?>(null) }
    val picked = items.firstOrNull { it.categoryKey == selected }
    val catalog = LocalCategories.current
    val cs = MaterialTheme.colorScheme
    val toggle: (String) -> Unit = { key -> selected = if (selected == key) null else key }

    Column(
        modifier.fillMaxWidth().appCard(CardShape).clip(CardShape).animateContentSize().padding(top = if (showChart) 20.dp else 4.dp, bottom = if (showChart) 12.dp else 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (showChart) DonutChart(items = items, modifier = Modifier.size(192.dp), selectedKey = selected, onSelect = toggle) {
            Column(Modifier.padding(horizontal = 36.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    picked?.let { catalog.resolve(it.categoryKey).title() } ?: totalLabel,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                AnimatedMoney(
                    minor = picked?.amountMinor ?: total,
                    style = MaterialTheme.typography.headlineMedium,
                    color = cs.onSurface,
                )
                Text(
                    picked?.let { "${(it.share * 100).roundToInt()}%" } ?: currency,
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        footer()
        if (items.isNotEmpty()) {
            if (showChart) Spacer(Modifier.height(12.dp))
            items.forEach { item ->
                CategoryRow(item, currency, item.categoryKey == selected, note?.invoke(item)) { toggle(item.categoryKey) }
            }
        }
    }
}

@Composable
private fun CategoryRow(item: CategoryTotal, currency: String, selected: Boolean, note: String?, onClick: () -> Unit) {
    val category = LocalCategories.current.resolve(item.categoryKey)
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .background(if (selected) cs.surfaceContainer else androidx.compose.ui.graphics.Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(category, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    category.title(),
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.width(8.dp))
                Text("${Money.format(item.amountMinor)} $currency", style = MaterialTheme.typography.titleSmall)
            }
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                ProgressBar(item.share, category.style().color, Modifier.weight(1f), height = 5.dp)
                Spacer(Modifier.width(10.dp))
                Text(
                    "${(item.share * 100).roundToInt()}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.onSurfaceVariant,
                    modifier = Modifier.width(34.dp),
                    textAlign = androidx.compose.ui.text.style.TextAlign.End,
                )
            }
            if (note != null) {
                Spacer(Modifier.height(4.dp))
                Text(note, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun DonutChart(
    items: List<CategoryTotal>,
    modifier: Modifier = Modifier,
    selectedKey: String?,
    onSelect: (String) -> Unit,
    center: @Composable () -> Unit,
) {
    val progress = remember { Animatable(0f) }
    LaunchedEffect(items) {
        progress.snapTo(0f)
        progress.animateTo(1f, tween(800))
    }
    val track = MaterialTheme.colorScheme.surfaceContainerHigh
    val catalog = LocalCategories.current
    val colors = items.map { catalog.resolve(it.categoryKey).style().color }
    val select by rememberUpdatedState(onSelect)

    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier.fillMaxSize().pointerInput(items) {
                detectTapGestures { tap ->
                    val dx = tap.x - size.width / 2f
                    val dy = tap.y - size.height / 2f
                    val radius = min(size.width, size.height) / 2f
                    // Реагируем только на кольцо (с запасом), а не на центр с суммой.
                    if (hypot(dx, dy) < radius * 0.65f || hypot(dx, dy) > radius * 1.1f) return@detectTapGestures
                    val angle = (Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 450f) % 360f
                    var end = 0f
                    items.firstOrNull { end += 360f * it.share; angle <= end }?.let { select(it.categoryKey) }
                }
            },
        ) {
            val strokeWidth = 22.dp.toPx()
            val diameter = min(size.width, size.height) - strokeWidth
            val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
            val arcSize = Size(diameter, diameter)

            if (items.isEmpty()) {
                drawArc(track, 0f, 360f, useCenter = false, topLeft = topLeft, size = arcSize, style = Stroke(strokeWidth))
            }

            val gap = if (items.size > 1) 2.5f else 0f
            var start = -90f
            items.forEachIndexed { index, item ->
                val full = 360f * item.share * progress.value
                val sweep = (full - gap).coerceAtLeast(0f)
                if (sweep > 0f) {
                    val dimmed = selectedKey != null && selectedKey != item.categoryKey
                    drawArc(
                        color = if (dimmed) colors[index].copy(alpha = 0.3f) else colors[index],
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
