package com.example.voicewallet.ui

import android.content.Context
import android.hardware.SensorManager
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.voicewallet.R
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.launch

/**
 * Студия карточек: сверху большая настоящая карточка (её можно потрогать), ниже темы и миниатюры.
 * Нажатие на миниатюру только примеряет стиль, сохраняет его кнопка.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CardStudio(
    data: BalanceData,
    selected: CardStyle,
    onSelect: (CardStyle) -> Unit,
    onDismiss: () -> Unit,
    captions: Boolean,
    onCaptionsChange: (Boolean) -> Unit,
    hidden: Boolean = false,
    autoNoodle: Boolean = false,
    onAutoNoodleChange: (Boolean) -> Unit = {},
    tilt: Boolean = true,
    onTiltChange: (Boolean) -> Unit = {},
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        CardStudioContent(
            data, selected, onSelect = { onSelect(it); onDismiss() }, captions, onCaptionsChange, hidden,
            Modifier.fillMaxHeight(0.95f), autoNoodle, onAutoNoodleChange, tilt, onTiltChange,
        )
    }
}

@Composable
internal fun CardStudioContent(
    data: BalanceData,
    selected: CardStyle,
    onSelect: (CardStyle) -> Unit,
    captions: Boolean,
    onCaptionsChange: (Boolean) -> Unit,
    hidden: Boolean,
    modifier: Modifier = Modifier,
    autoNoodle: Boolean = false,
    onAutoNoodleChange: (Boolean) -> Unit = {},
    tilt: Boolean = true,
    onTiltChange: (Boolean) -> Unit = {},
) {
    var group by rememberSaveable { mutableStateOf(selected.group) }
    var tried by rememberSaveable { mutableStateOf(selected) }
    // Карусель листает все стили подряд, группа за группой.
    val ordered = remember { CardStyle.entries.sortedBy { it.group.ordinal } }
    val pager = rememberPagerState(initialPage = ordered.indexOf(tried)) { ordered.size }
    val scope = rememberCoroutineScope()
    LaunchedEffect(pager) {
        // Первое значение — уже выбранная страница: не сбиваем открытую пользователем группу.
        snapshotFlow { pager.settledPage }.drop(1).collect { page ->
            tried = ordered[page]
            group = ordered[page].group
        }
    }
    // На высоком экране предпросмотр закреплён, на низком прокручивается вместе со списком.
    val pinned = LocalConfiguration.current.screenHeightDp >= 780

    val preview: @Composable () -> Unit = {
        Column {
            HorizontalPager(state = pager, pageSpacing = 16.dp, verticalAlignment = Alignment.Top) { page ->
                val style = ordered[page]
                // В авто-режиме показываем выбор Noodle, пока не примеряют другой стиль.
                val shown = style.orAuto(autoNoodle && style == selected, data.live)
                BalanceCard(
                    data, shown, hidden = hidden, showCaption = captions,
                    // Соседние карточки во время пролистывания стоят неподвижно.
                    interactive = page == pager.currentPage,
                    tiltEnabled = tilt,
                    elevated = false,
                )
            }
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage - 1) } },
                    enabled = pager.currentPage > 0,
                ) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowLeft, stringResource(R.string.card_previous)) }
                Text(
                    stringResource(
                        R.string.card_position,
                        stringResource(ordered[pager.currentPage].title), pager.currentPage + 1, ordered.size,
                    ),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                IconButton(
                    onClick = { scope.launch { pager.animateScrollToPage(pager.currentPage + 1) } },
                    enabled = pager.currentPage < ordered.lastIndex,
                ) { Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, stringResource(R.string.card_next)) }
            }
            PrimaryButton(
                stringResource(if (tried == selected && !autoNoodle) R.string.card_selected else R.string.card_apply),
                onClick = { onSelect(tried) },
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    Column(modifier.padding(horizontal = 16.dp)) {
        Text(stringResource(R.string.card_style_title), style = MaterialTheme.typography.titleLarge)
        Spacer(Modifier.height(10.dp))
        if (pinned) {
            preview()
            Spacer(Modifier.height(10.dp))
        }
        LazyVerticalGrid(
            columns = GridCells.Fixed(2),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(bottom = 24.dp),
            modifier = Modifier.weight(1f),
        ) {
            if (!pinned) item(span = { GridItemSpan(maxLineSpan) }) { preview() }
            item(span = { GridItemSpan(maxLineSpan) }) {
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(CardGroup.entries.toList()) { g ->
                        Pill(stringResource(g.title), selected = g == group, onClick = { group = g })
                    }
                }
            }
            items(CardStyle.entries.filter { it.group == group }, key = { it.name }) { style ->
                StyleThumbnail(style, style == tried) {
                    tried = style
                    scope.launch { pager.scrollToPage(ordered.indexOf(style)) }
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(autoNoodle, role = Role.Switch, onValueChange = onAutoNoodleChange)
                        .padding(top = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.card_auto_noodle), style = MaterialTheme.typography.bodyLarge)
                        Text(
                            stringResource(
                                if (data.live.budgetLimit > 0) R.string.card_auto_noodle_hint else R.string.card_auto_noodle_no_budget,
                            ),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(checked = autoNoodle, onCheckedChange = null)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) {
                Row(
                    Modifier
                        .fillMaxWidth()
                        .toggleable(captions, role = Role.Switch, onValueChange = onCaptionsChange)
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(stringResource(R.string.card_captions), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                    Switch(checked = captions, onCheckedChange = null)
                }
            }
            item(span = { GridItemSpan(maxLineSpan) }) { TiltSwitch(tilt, onTiltChange) }
        }
    }
}

/** Выключатель наклона. Объясняет, что будет без датчика и при отключённых в телефоне анимациях. */
@Composable
private fun TiltSwitch(enabled: Boolean, onChange: (Boolean) -> Unit) {
    val context = LocalContext.current
    val hasSensor = remember {
        (context.getSystemService(Context.SENSOR_SERVICE) as? SensorManager)?.tiltSensor() != null
    }
    val animationsOn = systemAnimationsOn()
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(enabled, role = Role.Switch, onValueChange = onChange)
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f).padding(end = 12.dp)) {
            Text(stringResource(R.string.card_tilt), style = MaterialTheme.typography.bodyLarge)
            Text(
                stringResource(
                    when {
                        !animationsOn -> R.string.card_tilt_animations_off
                        !hasSensor -> R.string.card_tilt_no_sensor
                        else -> R.string.card_tilt_hint
                    },
                ),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Switch(checked = enabled, onCheckedChange = null)
    }
}

