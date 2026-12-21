package com.example.voicewallet.ui

import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.CategoryGuess
import com.example.voicewallet.domain.Money
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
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
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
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

    ModalBottomSheet(
        onDismissRequest = onCancel,
        sheetState = sheetState,
        containerColor = cs.surfaceContainerLow,
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
    ) {
        Column(
            Modifier
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(
                stringResource(if (draft.id == 0L) R.string.new_transaction else R.string.edit_transaction),
                style = MaterialTheme.typography.titleLarge,
            )

            TypeToggle(draft.type, onTypeChange)

            // Сумма
            Surface(shape = RoundedCornerShape(20.dp), color = cs.surfaceContainer) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    BasicTextField(
                        value = draft.amount,
                        onValueChange = { v ->
                            onChange { it.copy(amount = v.filter { c -> c.isDigit() || c == '.' || c == ',' }) }
                        },
                        textStyle = MaterialTheme.typography.displaySmall.copy(color = cs.onSurface),
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        singleLine = true,
                        cursorBrush = SolidColor(cs.primary),
                        modifier = Modifier
                            .weight(1f)
                            .focusRequester(focus),
                        decorationBox = { inner ->
                            if (draft.amount.isEmpty()) {
                                Text(
                                    "0",
                                    style = MaterialTheme.typography.displaySmall,
                                    color = cs.onSurfaceVariant.copy(alpha = 0.4f),
                                )
                            }
                            inner()
                        },
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        currency,
                        style = MaterialTheme.typography.titleLarge,
                        color = cs.onSurfaceVariant,
                    )
                }
            }

            // Описание
            TextField(
                value = draft.note,
                onValueChange = { v -> onChange { it.copy(note = v) } },
                placeholder = { Text(stringResource(R.string.note_hint)) },
                leadingIcon = { Icon(Icons.Rounded.Edit, contentDescription = null) },
                singleLine = true,
                shape = RoundedCornerShape(16.dp),
                colors = TextFieldDefaults.colors(
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedContainerColor = cs.surfaceContainer,
                    unfocusedContainerColor = cs.surfaceContainer,
                ),
                modifier = Modifier.fillMaxWidth(),
            )

            // Счёт: активные + (при редактировании) текущий счёт операции, даже если он в архиве
            Text(
                stringResource(R.string.account),
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                val selectedId = draft.accountId.takeIf { it != 0L }
                accounts
                    .filter { !it.account.isArchived || it.account.id == draft.accountId }
                    .forEach { item ->
                        FilterChip(
                            selected = item.account.id == selectedId,
                            onClick = { onChange { it.copy(accountId = item.account.id) } },
                            label = { Text(item.account.displayName()) },
                        )
                    }
            }

            if (draft.accountId == 0L) {
                Text(
                    stringResource(R.string.choose_account),
                    style = MaterialTheme.typography.bodySmall,
                    color = cs.error,
                )
            }

            // Дата
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(
                    0 to R.string.today,
                    1 to R.string.yesterday,
                    2 to R.string.day_before,
                ).forEach { (days, label) ->
                    FilterChip(
                        selected = offset == days,
                        onClick = {
                            onChange { it.copy(timestamp = System.currentTimeMillis() - days * DAY_MS) }
                        },
                        label = { Text(stringResource(label)) },
                    )
                }
                if (offset !in 0..2) {
                    FilterChip(
                        selected = true,
                        onClick = {},
                        label = {
                            Text(
                                DateTimeFormatter.ofPattern("d MMM yyyy", Locale.getDefault())
                                    .format(LocalDate.now().minusDays(offset.toLong())),
                            )
                        },
                    )
                }
            }

            // Категория
            Text(
                stringResource(R.string.category),
                style = MaterialTheme.typography.labelLarge,
                color = cs.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                LocalCategories.current.visible(draft.type, alsoInclude = draft.categoryKey).forEach { cat ->
                    CategoryChip(
                        category = cat,
                        selected = draft.categoryKey == cat.id,
                        onClick = { onChange { it.copy(categoryKey = cat.id, autoSource = null) } },
                    )
                }
            }

            when (draft.autoSource) {
                CategoryGuess.Source.HISTORY -> AutoHint(R.string.auto_history)
                CategoryGuess.Source.RULES -> AutoHint(R.string.auto_rules)
                CategoryGuess.Source.LLM -> AutoHint(R.string.auto_llm)
                CategoryGuess.Source.DEFAULT -> AutoHint(R.string.auto_default)
                null -> Unit
            }

            Button(
                onClick = onSave,
                enabled = amountValid && draft.accountId != 0L,
                shape = RoundedCornerShape(18.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(56.dp),
            ) {
                Text(stringResource(R.string.save), style = MaterialTheme.typography.titleMedium)
            }

            if (onDelete != null) {
                TextButton(onClick = onDelete, modifier = Modifier.fillMaxWidth()) {
                    Text(stringResource(R.string.delete), color = cs.error)
                }
            }
        }
    }
}

@Composable
private fun CategoryChip(category: CategoryEntity, selected: Boolean, onClick: () -> Unit) {
    val style = category.style()
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (selected) style.color.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainer,
        border = if (selected) BorderStroke(1.5.dp, style.color) else null,
    ) {
        Row(
            Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(style.icon, contentDescription = null, tint = style.color, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(category.title(), style = MaterialTheme.typography.labelLarge)
        }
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
