package com.example.voicewallet.ui

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Event
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import com.example.voicewallet.data.OccurrenceStatus
import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.RecurringInput
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.Forecast
import com.example.voicewallet.domain.ForecastHorizon
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.OpResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import kotlin.math.abs

private const val SHOWN_EVENTS = 20

@Composable
private fun dateText(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM).withLocale(LocalConfiguration.current.locales[0]))

@Composable
private fun money(minor: Long): String = "${Money.format(minor)} ${stringResource(R.string.currency_symbol)}"

@Composable
private fun signed(type: TxType, minor: Long): String = (if (type == TxType.INCOME) "+" else "−") + money(minor)

@Composable
private fun periodName(p: RepeatPeriod): String = stringResource(
    when (p) {
        RepeatPeriod.ONCE -> R.string.rp_once
        RepeatPeriod.DAILY -> R.string.rp_daily
        RepeatPeriod.WEEKLY -> R.string.rp_weekly
        RepeatPeriod.MONTHLY -> R.string.rp_monthly
        RepeatPeriod.YEARLY -> R.string.rp_yearly
    }
)

@Composable
private fun scheduleError(e: FinanceError): String = stringResource(
    when (e) {
        FinanceError.INVALID_AMOUNT -> R.string.err_amount
        FinanceError.BLANK_NAME -> R.string.name_required
        FinanceError.ACCOUNT_ARCHIVED -> R.string.err_account_archived
        FinanceError.ALREADY_RECORDED -> R.string.rp_err_recorded
        FinanceError.NOT_DUE -> R.string.rp_err_not_due
        else -> R.string.err_generic
    }
)

/** Раздел «Планы»: прогноз и регулярные платежи. */
@Composable
fun PlansPane(vm: MainViewModel, padding: PaddingValues) {
    var page by rememberSaveable { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<RecurringEntity?>(null) }
    var creating by remember { mutableStateOf(false) }
    var confirming by remember { mutableStateOf<RecurringEntity?>(null) }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Pill(stringResource(R.string.fc_title), selected = page == 0, onClick = { page = 0 })
            Pill(stringResource(R.string.rp_title), selected = page == 1, onClick = { page = 1 })
        }
        val content = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = padding.calculateBottomPadding() + 24.dp)
        if (page == 0) ForecastList(vm, content, onAdd = { page = 1; creating = true })
        else PaymentList(vm, content, onAdd = { creating = true }, onEdit = { editing = it }, onConfirm = { confirming = it })
    }

    if (creating) ScheduleForm(vm, null, onDismiss = { creating = false })
    editing?.let { ScheduleForm(vm, it, onDismiss = { editing = null }) }
    confirming?.let { ConfirmForm(vm, it, onDismiss = { confirming = null }) }
}

// ---------------------------------------------------------------- прогноз

