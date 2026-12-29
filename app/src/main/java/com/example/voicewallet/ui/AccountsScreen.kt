package com.example.voicewallet.ui

import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.layout.heightIn
import androidx.compose.material.icons.rounded.History
import androidx.compose.runtime.produceState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.style.TextOverflow
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.AccountUsage
import com.example.voicewallet.data.AccountType
import com.example.voicewallet.domain.LedgerEntry
import com.example.voicewallet.domain.LedgerKind
import com.example.voicewallet.domain.Money
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

fun AccountType.icon(): ImageVector = when (this) {
    AccountType.CASH -> Icons.Rounded.Payments
    AccountType.BANK -> Icons.Rounded.AccountBalance
    AccountType.WALLET, AccountType.OTHER -> Icons.Rounded.AccountBalanceWallet
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AccountsScreen(vm: MainViewModel, padding: PaddingValues, onTransfer: (fromId: Long?) -> Unit) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val total by vm.totalBalance.collectAsStateWithLifecycle()
    val summary by vm.summary.collectAsStateWithLifecycle()
    val cardStyle by vm.cardStyle.collectAsStateWithLifecycle()
    val cardLive by vm.cardLive.collectAsStateWithLifecycle()
    val cardCaptions by vm.cardCaptions.collectAsStateWithLifecycle()
    val cardTilt by vm.cardTilt.collectAsStateWithLifecycle()
    val hideBalances by vm.hideBalances.collectAsStateWithLifecycle()
    val autoNoodle by vm.cardAutoNoodle.collectAsStateWithLifecycle()
    val currency = stringResource(R.string.currency_symbol)

    var selectedId by remember { mutableStateOf<Long?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    val active = accounts.filter { !it.account.isArchived }
    val archived = accounts.filter { it.account.isArchived }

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
        item(key = "title") {
            ScreenHeader(stringResource(R.string.accounts_title), modifier = Modifier.padding(horizontal = 4.dp))
        }
        item(key = "total") {
            val cashSum = active.filter { it.account.type == AccountType.CASH }.sumOf { it.balanceMinor }
            val bankSum = active.sumOf { it.balanceMinor } - cashSum
            val cashLabel = stringResource(R.string.cash_label)
            val banksLabel = stringResource(R.string.banks_label)
            // Та же карточка и тот же выбранный стиль, что на главной; отличается только низ.
            BalanceCard(
                BalanceData(total, summary.income, summary.expense, cardLive, BalanceParts(active)),
                cardStyle.orAuto(autoNoodle, cardLive),
                showCaption = cardCaptions,
                tiltEnabled = cardTilt,
                hidden = hideBalances,
                onToggleHidden = vm::toggleHideBalances,
                footer = { ink ->
                    BalanceTiles { tile ->
                        MonthTile(Icons.Rounded.Payments, ink, ink, cashLabel, Money.masked(cashSum, hideBalances), tile)
                        MonthTile(Icons.Rounded.AccountBalance, ink, ink, banksLabel, Money.masked(bankSum, hideBalances), tile)
                    }
                },
            )
        }
        item(key = "actions") {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                PrimaryButton(
                    stringResource(R.string.add_account),
                    onClick = { showAdd = true },
                    modifier = Modifier.weight(1f),
                    icon = if (isNarrowScreen()) null else Icons.Rounded.Add,
                )
                SecondaryButton(
                    stringResource(R.string.transfer),
                    onClick = { onTransfer(null) },
                    modifier = Modifier.weight(1f),
                    enabled = active.size >= 2,
                    icon = if (isNarrowScreen()) null else Icons.Rounded.SwapHoriz,
                )
            }
        }
        val cash = active.filter { it.account.type == AccountType.CASH }
        val banks = active.filter { it.account.type != AccountType.CASH }
        if (cash.isNotEmpty()) {
            item(key = "cash-section") {
                AccountSection(stringResource(R.string.section_cash), cash, currency, hidden = hideBalances) { selectedId = it }
            }
        }
        if (banks.isNotEmpty()) {
            item(key = "banks-section") {
                AccountSection(stringResource(R.string.section_banks), banks, currency, hidden = hideBalances) { selectedId = it }
            }
        }
        if (archived.isNotEmpty()) {
            item(key = "archived-section") {
                AccountSection(stringResource(R.string.archived_title), archived, currency, dimmed = true, hidden = hideBalances) { selectedId = it }
            }
        }
    }

    if (showAdd) {
        AddAccountDialog(
            onDismiss = { showAdd = false },
            onConfirm = { name, type, initial ->
                vm.createAccount(name, type, initial)
                showAdd = false
            },
        )
    }

    // Берём актуальные данные счёта по id, чтобы лист обновлялся после корректировки.
    accounts.firstOrNull { it.account.id == selectedId }?.let { item ->
        AccountDetailSheet(
            vm = vm,
            item = item,
            canTransfer = active.size >= 2 && !item.account.isArchived,
            hidden = hideBalances,
            onTransfer = { selectedId = null; onTransfer(item.account.id) },
            onDismiss = { selectedId = null },
        )
    }
}

