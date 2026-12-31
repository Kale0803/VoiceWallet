package com.example.voicewallet.ui

import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.SelectableDates
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.CategoryGuess
import com.example.voicewallet.domain.CategoryNames
import com.example.voicewallet.domain.NEW_CATEGORY_KEY
import com.example.voicewallet.domain.Money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun DraftSheet(
    draft: Draft,
    accounts: List<AccountBalance>,
    onChange: ((Draft) -> Draft) -> Unit,
    onTypeChange: (TxType) -> Unit,
    onSave: () -> Unit,
    onCancel: () -> Unit,
    onDelete: (() -> Unit)?,
    saveState: SaveState = SaveState(),
    /** Такая же операция только что записана: предупреждаем, но не запрещаем. */
    repeat: Boolean = false,
) {
    val cs = MaterialTheme.colorScheme
    val currency = stringResource(R.string.currency_symbol)
    val amountValid = (Money.toMinor(draft.amount) ?: 0) > 0
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        if (draft.id == 0L && draft.amount.isEmpty()) {
            runCatching { focus.requestFocus() }
        }
    }

    val offset = remember(draft.timestamp) {
        val date = Instant.ofEpochMilli(draft.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
        ChronoUnit.DAYS.between(date, LocalDate.now()).toInt()
    }

    var pickDate by remember { mutableStateOf(false) }
    if (pickDate) {
        PastDatePicker(
            initialDaysAgo = offset,
            onDismiss = { pickDate = false },
            onPick = { days ->
                pickDate = false
                onChange { it.copy(timestamp = System.currentTimeMillis() - days * DAY_MS, dateQuestion = null) }
            },
        )
    }
    val showRepeat = repeat && !saveState.saving

    val columns = if (LocalConfiguration.current.screenWidthDp < 360) 3 else 4

    FormSheet(
        title = stringResource(if (draft.id == 0L) R.string.new_transaction else R.string.edit_transaction),
        confirmLabel = stringResource(if (showRepeat) R.string.save_again else R.string.save),
        confirmEnabled = amountValid && draft.accountId != 0L && draft.dateQuestion == null,
        onConfirm = onSave,
        onDismiss = onCancel,
        showCancel = false,
        busy = saveState.saving,
        error = saveState.error,
        extra = if (onDelete != null) {
            {
                TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.delete), color = appColors.expense)
                }
            }
        } else null,
    ) {
        draft.heard?.let {
            Text(
                stringResource(R.string.heard_phrase, it),
                style = MaterialTheme.typography.bodySmall,
                color = cs.onSurfaceVariant,
            )
        }
        listOfNotNull(
            draft.amountQuestion?.takeIf { !amountValid },
            draft.dateQuestion,
            stringResource(R.string.duplicate_warning).takeIf { showRepeat },
        ).forEach {
            Text(it, style = MaterialTheme.typography.bodyMedium, color = appColors.expense)
        }

        TypeToggle(draft.type, onTypeChange)

        AmountField(
            value = draft.amount,
            onValueChange = { v -> onChange { it.copy(amount = v) } },
            color = if (draft.type == TxType.INCOME) appColors.income else cs.onSurface,
            modifier = Modifier.focusRequester(focus),
        )

        draft.fx?.let { fx ->
            FxCard(
                quote = fx,
                amountText = draft.amount,
                onRate = { v ->
                    onChange {
                        val quote = fx.copy(rate = v, date = null, source = null)
                        it.copy(fx = quote, amount = quote.somMinor?.let(Money::plain).orEmpty())
                    }
                },
                onKeepAsSom = { onChange { it.copy(fx = null, amount = Money.plain(fx.foreignMinor)) } },
            )
        }

        // Описание
        TextField(
            value = draft.note,
            onValueChange = { v -> onChange { it.copy(note = v) } },
            placeholder = { Text(stringResource(R.string.note_hint)) },
            leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
            singleLine = true,
            shape = RoundedCornerShape(16.dp),
            colors = appFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )

        // Счёт: активные + (при редактировании) текущий счёт операции, даже если он в архиве
        FieldLabel(stringResource(R.string.account))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            val selectedId = draft.accountId.takeIf { it != 0L }
            accounts
                .filter { !it.account.isArchived || it.account.id == draft.accountId }
                .forEach { item ->
                    AccountPill(
                        item.account,
                        selected = item.account.id == selectedId,
                        onClick = { onChange { it.copy(accountId = item.account.id) } },
                    )
                }
        }

        if (draft.accountId == 0L) {
            Text(
                stringResource(R.string.choose_account),
                style = MaterialTheme.typography.bodySmall,
                color = appColors.expense,
            )
        }

        // Дата
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                0 to R.string.today,
                1 to R.string.yesterday,
                2 to R.string.day_before,
            ).forEach { (days, label) ->
                Pill(
                    stringResource(label),
                    selected = offset == days && draft.dateQuestion == null,
                    onClick = { onChange { it.copy(timestamp = System.currentTimeMillis() - days * DAY_MS, dateQuestion = null) } },
                )
            }
            if (offset !in 0..2) {
                Pill(
                    DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
                        .format(LocalDate.now().minusDays(offset.toLong())),
                    selected = draft.dateQuestion == null,
                    onClick = { onChange { it.copy(dateQuestion = null) } },
                )
            }
            Pill(stringResource(R.string.other_date), selected = false, onClick = { pickDate = true })
        }

        // Категория
        FieldLabel(stringResource(R.string.category))
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val proposed = draft.newCategory?.takeIf { it.type == draft.type }?.let {
                CategoryEntity(
                    id = NEW_CATEGORY_KEY, type = it.type, customName = "+ " + it.name, iconKey = it.iconKey,
                    colorArgb = it.colorArgb, isBuiltIn = false, isHidden = false, sortOrder = -1,
                )
            }
            (listOfNotNull(proposed) + LocalCategories.current.visible(draft.type, alsoInclude = draft.categoryKey)).chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { cat ->
                        CategoryTile(
                            category = cat,
                            selected = draft.categoryKey == cat.id,
                            onClick = {
                                onChange {
                                    it.copy(categoryKey = cat.id, categoryPicked = true, autoSource = if (cat.id == NEW_CATEGORY_KEY) CategoryGuess.Source.NEW else null)
                                }
                            },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }

        val new = draft.newCategory
        if (draft.categoryKey == NEW_CATEGORY_KEY && new != null) {
            AppTextField(
                value = new.name,
                onValueChange = { v ->
                    // Своё название: это уже не понятие из словаря.
                    onChange { it.copy(newCategory = new.copy(name = v.take(CategoryNames.MAX_LENGTH), conceptId = null), categoryPicked = true) }
                },
                label = stringResource(R.string.new_category_name),
            )
        }

        when (draft.autoSource) {
            CategoryGuess.Source.NEW -> AutoHint(R.string.auto_new)
            CategoryGuess.Source.HISTORY -> AutoHint(R.string.auto_history)
            CategoryGuess.Source.RULES -> AutoHint(R.string.auto_rules)
            CategoryGuess.Source.LLM -> AutoHint(R.string.auto_llm)
            CategoryGuess.Source.DEFAULT -> AutoHint(R.string.auto_default)
            null -> Unit
        }
    }
}

