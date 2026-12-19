package com.example.voicewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.AccountType
import com.example.voicewallet.domain.FinanceRules
import com.example.voicewallet.domain.Money

@Composable
private fun MoneyField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    allowNegative: Boolean = false,
) {
    OutlinedTextField(
        value = value,
        onValueChange = { v ->
            onValueChange(v.filter { it.isDigit() || it == '.' || it == ',' || (allowNegative && it == '-') })
        },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        modifier = Modifier.fillMaxWidth(),
    )
}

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
) {
    var text by remember { mutableStateOf(Money.plain(initialNewBalanceMinor ?: item.balanceMinor)) }
    var reason by remember { mutableStateOf("") }
    val parsed = Money.toMinor(text)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.change_balance) + " · " + item.account.displayName()) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text(
                    stringResource(R.string.adjust_current, Money.format(item.balanceMinor)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                MoneyField(text, { text = it }, stringResource(R.string.actual_balance), allowNegative = true)
                OutlinedTextField(
                    value = reason,
                    onValueChange = { reason = it },
                    label = { Text(stringResource(R.string.reason_hint)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { parsed?.let { onConfirm(it, reason) } }, enabled = parsed != null) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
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
) {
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.transfer)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.from_account), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.forEach { a ->
                        FilterChip(
                            selected = from == a.account.id,
                            onClick = {
                                from = a.account.id
                                if (to == from) to = null
                            },
                            label = { Text(a.account.displayName()) },
                        )
                    }
                }
                Text(stringResource(R.string.to_account), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    accounts.filter { it.account.id != from }.forEach { a ->
                        FilterChip(
                            selected = to == a.account.id,
                            onClick = { to = a.account.id },
                            label = { Text(a.account.displayName()) },
                        )
                    }
                }
                MoneyField(amount, { amount = it }, stringResource(R.string.amount))
                OutlinedTextField(
                    value = note,
                    onValueChange = { note = it },
                    label = { Text(stringResource(R.string.note)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(from!!, to!!, minor, note) }, enabled = valid) {
                Text(stringResource(R.string.confirm))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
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

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.add_account)) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text(stringResource(R.string.account_name)) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(stringResource(R.string.account_type), style = MaterialTheme.typography.labelLarge)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AccountType.entries.forEach { t ->
                        FilterChip(
                            selected = type == t,
                            onClick = { type = t },
                            label = { Text(accountTypeLabel(t)) },
                        )
                    }
                }
                MoneyField(initial, { initial = it }, stringResource(R.string.initial_balance), allowNegative = true)
            }
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name, type, initialMinor ?: 0L) }, enabled = valid) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
}

@Composable
fun RenameAccountDialog(
    current: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit,
) {
    var name by remember { mutableStateOf(current) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.rename)) },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text(stringResource(R.string.account_name)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(name) }, enabled = FinanceRules.normalizeName(name) != null) {
                Text(stringResource(R.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    )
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