/** Группа счетов: заголовок с суммой группы и карточка со строками. */
@Composable
private fun AccountSection(
    title: String,
    list: List<AccountBalance>,
    currency: String,
    dimmed: Boolean = false,
    hidden: Boolean = false,
    onClick: (Long) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(
            title,
            // Архивные счета не входят в общий баланс, поэтому их сумму не показываем.
            trailingText = if (dimmed) null else "${Money.masked(list.sumOf { it.balanceMinor }, hidden)} $currency",
        )
        Column(Modifier.fillMaxWidth().appCard(CardShape).clip(CardShape).animateContentSize().padding(vertical = 4.dp)) {
            list.forEach { item -> AccountRow(item, dimmed, hidden) { onClick(item.account.id) } }
        }
    }
}

@Composable
private fun AccountRow(item: AccountBalance, dimmed: Boolean = false, hidden: Boolean = false, onClick: () -> Unit) {
    val currency = stringResource(R.string.currency_symbol)
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .heightIn(min = 64.dp)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AccountBadge(item.account, modifier = Modifier.alpha(if (dimmed) 0.55f else 1f))
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.account.displayName(),
                style = MaterialTheme.typography.titleMedium,
                color = if (dimmed) cs.onSurfaceVariant else cs.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val typeLabel = accountTypeLabel(item.account.type)
            if (typeLabel != item.account.displayName()) {
                Text(typeLabel, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        Spacer(Modifier.width(12.dp))
        Text(
            Money.masked(item.balanceMinor, hidden) + " $currency",
            style = MaterialTheme.typography.titleMedium,
            color = if (dimmed) cs.onSurfaceVariant else cs.onSurface,
            maxLines = 1,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun AccountDetailSheet(
    vm: MainViewModel,
    item: AccountBalance,
    canTransfer: Boolean,
    hidden: Boolean = false,
    onTransfer: () -> Unit,
    onDismiss: () -> Unit,
) {
    val currency = stringResource(R.string.currency_symbol)
    val cs = MaterialTheme.colorScheme
    val history by remember(item.account.id) { vm.history(item.account.id) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    var showAdjust by remember { mutableStateOf(false) }
    var showRename by remember { mutableStateOf(false) }
    var showArchive by remember { mutableStateOf(false) }
    var showDelete by remember { mutableStateOf(false) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surfaceContainerLow,
        shape = SheetShape,
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                AccountBadge(item.account)
                Spacer(Modifier.width(12.dp))
                Text(item.account.displayName(), style = MaterialTheme.typography.titleLarge)
            }
            Text(
                Money.masked(item.balanceMinor, hidden) + " $currency",
                style = MaterialTheme.typography.displaySmall,
            )

            if (!item.account.isArchived) {
                PrimaryButton(stringResource(R.string.change_balance), onClick = { showAdjust = true }, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    SecondaryButton(stringResource(R.string.transfer), onClick = onTransfer, enabled = canTransfer, modifier = Modifier.weight(1f))
                    SecondaryButton(stringResource(R.string.rename), onClick = { showRename = true }, modifier = Modifier.weight(1f))
                }
                // FlowRow: при крупном шрифте вторая кнопка переносится, а не обрезается.
                FlowRow(horizontalArrangement = Arrangement.Center, modifier = Modifier.fillMaxWidth()) {
                    TextButton(onClick = { showArchive = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.archive), color = cs.onSurfaceVariant)
                    }
                    TextButton(onClick = { showDelete = true }, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text(stringResource(R.string.delete_account), color = cs.error)
                    }
                }
            } else {
                PrimaryButton(
                    stringResource(R.string.unarchive),
                    onClick = { vm.archiveAccount(item.account.id, archived = false); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                )
                TextButton(onClick = { showDelete = true }, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text(stringResource(R.string.delete_account), color = cs.error)
                }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.balance_history),
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurfaceVariant,
            )
            if (history.isEmpty()) {
                EmptyBlock(Icons.Rounded.History, stringResource(R.string.no_history))
            } else {
                history.take(100).forEach { LedgerRow(it, currency) }
            }
        }
    }

    if (showAdjust) {
        val saveState by vm.saveState.collectAsStateWithLifecycle()
        AdjustBalanceDialog(
            item = item,
            saveState = saveState,
            onDismiss = { vm.clearSaveError(); showAdjust = false },
            onConfirm = { newMinor, reason ->
                vm.confirmAdjust(item.account.id, newMinor, reason) { showAdjust = false }
            },
        )
    }
    if (showRename) {
        RenameAccountDialog(
            current = item.account.customName ?: "",
            onDismiss = { showRename = false },
            onConfirm = { name ->
                vm.renameAccount(item.account.id, name)
                showRename = false
            },
        )
    }
    if (showDelete) {
        // Пока счётчики не прочитаны, окна нет: нельзя подтверждать удаление, не видя, что пропадёт.
        val usage by produceState<AccountUsage?>(null, item.account.id) { value = vm.accountUsage(item.account.id) }
        usage?.let {
            DeleteAccountDialog(
                name = item.account.displayName(),
                usage = it,
                onDismiss = { showDelete = false },
                onConfirm = {
                    showDelete = false
                    vm.deleteAccount(item.account.id) { deleted -> if (deleted) onDismiss() }
                },
            )
        }
    }
    if (showArchive) {
        ArchiveConfirmDialog(
            onDismiss = { showArchive = false },
            onConfirm = {
                vm.archiveAccount(item.account.id)
                showArchive = false
                onDismiss()
            },
        )
    }
}

@Composable
private fun LedgerRow(entry: LedgerEntry, currency: String) {
    val cs = MaterialTheme.colorScheme
    val label = stringResource(
        when (entry.kind) {
            LedgerKind.INCOME -> R.string.kind_income
            LedgerKind.EXPENSE -> R.string.kind_expense
            LedgerKind.TRANSFER_IN -> R.string.kind_transfer_in
            LedgerKind.TRANSFER_OUT -> R.string.kind_transfer_out
            LedgerKind.ADJUSTMENT -> R.string.kind_adjustment
            LedgerKind.GOAL_CONTRIBUTION -> R.string.kind_goal
        }
    )
    val date = remember(entry.timestamp) {
        DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm", Locale.getDefault())
            .format(Instant.ofEpochMilli(entry.timestamp).atZone(ZoneId.systemDefault()))
    }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.titleMedium)
            Text(
                if (entry.note.isBlank()) date else "$date · ${entry.note}",
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        Text(
            (if (entry.deltaMinor >= 0) "+" else "−") + Money.format(kotlin.math.abs(entry.deltaMinor)) + " $currency",
            style = MaterialTheme.typography.titleMedium,
            color = if (entry.deltaMinor >= 0) appColors.income else cs.onSurface,
        )
    }
}