@Composable
private fun StyleThumbnail(style: CardStyle, chosen: Boolean, onClick: () -> Unit) {
    val isDark = appColors.isDark
    Column(Modifier.selectable(selected = chosen, role = Role.RadioButton, onClick = onClick)) {
        Box(
            Modifier
                .fillMaxWidth()
                .aspectRatio(1.7f)
                .clip(TileShape)
                .drawBehind { style.background(this, isDark) }
                .border(
                    if (chosen) 3.dp else 1.dp,
                    if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    TileShape,
                ),
        ) {
            style.skin?.let { skin ->
                Image(
                    painterResource(skin.art),
                    contentDescription = null,
                    contentScale = if (skin.framed) ContentScale.Fit else ContentScale.Crop,
                    alignment = Alignment.CenterEnd,
                    // Рамка целиком внутри миниатюры: скруглённые углы её не режут.
                    modifier = Modifier.matchParentSize().padding(if (skin.framed) 6.dp else 0.dp),
                )
                Box(
                    Modifier.matchParentSize().background(
                        Brush.verticalGradient(0.5f to Color.Transparent, 1f to Color.Black.copy(alpha = 0.7f)),
                    ),
                )
            }
            (style.emblem ?: style.sticker(BalanceData(1, 1, 0)))?.let {
                Text(it, fontSize = 28.sp, modifier = Modifier.align(Alignment.TopEnd).padding(8.dp).clearAndSetSemantics { })
            }
            Text(
                "1 250 " + stringResource(R.string.currency_symbol),
                style = MaterialTheme.typography.titleMedium,
                color = style.ink(isDark),
                modifier = Modifier.align(Alignment.BottomStart).padding(10.dp).clearAndSetSemantics { },
            )
        }
        Text(
            stringResource(style.title),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.padding(start = 4.dp, top = 4.dp),
        )
    }
}
