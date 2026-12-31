package com.example.voicewallet.ui

import com.example.voicewallet.domain.NoodleMood
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material.icons.rounded.Settings
import com.example.voicewallet.domain.AchievementProgress
import com.example.voicewallet.domain.BudgetLevel
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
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
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Remove
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.ReceiptLong
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SwipeToDismissBox
import androidx.compose.material3.SwipeToDismissBoxValue
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSwipeToDismissBoxState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.Money
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun HomeScreen(
    vm: MainViewModel,
    padding: PaddingValues,
    achievements: List<AchievementProgress>,
    onOpenHistory: () -> Unit,
    onOpenAccounts: () -> Unit,
    onTransfer: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenBudgets: () -> Unit,
    onOpenPlans: () -> Unit = {},
    onOpenAchievements: () -> Unit = {},
) {
    val txs by vm.transactions.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val total by vm.totalBalance.collectAsStateWithLifecycle()
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val ready by vm.ready.collectAsStateWithLifecycle()
    val budgets by vm.budgetItems.collectAsStateWithLifecycle()
    // Напоминаем только о бюджете, который уже на пределе; самый заполненный из них.
    val hot = budgets.filter { it.status.level != BudgetLevel.OK }
    val alert = hot.maxByOrNull { it.status.percent }

    val schedules by vm.recurring.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val due = schedules.count { it.isEnabled && it.nextDay <= today.toEpochDay() }

    val active = accounts.filter { !it.account.isArchived }
    val recent = remember(txs) { txs.take(5) }
    val side = Modifier.padding(horizontal = 16.dp)
    val cardStyle by vm.cardStyle.collectAsStateWithLifecycle()
    val hideBalances by vm.hideBalances.collectAsStateWithLifecycle()
    var pickingStyle by rememberSaveable { mutableStateOf(false) }
    val cardLive by vm.cardLive.collectAsStateWithLifecycle()
    val cardCaptions by vm.cardCaptions.collectAsStateWithLifecycle()
    val cardTilt by vm.cardTilt.collectAsStateWithLifecycle()
    val autoNoodle by vm.cardAutoNoodle.collectAsStateWithLifecycle()
    val balance = BalanceData(total, summary.income, summary.expense, cardLive, BalanceParts(active))
    // Выбираются здесь, а не внутри списка: иначе менялись бы при каждой прокрутке.
    val hints = homeHints()
    if (pickingStyle) {
        CardStudio(
            balance, cardStyle, onSelect = vm::setCardStyle, onDismiss = { pickingStyle = false },
            captions = cardCaptions, onCaptionsChange = vm::setCardCaptions, hidden = hideBalances,
            autoNoodle = autoNoodle, onAutoNoodleChange = vm::setCardAutoNoodle,
            tilt = cardTilt, onTiltChange = vm::setCardTilt,
        )
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = padding.calculateTopPadding() + 12.dp,
            bottom = padding.calculateBottomPadding() + 16.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        item(key = "header") {
            HomeHeader(
                unlocked = achievements.count { it.isUnlocked },
                total = achievements.size,
                onOpenAchievements = onOpenAchievements,
                onOpenSettings = onOpenSettings,
                modifier = side,
            )
        }

        if (!ready && txs.isEmpty()) {
            item(key = "skeleton") {
                Column(side, verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    SkeletonBlock(Modifier.fillMaxWidth().height(208.dp), HeroShape)
                    SkeletonList()
                }
            }
            return@LazyColumn
        }

        item(key = "balance") {
            Box(side) {
                BalanceCard(
                    balance,
                    cardStyle.orAuto(autoNoodle, cardLive),
                    onChangeStyle = { pickingStyle = true },
                    showCaption = cardCaptions,
                    tiltEnabled = cardTilt,
                    hidden = hideBalances,
                    onToggleHidden = vm::toggleHideBalances,
                )
            }
        }

        item(key = "quick") {
            Row(side.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                QuickAction(
                    Icons.Rounded.Remove, stringResource(R.string.action_expense),
                    appColors.expense, appColors.expenseSoft, Modifier.weight(1f),
                ) { vm.newManualDraft(TxType.EXPENSE) }
                QuickAction(
                    Icons.Rounded.Add, stringResource(R.string.action_income),
                    appColors.income, appColors.incomeSoft, Modifier.weight(1f),
                ) { vm.newManualDraft(TxType.INCOME) }
                QuickAction(
                    Icons.Rounded.SwapHoriz, stringResource(R.string.transfer),
                    MaterialTheme.colorScheme.primary, MaterialTheme.colorScheme.primaryContainer, Modifier.weight(1f),
                    enabled = active.size >= 2,
                    onClick = onTransfer,
                )
            }
        }

        if (alert != null) {
            item(key = "budget-alert") { Box(side) { BudgetAlert(alert, hot.size - 1, onOpenBudgets) } }
        }

        if (due > 0) {
            item(key = "due-payments") { Box(side) { DuePaymentsAlert(due, onOpenPlans) } }
        }

        item(key = "accounts") {
            // Долгое нажатие и перетаскивание меняют порядок счетов (и здесь, и во вкладке «Счета»).
            ReorderableRow(
                items = active,
                id = { it.account.id },
                onReorder = { vm.reorderAccounts(it) },
                // Вертикальный запас, чтобы приподнятую карточку не обрезало краем списка.
                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 4.dp),
            ) { item ->
                AccountTile(item, hidden = hideBalances, onClick = onOpenAccounts)
            }
        }

        item(key = "recent-title") {
            SectionHeader(
                stringResource(R.string.recent_ops),
                modifier = side,
                actionLabel = if (txs.isNotEmpty()) stringResource(R.string.see_all) else null,
                onAction = onOpenHistory,
            )
        }

        if (txs.isEmpty()) {
            item(key = "empty") { Box(side) { EmptyState(hints, onExample = { vm.submitPhrase(it) }) } }
        } else {
            item(key = "recent") {
                Box(side) { DayCard(null, recent, onClick = { vm.edit(it) }, onDelete = { vm.delete(it) }) }
            }
        }
    }
}

