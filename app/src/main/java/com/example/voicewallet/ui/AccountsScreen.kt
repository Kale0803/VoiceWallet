package com.example.voicewallet.ui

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccountBalance
import androidx.compose.material.icons.rounded.AccountBalanceWallet
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Payments
import androidx.compose.material.icons.rounded.SwapHoriz
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.compose.ui.text.style.TextOverflow
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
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

@Composable
fun AccountsScreen(vm: MainViewModel, padding: PaddingValues, onTransfer: (fromId: Long?) -> Unit) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val total by vm.totalBalance.collectAsStateWithLifecycle()
    val currency = stringResource(R.string.currency_symbol)

    var selectedId by remember { mutableStateOf<Long?>(null) }
    var showAdd by remember { mutableStateOf(false) }

    val active = accounts.filter { !it.account.isArchived }
    val archived = accounts.filter { it.account.isArchived }

    Box(Modifier.fillMaxSize()) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = 16.dp,
            end = 16.dp,
            top = padding.calculateTopPadding() + 8.dp,
            bottom = padding.calculateBottomPadding() + 88.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "title") {
            Text(
                stringResource(R.string.accounts_title),
                style = MaterialTheme.typography.headlineMedium,
                modifier = Modifier.padding(bottom = 8.dp),
            )
        }
        item(key = "total") {
            val cs = MaterialTheme.colorScheme
            Column(
                Modifier
                    .fillMaxWidth()
                    .appCard(RoundedCornerShape(24.dp))
                    .padding(20.dp),
            ) {
                Text(
                    stringResource(R.string.total_balance),
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurfaceVariant,
                )
                AnimatedMoney(
                    minor = total,
                    style = MaterialTheme.typography.displaySmall,
                    color = cs.onSurface,
                    suffix = " $currency",
                )
                Spacer(Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Badge(stringResource(R.string.accounts_count, active.size))
                    Badge(stringResource(R.string.currency_code))
                }
            }
        }
        val cash = active.filter { it.account.type == AccountType.CASH }
        val banks = active.filter { it.account.type != AccountType.CASH }
        if (cash.isNotEmpty()) {
            item(key = "cash-section") {
                AccountSection(stringResource(R.string.section_cash), cash, currency) { selectedId = it }
            }
        }
        if (banks.isNotEmpty()) {
            item(key = "banks-section") {
                AccountSection(stringResource(R.string.section_banks), banks, currency) { selectedId = it }
            }
        }
        if (archived.isNotEmpty()) {
            item(key = "archived-title") {
                Text(
                    stringResource(R.string.archived_title),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 12.dp),
                )
            }
            item(key = "archived-section") {
                AccountSection(null, archived, currency, dimmed = true) { selectedId = it }
            }
        }
    }
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().background(MaterialTheme.colorScheme.background)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, bottom = padding.calculateBottomPadding() + 12.dp, top = 8.dp)) {
                Button(
                    onClick = { showAdd = true },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.add_account), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
                OutlinedButton(
                    onClick = { onTransfer(null) },
                    enabled = active.size >= 2,
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.weight(1f).height(48.dp),
                ) {
                    Icon(Icons.Rounded.SwapHoriz, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(R.string.transfer), maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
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
            onTransfer = { selectedId = null; onTransfer(item.account.id) },
            onDismiss = { selectedId = null },
        )
    }
}

@Composable
private fun Badge(text: String) {
    val cs = MaterialTheme.colorScheme
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = cs.onSurfaceVariant,
        modifier = Modifier
            .background(cs.surfaceContainerHigh, RoundedCornerShape(12.dp))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/** Группа счетов в одной карточке: заголовок с количеством и суммой группы, строки через разделители. */
@Composable
private fun AccountSection(title: String?, list: List<AccountBalance>, currency: String, dimmed: Boolean = false, onClick: (Long) -> Unit) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (title != null) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(title, style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                    Badge(list.size.toString())
                }
                Text(
                    "${Money.format(list.sumOf { it.balanceMinor })} $currency",
                    style = MaterialTheme.typography.labelLarge,
                    color = cs.onSurfaceVariant,
                )
            }
        }
        Column(Modifier.fillMaxWidth().appCard(RoundedCornerShape(20.dp)).padding(vertical = 4.dp)) {
            list.forEachIndexed { i, item ->
                if (i > 0) HorizontalDivider(color = cs.outlineVariant, modifier = Modifier.padding(horizontal = 16.dp))
                AccountRow(item, dimmed) { onClick(item.account.id) }
            }
        }
    }
}

@Composable
private fun AccountRow(item: AccountBalance, dimmed: Boolean = false, onClick: () -> Unit) {
    val currency = stringResource(R.string.currency_symbol)
    val cs = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(44.dp)
                .clip(CircleShape)
                .background(cs.primaryContainer),
            contentAlignment = Alignment.Center,
        ) {
            Icon(item.account.type.icon(), contentDescription = null, tint = cs.onPrimaryContainer)
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.weight(1f)) {
            Text(
                item.account.displayName(),
                style = MaterialTheme.typography.titleMedium,
                color = if (dimmed) cs.onSurfaceVariant else cs.onSurface,
            )
            val typeLabel = accountTypeLabel(item.account.type)
            if (typeLabel != item.account.displayName()) {
                Text(typeLabel, style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        Text(
            Money.format(item.balanceMinor) + " $currency",
            style = MaterialTheme.typography.titleMedium,
            color = if (dimmed) cs.onSurfaceVariant else cs.onSurface,
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AccountDetailSheet(
    vm: MainViewModel,
    item: AccountBalance,
    canTransfer: Boolean,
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

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Text(item.account.displayName(), style = MaterialTheme.typography.titleLarge)
            Text(
                Money.format(item.balanceMinor) + " $currency",
                style = MaterialTheme.typography.displaySmall,
            )

            if (!item.account.isArchived) {
                FilledTonalButton(onClick = { showAdjust = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.change_balance))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(onClick = onTransfer, enabled = canTransfer, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.transfer))
                    }
                    OutlinedButton(onClick = { showRename = true }, modifier = Modifier.weight(1f)) {
                        Text(stringResource(R.string.rename))
                    }
                }
                TextButton(onClick = { showArchive = true }, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.archive), color = cs.error)
                }
            } else {
                FilledTonalButton(
                    onClick = { vm.archiveAccount(item.account.id, archived = false); onDismiss() },
                    modifier = Modifier.fillMaxWidth(),
                ) { Text(stringResource(R.string.unarchive)) }
            }

            Spacer(Modifier.height(4.dp))
            Text(
                stringResource(R.string.balance_history),
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurfaceVariant,
            )
            if (history.isEmpty()) {
                Text(stringResource(R.string.no_history), color = cs.onSurfaceVariant)
            } else {
                history.take(100).forEach { LedgerRow(it, currency) }
            }
        }
    }

    if (showAdjust) {
        AdjustBalanceDialog(
            item = item,
            onDismiss = { showAdjust = false },
            onConfirm = { newMinor, reason ->
                vm.adjustBalance(item.account.id, newMinor, reason)
                showAdjust = false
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
            color = if (entry.deltaMinor >= 0) cs.primary else cs.onSurface,
        )
    }
}
