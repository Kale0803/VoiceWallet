package com.example.voicewallet.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.voicewallet.R
import com.example.voicewallet.domain.Money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Что показывает карточка. */
data class BalanceData(val total: Long, val income: Long, val expense: Long)

/**
 * Главная карточка «Общий баланс» в выбранном стиле.
 * [onChangeStyle] != null — есть кнопка выбора стиля (и долгое нажатие); null — это превью.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BalanceCard(
    data: BalanceData,
    style: CardStyle,
    modifier: Modifier = Modifier,
    onChangeStyle: (() -> Unit)? = null,
    onClick: (() -> Unit)? = null,
    /** Включено «скрывать баланс»: суммы заменяются точками, пока не нажмут на глаз. */
    hidden: Boolean = false,
    onToggleHidden: (() -> Unit)? = null,
    /** Низ карточки. null — доходы и расходы за месяц (главная); на «Счетах» — наличные и банки. */
    footer: (@Composable (ink: Color) -> Unit)? = null,
) {
    val currency = stringResource(R.string.currency_symbol)
    val month = remember { DateTimeFormatter.ofPattern("LLL", Locale.getDefault()).format(LocalDate.now()) }
    val isDark = appColors.isDark
    val ink = style.ink(isDark)
    val muted = style.muted(isDark)
    val shadowColor = style.colors(isDark).last()
    val narrow = isNarrowScreen()
    val shape = HeroShape
    // На узком экране с крупным шрифтом две плитки в ряд обрезали бы суммы: ставим их друг под другом.
    val stacked = stackBalanceTiles()
    val gesture = if (onChangeStyle != null || onClick != null) {
        Modifier.combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onLongClick = onChangeStyle,
            onClick = { onClick?.invoke() },
        )
    } else Modifier
    Box(
        modifier
            .fillMaxWidth()
            .shadow(18.dp, shape, clip = false, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .drawBehind { style.background(this, isDark) }
            .then(if (style.outlined) Modifier.border(1.dp, ink.copy(alpha = 0.16f), shape) else Modifier)
            .then(gesture),
    ) {
        style.sticker(data)?.takeUnless { style.stickerInCaption }?.let { sticker ->
            // Крупный «стикер» за цифрами: украшение, экранному диктору он не нужен.
            Text(
                sticker,
                fontSize = 62.sp,
                // Ниже кнопки выбора стиля и выше плиток доходов и расходов.
                modifier = Modifier.align(Alignment.TopEnd).padding(top = 52.dp, end = 18.dp).clearAndSetSemantics { },
            )
        }
        Column(Modifier.padding(22.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.total_balance),
                    style = MaterialTheme.typography.labelLarge,
                    color = muted,
                    modifier = Modifier.weight(1f),
                )
                Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (onToggleHidden != null) {
                            IconButton(onClick = onToggleHidden, modifier = Modifier.requiredSize(48.dp)) {
                                Icon(
                                    if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                    stringResource(R.string.security_hide_balances),
                                    tint = muted,
                                )
                            }
                        }
                        if (onChangeStyle != null) {
                            IconButton(onClick = onChangeStyle, modifier = Modifier.requiredSize(48.dp)) {
                                Icon(Icons.Rounded.Palette, stringResource(R.string.card_style_title), tint = muted)
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(4.dp))
            AnimatedMoney(
                minor = data.total,
                style = MaterialTheme.typography.displayMedium,
                color = ink,
                suffix = " $currency",
                hidden = hidden,
            )
            style.caption(data)?.let {
                Spacer(Modifier.height(2.dp))
                Row {
                    style.sticker(data)?.takeIf { style.stickerInCaption }?.let { sticker ->
                        Text(sticker, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clearAndSetSemantics { })
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.88f))
                }
            }
            Spacer(Modifier.height(16.dp))
            if (footer != null) {
                footer(ink)
            } else {
                BalanceTiles(stacked) { tile ->
                    MonthTile(
                        Icons.Rounded.ArrowDownward, style.incomeTint(isDark), ink,
                        if (narrow) stringResource(R.string.income) else "${stringResource(R.string.income)} · $month",
                        if (hidden) Money.MASK else "+${Money.format(data.income)}", tile,
                    )
                    MonthTile(
                        Icons.Rounded.ArrowUpward, style.expenseTint(isDark), ink,
                        if (narrow) stringResource(R.string.expense) else "${stringResource(R.string.expense)} · $month",
                        if (hidden) Money.MASK else "−${Money.format(data.expense)}", tile,
                    )
                }
            }
        }
    }
}

@Composable
private fun stackBalanceTiles(): Boolean {
    val config = LocalConfiguration.current
    return config.fontScale >= 1.3f && config.screenWidthDp < 420
}

/** Две плитки внизу карточки: в ряд, а если не помещаются — столбиком. */
@Composable
internal fun BalanceTiles(stacked: Boolean = stackBalanceTiles(), content: @Composable (Modifier) -> Unit) {
    if (stacked) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { content(Modifier.fillMaxWidth()) }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { content(Modifier.weight(1f)) }
    }
}

/** Полупрозрачная плитка внутри карточки. */
@Composable
internal fun MonthTile(icon: ImageVector, tint: Color, ink: Color, label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier
            .clip(TileShape)
            .background(ink.copy(alpha = 0.11f))
            .padding(horizontal = 12.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(14.dp))
            Spacer(Modifier.width(6.dp))
            Text(label, style = MaterialTheme.typography.labelMedium, color = ink.copy(alpha = 0.78f), maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.height(2.dp))
        Text(value, style = MaterialTheme.typography.titleMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Выбор стиля: вкладки по темам, под ними карточки с настоящими цифрами. Нажатие сразу применяет. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardStyleSheet(
    data: BalanceData,
    selected: CardStyle,
    onSelect: (CardStyle) -> Unit,
    onDismiss: () -> Unit,
    hidden: Boolean = false,
) {
    var group by remember { mutableStateOf(selected.group) }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Column(Modifier.fillMaxHeight(0.92f)) {
            Text(
                stringResource(R.string.card_style_title),
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.padding(horizontal = 20.dp),
            )
            Spacer(Modifier.height(12.dp))
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 20.dp),
            ) {
                items(CardGroup.entries.toList()) { g ->
                    Pill(stringResource(g.title), selected = g == group, onClick = { group = g })
                }
            }
            Spacer(Modifier.height(14.dp))
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(18.dp),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            ) {
                items(CardStyle.entries.filter { it.group == group }, key = { it.name }) { style ->
                    Column {
                        BalanceCard(
                            data,
                            style,
                            hidden = hidden,
                            modifier = Modifier
                                .then(
                                    if (style == selected) {
                                        Modifier.border(3.dp, MaterialTheme.colorScheme.primary, HeroShape)
                                    } else Modifier
                                )
                                .semantics { this.selected = style == selected },
                            onClick = { onSelect(style); onDismiss() },
                        )
                        Text(
                            stringResource(style.title),
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(start = 8.dp, top = 6.dp),
                        )
                    }
                }
            }
        }
    }
}