@Composable
private fun HomeHeader(
    unlocked: Int,
    total: Int,
    onOpenAchievements: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val today = LocalDate.now()
    val date = remember(today) {
        DateTimeFormatter.ofPattern("EEEE, d MMMM", Locale.getDefault()).format(today)
            .replaceFirstChar { it.titlecase(Locale.getDefault()) }
    }
    Column(modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(start = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(date, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                // Кнопка достижений стоит в строке заголовка: рядом с датой ей тесно, дата переносилась бы.
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(R.string.home_title),
                        style = MaterialTheme.typography.headlineMedium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false),
                    )
                    if (total > 0) {
                        Spacer(Modifier.width(10.dp))
                        AchievementsPill(unlocked, total, onOpenAchievements)
                    }
                }
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Rounded.Settings, contentDescription = stringResource(R.string.settings_title))
            }
        }
    }
}

/** Компактный переход на страницу достижений: в шапке, чтобы не отнимать высоту у списка операций. */
@Composable
private fun AchievementsPill(unlocked: Int, total: Int, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .clip(CircleShape)
            .background(cs.surfaceContainerLow)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Rounded.EmojiEvents,
            contentDescription = stringResource(R.string.ach_screen_title),
            tint = cs.primary,
            modifier = Modifier.size(18.dp),
        )
        Spacer(Modifier.width(6.dp))
        Text("$unlocked/$total", style = MaterialTheme.typography.labelLarge, maxLines = 1)
    }
}