/** Только прошедшие дни и сегодня: будущих операций приложение не записывает. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PastDatePicker(initialDaysAgo: Int, onDismiss: () -> Unit, onPick: (Int) -> Unit) {
    val today = LocalDate.now()
    fun utcMillis(date: LocalDate) = date.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
    val state = rememberDatePickerState(
        initialSelectedDateMillis = utcMillis(today.minusDays(initialDaysAgo.toLong().coerceAtLeast(0))),
        selectableDates = object : SelectableDates {
            override fun isSelectableDate(utcTimeMillis: Long) = utcTimeMillis <= utcMillis(today)
            override fun isSelectableYear(year: Int) = year <= today.year
        },
    )
    DatePickerDialog(
        onDismissRequest = onDismiss,
        confirmButton = {
            TextButton(onClick = {
                val millis = state.selectedDateMillis ?: return@TextButton onDismiss()
                val date = Instant.ofEpochMilli(millis).atZone(ZoneOffset.UTC).toLocalDate()
                onPick(ChronoUnit.DAYS.between(date, today).toInt())
            }) { Text(stringResource(R.string.confirm)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(R.string.cancel)) } },
    ) {
        DatePicker(state = state)
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun CategoryTile(category: CategoryEntity, selected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val style = category.style()
    val source = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    val shape = RoundedCornerShape(16.dp)
    Column(
        modifier
            .pressScale(source, 0.94f)
            .clip(shape)
            .background(if (selected) style.color.copy(alpha = 0.14f) else Color.Transparent)
            .border(1.5.dp, if (selected) style.color else Color.Transparent, shape)
            .selectable(selected = selected, interactionSource = source, indication = indication, onClick = onClick)
            .padding(horizontal = 2.dp, vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CategoryIcon(category, size = 40.dp)
        Spacer(Modifier.height(6.dp))
        Text(
            category.title(),
            style = MaterialTheme.typography.labelSmall,
            textAlign = TextAlign.Center,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun AutoHint(res: Int) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(
            Icons.Rounded.AutoAwesome,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(16.dp),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            stringResource(res),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
