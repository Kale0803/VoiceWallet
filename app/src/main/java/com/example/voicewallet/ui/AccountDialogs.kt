package com.example.voicewallet.ui

import com.example.voicewallet.domain.FxQuote
import com.example.voicewallet.domain.Fx
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.AccountUsage
import com.example.voicewallet.data.AccountType
import com.example.voicewallet.domain.FinanceRules
import com.example.voicewallet.domain.Money

@Composable
fun accountTypeLabel(type: AccountType): String = stringResource(
    when (type) {
        AccountType.CASH -> R.string.type_cash
        AccountType.BANK -> R.string.type_bank
        AccountType.WALLET -> R.string.type_wallet
        AccountType.OTHER -> R.string.type_other
    }
)

/** Ручная корректировка баланса. Старые операции не меняются: записывается отдельная корректировка. */
@Composable
fun AdjustBalanceDialog(
    item: AccountBalance,
    onDismiss: () -> Unit,
    onConfirm: (newBalanceMinor: Long, reason: String?) -> Unit,
    /** Сумма, названная голосом; пользователь всё равно подтверждает или правит её. */
    initialNewBalanceMinor: Long? = null,
    saveState: SaveState = SaveState(),
    initialFx: FxQuote? = null,
    initialReason: String = "",
) {
    var fx by remember { mutableStateOf(initialFx) }
    // Без курса поле пустое: подставлять текущий баланс вместо названной суммы нельзя.
    var text by remember {
        mutableStateOf(if (initialFx != null && initialNewBalanceMinor == null) "" else Money.plain(initialNewBalanceMinor ?: item.balanceMinor))
    }
    var reason by remember { mutableStateOf(initialReason) }
    val parsed = Money.toMinor(text)

    FormSheet(
        title = stringResource(R.string.change_balance) + " · " + item.account.displayName(),
        confirmLabel = stringResource(R.string.confirm),
        confirmEnabled = parsed != null,
        onConfirm = { parsed?.let { value -> onConfirm(value, fx?.let { Fx.withTag(reason, it.noteTag(value)) } ?: reason) } },
        onDismiss = onDismiss,
        busy = saveState.saving,
        error = saveState.error,
    ) {
        Text(
            stringResource(R.string.adjust_current, Money.format(item.balanceMinor)),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        AmountField(text, { text = it }, allowNegative = true, label = stringResource(R.string.actual_balance))
        fx?.let { quote ->
            FxCard(
                quote = quote,
                amountText = text,
                onRate = { v ->
                    val next = quote.copy(rate = v, date = null, source = null)
                    fx = next
                    text = next.somMinor?.let { Money.plain(it) }.orEmpty()
                },
                onKeepAsSom = { text = Money.plain(quote.foreignMinor); fx = null },
            )
        }
        AppTextField(value = reason, onValueChange = { reason = it }, label = stringResource(R.string.reason_hint))
    }
}

/**
 * Перевод между своими счетами. Кнопка активна только для допустимого перевода.
 * При [requireExplicit] (команда голосом) счета не подставляются сами: пользователь выбирает их сам.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TransferDialog(
    accounts: List<AccountBalance>,
    preselectedFromId: Long?,
    onDismiss: () -> Unit,
    onConfirm: (fromId: Long, toId: Long, amountMinor: Long, note: String) -> Unit,
    preselectedToId: Long? = null,
    initialAmountMinor: Long? = null,
    requireExplicit: Boolean = false,
    saveState: SaveState = SaveState(),
    initialFx: FxQuote? = null,
) {
    var fx by remember { mutableStateOf(initialFx) }
    fun exists(id: Long?) = id != null && accounts.any { it.account.id == id }
    val startFrom = preselectedFromId?.takeIf { exists(it) }
        ?: if (requireExplicit) null else accounts.first().account.id
    val startTo = preselectedToId?.takeIf { exists(it) && it != startFrom }
        ?: if (requireExplicit || startFrom == null) null else accounts.first { it.account.id != startFrom }.account.id

    var from by remember { mutableStateOf(startFrom) }
    var to by remember { mutableStateOf(startTo) }
    var amount by remember { mutableStateOf(initialAmountMinor?.let { Money.plain(it) }.orEmpty()) }
    var note by remember { mutableStateOf("") }
    val minor = Money.toMinor(amount) ?: 0L
    val valid = from != null && to != null &&
        FinanceRules.validateTransfer(from!!, to!!, minor, fromArchived = false, toArchived = false) == null

    FormSheet(
        title = stringResource(R.string.transfer),
        confirmLabel = stringResource(R.string.confirm),
        confirmEnabled = valid,
        onConfirm = { onConfirm(from!!, to!!, minor, fx?.let { Fx.withTag(note, it.noteTag(minor)) } ?: note) },
        onDismiss = onDismiss,
        busy = saveState.saving,
        error = saveState.error,
    ) {
        Text(stringResource(R.string.from_account), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            accounts.forEach { a ->
                AccountPill(a.account, selected = from == a.account.id) {
                    from = a.account.id
                    if (to == from) to = null
                }
            }
        }
        Text(stringResource(R.string.to_account), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            accounts.filter { it.account.id != from }.forEach { a ->
                AccountPill(a.account, selected = to == a.account.id) { to = a.account.id }
            }
        }
        AmountField(amount, { amount = it }, label = stringResource(R.string.amount))
        fx?.let { quote ->
            FxCard(
                quote = quote,
                amountText = amount,
                onRate = { v ->
                    val next = quote.copy(rate = v, date = null, source = null)
                    fx = next
                    amount = next.somMinor?.let { Money.plain(it) }.orEmpty()
                },
                onKeepAsSom = { amount = Money.plain(quote.foreignMinor); fx = null },
            )
        }
        AppTextField(value = note, onValueChange = { note = it }, label = stringResource(R.string.note))
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun AddAccountDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, type: AccountType, initialMinor: Long) -> Unit,
) {
    var name by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(AccountType.BANK) }
    var initial by remember { mutableStateOf("") }
    val initialMinor = if (initial.isBlank()) 0L else Money.toMinor(initial)
    val valid = FinanceRules.normalizeName(name) != null && initialMinor != null

    FormSheet(
        title = stringResource(R.string.add_account),
        confirmLabel = stringResource(R.string.save),
        confirmEnabled = valid,
        onConfirm = { onConfirm(name, type, initialMinor ?: 0L) },
        onDismiss = onDismiss,
    ) {
        AppTextField(value = name, onValueChange = { name = it }, label = stringResource(R.string.account_name))
        Text(stringResource(R.string.account_type), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            AccountType.entries.forEach { t ->
                Pill(accountTypeLabel(t), selected = type == t, onClick = { type = t })
            }
        }
        AmountField(initial, { initial = it }, allowNegative = true, label = stringResource(R.string.initial_balance))
    }
}

@Composable
fun RenameAccountDialog(
    current: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(current) }
    FormSheet(
        title = stringResource(R.string.rename),
        confirmLabel = stringResource(R.string.save),
        confirmEnabled = FinanceRules.normalizeName(name) != null,
        onConfirm = { onConfirm(name) },
        onDismiss = onDismiss,
    ) {
        AppTextField(value = name, onValueChange = { name = it }, label = stringResource(R.string.account_name))
    }
}

@Composable
fun ArchiveConfirmDialog(onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.archive)) },
        text = { Text(stringResource(R.string.archive_warning)) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(stringResource(R.string.archive)) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

/** Полное удаление: показываем, что именно пропадёт. Для последнего счёта удаление запрещено. */
@Composable
fun DeleteAccountDialog(name: String, usage: AccountUsage, onDismiss: () -> Unit, onConfirm: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.delete_account_title, name)) },
        text = {
            if (!usage.canDelete) {
                Text(stringResource(R.string.delete_account_last))
            } else {
                Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(R.string.delete_account_warning))
                    if (usage.isEmpty) Text(stringResource(R.string.delete_account_empty))
                    if (usage.transactions > 0) Text(stringResource(R.string.delete_account_transactions, usage.transactions))
                    if (usage.adjustments > 0) Text(stringResource(R.string.delete_account_adjustments, usage.adjustments))
                    if (usage.recurring > 0) Text(stringResource(R.string.delete_account_recurring, usage.recurring))
                    if (usage.transfers > 0) Text(stringResource(R.string.delete_account_transfers, usage.transfers))
                    if (usage.goalContributions > 0) Text(stringResource(R.string.delete_account_goals, usage.goalContributions))
                }
            }
        },
        confirmButton = {
            if (usage.canDelete) {
                TextButton(onClick = onConfirm) {
                    Text(stringResource(R.string.delete_account_confirm), color = MaterialTheme.colorScheme.error)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(if (usage.canDelete) R.string.cancel else R.string.got_it)) }
        },
    )
}