@Composable
private fun BudgetAlert(item: BudgetItem, others: Int, onClick: () -> Unit) {
    val category = LocalCategories.current.resolve(item.categoryId)
    val currency = stringResource(R.string.currency_symbol)
    val st = item.status
    val color = levelColor(st.level)
    AppCard(Modifier.fillMaxWidth(), shape = CardShape, onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            CategoryIcon(category, size = 36.dp)
            Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                Text(category.title(), style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(
                    budgetLeftText(st, currency),
                    style = MaterialTheme.typography.bodySmall,
                    color = color,
                )
            }
            Text("${st.percent}%", style = MaterialTheme.typography.titleSmall, color = color)
        }
        Spacer(Modifier.height(10.dp))
        ProgressBar(st.percent / 100f, color, height = 5.dp)
        if (others > 0) {
            Spacer(Modifier.height(8.dp))
            Text(
                stringResource(R.string.budget_more_alerts, others),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun AccountTile(item: AccountBalance, hidden: Boolean = false, onClick: () -> Unit) {
    AppCard(
        shape = TileShape,
        onClick = onClick,
        contentPadding = PaddingValues(start = 10.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            AccountBadge(item.account, size = 36.dp)
            Spacer(Modifier.width(10.dp))
            Column {
                Text(
                    item.account.displayName(),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
                Text(Money.masked(item.balanceMinor, hidden), style = MaterialTheme.typography.titleSmall, maxLines = 1)
            }
        }
    }
}

@Composable
private fun QuickAction(
    icon: ImageVector,
    label: String,
    tint: Color,
    background: Color,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    Column(
        modifier
            .alpha(if (enabled) 1f else 0.4f)
            .pressScale(source, 0.94f)
            .appCard(CardShape)
            .clip(CardShape)
            .clickable(source, indication, enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 12.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(36.dp).clip(CircleShape).background(background), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(22.dp))
        }
        Spacer(Modifier.height(6.dp))
        Text(
            label,
            style = MaterialTheme.typography.labelLarge,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(horizontal = 4.dp),
        )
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

/** Операции за один день (подпись «Сегодня», «Вчера» или дата над карточкой) либо просто список. */
@Composable
internal fun DayCard(
    date: LocalDate?,
    list: List<TransactionEntity>,
    onClick: (TransactionEntity) -> Unit,
    onDelete: (TransactionEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val cs = MaterialTheme.colorScheme
    val currency = stringResource(R.string.currency_symbol)
    Column(modifier.fillMaxWidth()) {
        if (date != null) {
            val net = list.sumOf { if (it.type == TxType.INCOME) it.amountMinor else -it.amountMinor }
            Row(
                Modifier.fillMaxWidth().padding(start = 6.dp, end = 6.dp, bottom = 8.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(dayLabel(date), style = MaterialTheme.typography.titleSmall)
                Text(
                    (if (net >= 0) "+" else "−") + Money.format(kotlin.math.abs(net)) + " $currency",
                    style = MaterialTheme.typography.labelLarge,
                    color = if (net > 0) appColors.income else cs.onSurfaceVariant,
                )
            }
        }
        Column(
            Modifier
                .fillMaxWidth()
                .appCard(CardShape)
                .clip(CardShape)
                .animateContentSize()
                .padding(vertical = 4.dp),
        ) {
            list.forEach { tx ->
                // key: состояние смахивания принадлежит операции, а не позиции в списке.
                key(tx.id) {
                    SwipeRow(tx = tx, onClick = { onClick(tx) }, onDelete = { onDelete(tx) }, showTime = date != null)
                }
            }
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
    // Операцию вернули кнопкой «Отменить»: строка не должна остаться смахнутой.
    LaunchedEffect(tx.id) {
        if (state.currentValue != SwipeToDismissBoxValue.Settled) state.reset()
    }
    SwipeToDismissBox(
        state = state,
        modifier = modifier,
        enableDismissFromStartToEnd = false,
        backgroundContent = {
            // Фон с корзиной рисуем только во время смахивания, иначе он просвечивает из-под строки.
            if (state.dismissDirection == SwipeToDismissBoxValue.EndToStart) Box(
                Modifier
                    .fillMaxSize()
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
        TransactionRow(tx, onClick, showTime, Modifier.background(MaterialTheme.colorScheme.surfaceContainerLow))
    }
}

@Composable
internal fun TransactionRow(
    tx: TransactionEntity,
    onClick: () -> Unit,
    showTime: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val currency = stringResource(R.string.currency_symbol)
    val isIncome = tx.type == TxType.INCOME
    val category = LocalCategories.current.resolve(tx.categoryKey)
    val categoryName = category.title()
    // На узком телефоне значок меньше: описанию и счёту нужно место рядом с суммой.
    val narrow = isNarrowScreen()

    Row(
        modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIcon(category, size = if (narrow) 36.dp else 44.dp)
        Spacer(Modifier.width(if (narrow) 10.dp else 14.dp))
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
            color = if (isIncome) appColors.income else appColors.expense,
        )
    }
}

/** Первая операция ещё не добавлена: что сделать и примеры фраз, которые можно нажать. */
@Composable
internal fun EmptyState(examples: List<String>, onExample: (String) -> Unit, onAdd: (() -> Unit)? = null) {
    // Кнопка нужна там, где рядом нет быстрых действий «Расход» и «Доход».
    val addLabel = if (onAdd != null) stringResource(R.string.add_manually) else null
    Column(Modifier.fillMaxWidth().animateContentSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        if (LocalNoodleEnabled.current) {
            // Операций ещё нет: Noodle спит и ждёт первую.
            NoodleImage(NoodleMood.SLEEP, size = 160.dp)
            Text(stringResource(R.string.empty_title), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            Text(
                stringResource(R.string.empty_subtitle),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 6.dp, bottom = 16.dp),
            )
            if (onAdd != null && addLabel != null) {
                PrimaryButton(addLabel, onAdd, icon = Icons.Rounded.Add)
                Spacer(Modifier.height(12.dp))
            }
        } else {
            EmptyBlock(
                icon = Icons.Rounded.ReceiptLong,
                title = stringResource(R.string.empty_title),
                subtitle = stringResource(R.string.empty_subtitle),
                actionLabel = addLabel,
                onAction = { onAdd?.invoke() },
            )
        }
        examples.forEach { example ->
            Pill("«$example»", selected = false, onClick = { onExample(example) })
        }
    }
}
