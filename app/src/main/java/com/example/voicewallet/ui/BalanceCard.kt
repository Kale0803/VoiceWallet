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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.voicewallet.R
import com.example.voicewallet.domain.CardLive
import com.example.voicewallet.domain.Money
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Что показывает карточка. */
data class BalanceData(val total: Long, val income: Long, val expense: Long, val live: CardLive = CardLive())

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
    showCaption: Boolean = true,
    /** Можно ли нажимать на сцену живой карточки. */
    interactive: Boolean = true,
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
            style.caption(data)?.takeIf { showCaption }?.let {
                Spacer(Modifier.height(2.dp))
                Row {
                    style.sticker(data)?.takeIf { style.stickerInCaption }?.let { sticker ->
                        Text(sticker, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clearAndSetSemantics { })
                        Spacer(Modifier.width(6.dp))
                    }
                    Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.88f))
                }
            }
            style.live?.let { kind ->
                Spacer(Modifier.height(10.dp))
                LiveStage(kind, data, hidden, ink, interactive)
            }
            Spacer(Modifier.height(if (style.live != null) 8.dp else 16.dp))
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
