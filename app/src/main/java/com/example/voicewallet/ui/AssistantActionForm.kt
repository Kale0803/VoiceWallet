package com.example.voicewallet.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.domain.ActionProposal
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.Topic
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException

private val DATE = DateTimeFormatter.ofPattern("dd.MM.yyyy")

/**
 * Подтверждение изменения, предложенного помощником: что было, что станет, поля можно поправить.
 * Удаление подтверждается отдельным диалогом.
 */
@Composable
fun AssistantActionForm(
    action: ActionProposal,
    accounts: List<AccountBalance>,
    saveState: SaveState,
    onDismiss: () -> Unit,
    onConfirm: (ActionProposal) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val title = stringResource(AssistantText.title(action.topic))
    val subject = action.categoryKey?.let { LocalCategories.current.resolve(it).title() }
    val what = listOfNotNull(
        action.name.ifBlank { null } ?: subject,
        action.oldAmountMinor?.let { stringResource(R.string.as_now, Money.format(it)) },
    ).joinToString(" · ")

    if (action.destructive) {
        AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text(title) },
            text = { Text(saveState.error ?: what) },
            confirmButton = {
                TextButton(onClick = { onConfirm(action) }, enabled = !saveState.saving) {
                    Text(stringResource(R.string.as_delete), color = cs.error)
                }
            },
            dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
        )
        return
    }

    val needsName = action.topic == Topic.CREATE_GOAL || action.topic == Topic.ADD_PAYMENT ||
        action.topic == Topic.EDIT_PAYMENT || action.topic == Topic.CREATE_CATEGORY
    val needsAmount = action.topic != Topic.CREATE_CATEGORY
    val payment = action.topic == Topic.ADD_PAYMENT || action.topic == Topic.EDIT_PAYMENT

    var amount by remember { mutableStateOf(action.amountMinor?.let { Money.plain(it) }.orEmpty()) }
    var name by remember { mutableStateOf(action.name) }
    var date by remember { mutableStateOf(action.date?.format(DATE).orEmpty()) }
    var repeat by remember { mutableStateOf(action.repeat) }
    var account by remember { mutableStateOf(action.accountId) }

    val minor = Money.toMinor(amount)?.takeIf { it > 0 }
    val day = try { LocalDate.parse(date.trim(), DATE) } catch (e: DateTimeParseException) { null }
    val ready = (!needsAmount || minor != null) && (!needsName || name.isNotBlank()) &&
        (!payment || (day != null && account != 0L))

    FormSheet(
        title = title,
        confirmLabel = stringResource(R.string.confirm),
        confirmEnabled = ready,
        onConfirm = {
            onConfirm(action.copy(amountMinor = minor, name = name.trim(), date = day, repeat = repeat, accountId = account))
        },
        onDismiss = onDismiss,
        busy = saveState.saving,
        error = saveState.error,
    ) {
        if (what.isNotEmpty()) Text(what, style = MaterialTheme.typography.bodyMedium, color = cs.onSurfaceVariant)
        if (needsName) AppTextField(value = name, onValueChange = { name = it.take(40) }, label = stringResource(R.string.as_name))
        if (needsAmount) AmountField(amount, { amount = it })
        if (payment) {
            AppTextField(value = date, onValueChange = { date = it.take(10) }, label = stringResource(R.string.as_date))
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                RepeatPeriod.entries.forEach {
                    Pill(stringResource(AssistantText.repeat(it)), selected = repeat == it, onClick = { repeat = it })
                }
            }
            // Счёт не подставляется молча, если их несколько.
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                accounts.forEach {
                    Pill(it.account.displayName(), selected = account == it.account.id, onClick = { account = it.account.id })
                }
            }
        }
    }
}