@Composable
private fun ForecastList(vm: MainViewModel, padding: PaddingValues, onAdd: () -> Unit) {
    val forecast by vm.forecast.collectAsStateWithLifecycle()
    val horizon by vm.horizon.collectAsStateWithLifecycle()
    val goals by vm.goals.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        item {
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                ForecastHorizon.entries.forEach { h ->
                    Pill(
                        stringResource(
                            when (h) {
                                ForecastHorizon.MONTH_END -> R.string.fc_month_end
                                ForecastHorizon.DAYS_30 -> R.string.fc_30
                                ForecastHorizon.DAYS_90 -> R.string.fc_90
                                ForecastHorizon.YEAR -> R.string.fc_year
                            }
                        ),
                        selected = horizon == h,
                        onClick = { vm.setHorizon(h) },
                    )
                }
            }
        }
        val f = forecast ?: return@LazyColumn
        item {
            AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(stringResource(R.string.fc_actual), style = MaterialTheme.typography.labelLarge, color = cs.onSurfaceVariant)
                Text(money(f.startMinor), style = MaterialTheme.typography.headlineSmall)
                Text(stringResource(R.string.fc_actual_note), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
        if (!f.hasData) {
            item {
                EmptyBlock(
                    icon = Icons.Rounded.Event,
                    title = stringResource(R.string.fc_no_data),
                    subtitle = stringResource(R.string.fc_no_data_sub),
                    actionLabel = stringResource(R.string.rp_add),
                    onAction = onAdd,
                )
            }
        } else {
            item {
                AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text(
                        stringResource(R.string.fc_forecast_until, dateText(f.endDate)),
                        style = MaterialTheme.typography.labelLarge,
                        color = cs.primary,
                    )
                    Line(stringResource(R.string.fc_income), "+" + money(f.incomeMinor))
                    Line(stringResource(R.string.fc_expense), "−" + money(f.expenseMinor))
                    Line(stringResource(R.string.fc_balance), "≈ " + money(f.endMinor), big = true, negative = f.endMinor < 0)
                }
            }
        }
        item {
            AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.fc_factors), style = MaterialTheme.typography.titleMedium)
                Factors(f, goals.sumOf { it.savedMinor })
            }
        }
        if (f.hasData) {
            item { SectionHeader(stringResource(R.string.fc_expected)) }
            item {
                AppCard(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    f.events.take(SHOWN_EVENTS).forEach { e ->
                        val day = if (e.overdue) stringResource(R.string.rp_overdue) else dateText(e.date)
                        Line("$day · ${e.schedule.title}", signed(e.schedule.type, e.schedule.amountMinor))
                    }
                    if (f.events.size > SHOWN_EVENTS) {
                        Text(
                            stringResource(R.string.fc_more, f.events.size - SHOWN_EVENTS),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun Factors(f: Forecast, inGoals: Long) {
    @Composable
    fun factor(text: String, warn: Boolean = false) =
        Text("• $text", style = MaterialTheme.typography.bodyMedium, color = if (warn) appColors.expense else MaterialTheme.colorScheme.onSurface)

    // Самые крупные составляющие: расписание, сколько раз и на какую сумму.
    f.events.groupBy { it.schedule.id }.values
        .sortedByDescending { it.size * it.first().schedule.amountMinor }
        .take(5)
        .forEach { group ->
            val s = group.first().schedule
            factor("${s.title}: ${group.size} × ${money(s.amountMinor)} = ${signed(s.type, group.size * s.amountMinor)}")
        }
    f.negativeFrom?.let { factor(stringResource(R.string.fc_negative, dateText(it)), warn = true) }
    f.lowestDate?.let { factor(stringResource(R.string.fc_lowest, money(f.lowestMinor), dateText(it))) }
    if (f.overdueCount > 0) factor(stringResource(R.string.fc_overdue, f.overdueCount), warn = true)
    if (f.hasData && f.noIncome) factor(stringResource(R.string.fc_no_income))
    if (f.hasData && f.noExpense) factor(stringResource(R.string.fc_no_expense))
    if (f.pausedCount > 0) factor(stringResource(R.string.fc_paused, f.pausedCount))
    if (f.archivedCount > 0) factor(stringResource(R.string.fc_archived, f.archivedCount))
    if (f.noOperations) factor(stringResource(R.string.fc_no_operations))
    if (inGoals > 0) factor(stringResource(R.string.fc_goals, money(inGoals)))
    val perDay = f.otherPerDayMinor
    if (perDay == null) {
        factor(stringResource(R.string.fc_short_history))
    } else if (perDay > 0) {
        factor(stringResource(R.string.fc_other_spend, money(perDay)))
        if (f.hasData) {
            val days = java.time.temporal.ChronoUnit.DAYS.between(LocalDate.now(), f.endDate).coerceAtLeast(0)
            factor(stringResource(R.string.fc_with_other, money(f.endMinor - perDay * days)))
        }
    }
}

@Composable
private fun Line(label: String, value: String, big: Boolean = false, negative: Boolean = false) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            value,
            style = if (big) MaterialTheme.typography.titleLarge else MaterialTheme.typography.titleSmall,
            color = if (negative) appColors.expense else MaterialTheme.colorScheme.onSurface,
        )
    }
}

// ---------------------------------------------------------------- регулярные платежи

@Composable
private fun PaymentList(
    vm: MainViewModel,
    padding: PaddingValues,
    onAdd: () -> Unit,
    onEdit: (RecurringEntity) -> Unit,
    onConfirm: (RecurringEntity) -> Unit,
) {
    val items by vm.recurring.collectAsStateWithLifecycle()
    val done by vm.occurrences.collectAsStateWithLifecycle()
    val txs by vm.transactions.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val cs = MaterialTheme.colorScheme

    LazyColumn(Modifier.fillMaxSize(), contentPadding = padding, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (items.isEmpty()) {
            item {
                EmptyBlock(
                    icon = Icons.Rounded.Event,
                    title = stringResource(R.string.rp_none),
                    subtitle = stringResource(R.string.rp_rule),
                    actionLabel = stringResource(R.string.rp_add),
                    onAction = onAdd,
                )
            }
        }
        items(items, key = { it.id }) { s ->
            val next = LocalDate.ofEpochDay(s.nextDay)
            val finished = s.period == RepeatPeriod.ONCE && done.any { o ->
                o.scheduleId == s.id && o.dueDay == s.nextDay &&
                    (o.status == OccurrenceStatus.SKIPPED || txs.any { it.id == o.transactionId })
            }
            val due = s.isEnabled && s.nextDay <= today.toEpochDay()
            AppCard(Modifier.fillMaxWidth(), onClick = { onEdit(s) }, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CategoryIcon(LocalCategories.current.resolve(s.categoryKey), size = 40.dp)
                    Column(Modifier.weight(1f).padding(horizontal = 12.dp)) {
                        Text(s.title, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${periodName(s.period)} · ${signed(s.type, s.amountMinor)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                        )
                    }
                    if (!finished) {
                        val label = stringResource(R.string.rp_schedule_on, s.title)
                        Switch(
                            checked = s.isEnabled,
                            onCheckedChange = { vm.setRecurringEnabled(s.id, it) },
                            modifier = Modifier.semantics { contentDescription = label },
                        )
                    }
                }
                Text(
                    when {
                        finished -> stringResource(R.string.rp_done)
                        !s.isEnabled -> stringResource(R.string.rp_paused)
                        s.nextDay < today.toEpochDay() -> stringResource(R.string.rp_overdue_since, dateText(next))
                        else -> stringResource(R.string.rp_next, dateText(next))
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = if (due) appColors.expense else cs.onSurfaceVariant,
                )
                if (due) {
                    PrimaryButton(stringResource(R.string.rp_confirm), onClick = { onConfirm(s) }, modifier = Modifier.fillMaxWidth())
                }
            }
        }
        if (items.isNotEmpty()) {
            item {
                SecondaryButton(stringResource(R.string.rp_add), onClick = onAdd, modifier = Modifier.fillMaxWidth(), icon = Icons.Rounded.Add)
            }
            item {
                Text(stringResource(R.string.rp_rule), style = MaterialTheme.typography.bodySmall, color = cs.onSurfaceVariant)
            }
        }
    }
}

/** Подтверждение одной даты: записать операцию или пропустить. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ConfirmForm(vm: MainViewModel, s: RecurringEntity, onDismiss: () -> Unit) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val txs by vm.transactions.collectAsStateWithLifecycle()
    val done by vm.occurrences.collectAsStateWithLifecycle()
    val active = accounts.filter { !it.account.isArchived }
    var accountId by remember { mutableStateOf(s.accountId) }
    var text by remember { mutableStateOf(Money.plain(s.amountMinor)) }
    var error by remember { mutableStateOf<FinanceError?>(null) }
    var busy by remember { mutableStateOf(false) }
    val minor = Money.toMinor(text)
    val due = LocalDate.ofEpochDay(s.nextDay)
    // Похожая операция, внесённая вручную рядом с датой платежа: предупреждаем, чтобы не записать дважды.
    val similar = remember(txs, done, minor, accountId) {
        val linked = done.mapNotNull { it.transactionId }.toSet()
        val zone = ZoneId.systemDefault()
        txs.firstOrNull {
            it.id !in linked && it.type == s.type && it.amountMinor == minor && it.categoryKey == s.categoryKey &&
                it.accountId == accountId &&
                abs(Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate().toEpochDay() - s.nextDay) <= 3
        }
    }
    FormSheet(
        title = s.title,
        confirmLabel = stringResource(R.string.rp_record),
        confirmEnabled = minor != null && minor > 0 && active.any { it.account.id == accountId },
        onConfirm = {
            busy = true
            vm.recordRecurring(s.id, s.nextDay, minor!!, accountId) { res ->
                busy = false
                if (res is OpResult.Err) error = res.error else onDismiss()
            }
        },
        onDismiss = onDismiss,
        busy = busy,
        extra = {
            TextButton(
                enabled = !busy,
                onClick = {
                    busy = true
                    vm.skipRecurring(s.id, s.nextDay) { res ->
                        busy = false
                        if (res is OpResult.Err) error = res.error else onDismiss()
                    }
                },
                modifier = Modifier.fillMaxWidth(),
            ) { Text(stringResource(R.string.rp_skip)) }
        },
    ) {
        Text(stringResource(R.string.rp_due_date, dateText(due)))
        if (similar != null) Text(stringResource(R.string.rp_similar), color = appColors.expense)
        AppTextField(
            value = text,
            onValueChange = { text = amountInput(it) },
            label = stringResource(R.string.amount),
            keyboardType = KeyboardType.Decimal,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            active.forEach { a ->
                Pill(a.account.displayName(), selected = accountId == a.account.id, onClick = { accountId = a.account.id })
            }
        }
        error?.let { Text(scheduleError(it), color = MaterialTheme.colorScheme.error) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScheduleForm(vm: MainViewModel, existing: RecurringEntity?, onDismiss: () -> Unit) {
    val accounts by vm.accounts.collectAsStateWithLifecycle()
    val today by vm.today.collectAsStateWithLifecycle()
    val catalog = LocalCategories.current
    var type by remember { mutableStateOf(existing?.type ?: TxType.EXPENSE) }
    var title by remember { mutableStateOf(existing?.title.orEmpty()) }
    var amount by remember { mutableStateOf(existing?.let { Money.plain(it.amountMinor) }.orEmpty()) }
    var categoryId by remember { mutableStateOf(existing?.categoryKey) }
    // Счёт не подставляется молча.
    var accountId by remember { mutableStateOf(existing?.accountId) }
    var period by remember { mutableStateOf(existing?.period ?: RepeatPeriod.MONTHLY) }
    var date by remember { mutableStateOf(existing?.let { LocalDate.ofEpochDay(it.nextDay) } ?: today) }
    var picking by remember { mutableStateOf(false) }
    var deleting by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<FinanceError?>(null) }
    var busy by remember { mutableStateOf(false) }
    val minor = Money.toMinor(amount)
    val categories = catalog.visible(type, alsoInclude = categoryId)

    FormSheet(
        title = stringResource(if (existing == null) R.string.rp_add else R.string.rp_edit),
        confirmLabel = stringResource(R.string.save),
        confirmEnabled = title.isNotBlank() && minor != null && minor > 0 && accountId != null &&
            categories.any { it.id == categoryId },
        onConfirm = {
            busy = true
            vm.saveRecurring(
                RecurringInput(existing?.id ?: 0, type, minor!!, categoryId!!, title, accountId!!, period, date)
            ) { res ->
                busy = false
                if (res is OpResult.Err) error = res.error else onDismiss()
            }
        },
        onDismiss = onDismiss,
        busy = busy,
        extra = existing?.let {
            {
                TextButton(
                    onClick = { if (deleting) { vm.deleteRecurring(it.id); onDismiss() } else deleting = true },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Text(stringResource(if (deleting) R.string.rp_delete_confirm else R.string.delete), color = appColors.expense)
                }
            }
        },
    ) {
        TypeToggle(type, { type = it; categoryId = null })
        AppTextField(value = title, onValueChange = { title = it }, label = stringResource(R.string.rp_name))
        AppTextField(
            value = amount,
            onValueChange = { amount = amountInput(it) },
            label = stringResource(R.string.amount),
            keyboardType = KeyboardType.Decimal,
        )
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            categories.forEach { c -> Pill(c.title(), selected = categoryId == c.id, onClick = { categoryId = c.id }) }
        }
        Text(stringResource(R.string.rp_account), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            accounts.filter { !it.account.isArchived }.forEach { a ->
                Pill(a.account.displayName(), selected = accountId == a.account.id, onClick = { accountId = a.account.id })
            }
        }
        Text(stringResource(R.string.rp_repeat), style = MaterialTheme.typography.labelLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            RepeatPeriod.entries.forEach { p -> Pill(periodName(p), selected = period == p, onClick = { period = p }) }
        }
        SecondaryButton(
            stringResource(R.string.rp_next, dateText(date)),
            onClick = { picking = true },
            modifier = Modifier.fillMaxWidth(),
        )
        if ((period == RepeatPeriod.MONTHLY && date.dayOfMonth > 28) ||
            (period == RepeatPeriod.YEARLY && date.monthValue == 2 && date.dayOfMonth == 29)
        ) {
            Text(stringResource(R.string.rp_short_month), style = MaterialTheme.typography.bodySmall)
        }
        error?.let { Text(scheduleError(it), color = MaterialTheme.colorScheme.error) }
    }
    if (picking) {
        ScheduleDatePicker(date, earliest = today.minusDays(31), onDismiss = { picking = false }) {
            picking = false
            date = it
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ScheduleDatePicker(initial: LocalDate, earliest: LocalDate, onDismiss: () -> Unit, onPick: (LocalDate) -> Unit) {
    fun utcMillis(date: LocalDate) = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val latest = LocalDate.now().plusYears(10)
    val state = rememberDatePickerState(
        initialSelectedDateMillis = utcMillis(initial),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis in utcMillis(earliest)..utcMillis(latest)
            override fun isSelectableYear(year: Int) = year in earliest.year..latest.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis ?: return@TextButton onDismiss()
                onPick(Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate())
            }) { Text(stringResource(R.string.confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state = state)
    }
}

/** Напоминание на главной: есть платежи, которые ждут решения. */
@Composable
internal fun DuePaymentsAlert(count: Int, onClick: () -> Unit) {
    AppCard(Modifier.fillMaxWidth(), onClick = onClick, contentPadding = PaddingValues(14.dp)) {
        Text(stringResource(R.string.rp_due_alert, count), style = MaterialTheme.typography.titleSmall)
    }
}
