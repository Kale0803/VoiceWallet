package com.example.voicewallet.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Flip
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.domain.CardBudget
import com.example.voicewallet.domain.CardBudgetState
import com.example.voicewallet.domain.CardLive
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.NoodleMood
import com.example.voicewallet.domain.budget
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

/** Что показывает карточка. [parts] != null — карточку можно перевернуть и увидеть, где лежат деньги. */
data class BalanceData(
    val total: Long,
    val income: Long,
    val expense: Long,
    val live: CardLive = CardLive(),
    val parts: BalanceParts? = null,
)

/** Разбивка общего баланса по действующим счетам, в порядке пользователя. */
data class BalanceParts(val accounts: List<AccountBalance>)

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
    /** Можно ли нажимать на сцену живой карточки и на Noodle, переворачивать и наклонять. */
    interactive: Boolean = true,
    /** Наклон за движением телефона; выключается в студии карточек. */
    tiltEnabled: Boolean = true,
    /** Тень под карточкой. В карусели студии выключена: пейджер обрезал бы её прямоугольником. */
    elevated: Boolean = true,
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
    val skin = style.skin
    val pad = if (skin != null && LocalConfiguration.current.screenWidthDp <= 360) 14.dp else 22.dp
    val haptic = LocalHapticFeedback.current

    var flipped by rememberSaveable { mutableStateOf(false) }
    val canFlip = data.parts != null && interactive
    val turn by animateFloatAsState(if (flipped && canFlip) 180f else 0f, tween(500), label = "flip")
    val showBack = turn > 90f

    val animated = skin != null && interactive && systemAnimationsOn()
    // Наклон есть у всех стилей; бесконечные эффекты — только у скинов.
    val tilting = tiltEnabled && interactive && systemAnimationsOn()
    val tilt = rememberTilt(tilting)

    // Tap-Noodle: кот подпрыгивает, а подпись меняется по кругу.
    var taps by rememberSaveable(style) { mutableIntStateOf(0) }
    val bounce = remember { Animatable(1f) }
    LaunchedEffect(taps) {
        if (taps > 0) {
            bounce.animateTo(1.08f, spring(stiffness = Spring.StiffnessMedium))
            bounce.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
        }
    }

    // Пружинные цифры «монолита»: вздрагивают при изменении суммы.
    val digits = remember { Animatable(1f) }
    var seenTotal by remember { mutableLongStateOf(data.total) }
    LaunchedEffect(data.total) {
        if (data.total != seenTotal && style == CardStyle.SWISS_MONOLITH) {
            digits.snapTo(1.08f)
            digits.animateTo(1f, spring(dampingRatio = Spring.DampingRatioHighBouncy))
        }
        seenTotal = data.total
    }

    // Нажатие на карточку переворачивает её; свой onClick, если задан, главнее.
    val flipLabel = stringResource(if (flipped) R.string.card_flip_back else R.string.card_flip_details)
    val gesture = if (onChangeStyle != null || onClick != null || canFlip) {
        Modifier.cancelClickOnSideDrag().combinedClickable(
            interactionSource = remember { MutableInteractionSource() },
            indication = null,
            onClickLabel = flipLabel.takeIf { canFlip && onClick == null },
            onLongClick = onChangeStyle,
            onClick = {
                if (onClick != null) {
                    onClick()
                } else if (canFlip) {
                    haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    flipped = !flipped
                }
            },
        )
    } else Modifier

    Box(
        modifier
            .fillMaxWidth()
            .then(if (tilting && !tilt.hasSensor) Modifier.fingerTilt(tilt.offset) else Modifier)
            .graphicsLayer {
                cameraDistance = 14f * density
                // Во второй половине поворота разворачиваем обратно, чтобы оборот не был зеркальным.
                val flip = if (turn > 90f) turn - 180f else turn
                rotationY = flip + tilt.offset.value.x * TILT_DEGREES
                rotationX = -tilt.offset.value.y * TILT_DEGREES
            }
            .shadow(if (elevated) 18.dp else 0.dp, shape, clip = false, ambientColor = shadowColor, spotColor = shadowColor)
            .clip(shape)
            .drawBehind { style.background(this, isDark) }
            .then(
                when {
                    skin != null -> Modifier.border(1.dp, skin.accent.copy(alpha = 0.45f), shape)
                    style.outlined -> Modifier.border(1.dp, ink.copy(alpha = 0.16f), shape)
                    else -> Modifier
                },
            )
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
        // Лицевая сторона остаётся в разметке и под оборотом: высота карточки не прыгает.
        Column(if (showBack) Modifier.alpha(0f).clearAndSetSemantics { } else Modifier) {
            val artHeight = when {
                skin == null -> Modifier
                skin.framed -> {
                    val art = painterResource(skin.art).intrinsicSize
                    Modifier.clipToBounds().minHeightForArt(art.width / art.height, ART_INSET)
                }
                else -> Modifier.clipToBounds().minHeightForWidth(2f)
            }
            // Текст на картинке с рамкой отступает дальше, чтобы не лечь на орнамент.
            val textPad = maxOf(pad, skin?.framePadding ?: pad)
            Box(Modifier.fillMaxWidth().then(artHeight)) {
                if (skin != null) {
                    SkinArtLayers(skin, style.colors.first(), animated, tilt.offset) { bounce.value }
                }
                Column(Modifier.fillMaxWidth().padding(start = textPad, top = textPad, end = textPad)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            stringResource(R.string.total_balance),
                            style = MaterialTheme.typography.labelLarge,
                            color = muted,
                            modifier = Modifier.weight(1f),
                        )
                        Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (canFlip) {
                                    CardButton(
                                        Icons.Rounded.Flip, stringResource(R.string.card_flip_details), muted,
                                        onArt = skin != null,
                                    ) { flipped = true }
                                }
                                if (onToggleHidden != null) {
                                    val state = stringResource(
                                        if (hidden) R.string.card_balance_hidden else R.string.card_balance_visible,
                                    )
                                    CardButton(
                                        if (hidden) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                        stringResource(if (hidden) R.string.card_show_balance else R.string.card_hide_balance),
                                        muted,
                                        onArt = skin != null,
                                        modifier = Modifier.semantics { stateDescription = state },
                                    ) {
                                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                        onToggleHidden()
                                    }
                                }
                                if (onChangeStyle != null) {
                                    CardButton(
                                        Icons.Rounded.Palette, stringResource(R.string.card_style_title), muted,
                                        onArt = skin != null, onClick = onChangeStyle,
                                    )
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(if (skin != null) 14.dp else 4.dp))
                    // На скинах сумма и подпись не заходят на иллюстрацию справа.
                    val textWidth = when {
                        skin == null -> Modifier
                        skin.fx == SkinFx.STICKER -> Modifier.fillMaxWidth(MEME_TEXT_FRACTION)
                        else -> Modifier.fillMaxWidth(SKIN_TEXT_FRACTION)
                    }
                    AnimatedMoney(
                        minor = data.total,
                        style = MaterialTheme.typography.displayMedium.let {
                            if (skin != null) it.copy(fontSize = 34.sp) else it
                        },
                        color = ink,
                        modifier = textWidth
                            .then(if (onToggleHidden != null) Modifier.swipeToHide(onToggleHidden) else Modifier)
                            .graphicsLayer {
                                scaleX = digits.value
                                scaleY = digits.value
                                transformOrigin = TransformOrigin(0f, 0.5f)
                            },
                        suffix = " $currency",
                        hidden = hidden,
                        minSize = if (skin != null) 20.sp else TextUnit.Unspecified,
                    )
                    // Нажали на Noodle — подпись видна, даже если подписи выключены.
                    val quips = listOf(R.string.live_noodle_tap1, R.string.live_noodle_tap2, R.string.live_noodle_tap3)
                    val own = style.caption(data)
                    val caption = if (skin?.fx == SkinFx.STICKER && taps % (quips.size + 1) != 0) {
                        quips[taps % (quips.size + 1) - 1]
                    } else {
                        own?.takeIf { showCaption || taps > 0 }
                    }
                    caption?.let {
                        Spacer(Modifier.height(2.dp))
                        Row(textWidth) {
                            style.sticker(data)?.takeIf { style.stickerInCaption }?.let { sticker ->
                                Text(sticker, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clearAndSetSemantics { })
                                Spacer(Modifier.width(6.dp))
                            }
                            Text(stringResource(it), style = MaterialTheme.typography.bodySmall, color = ink.copy(alpha = 0.92f))
                        }
                    }
                    // Щит и так целиком про бюджет: второй индикатор на нём не нужен.
                    data.live.budget()?.takeIf { style.live != LiveKind.SHIELD }?.let { budget ->
                        Spacer(Modifier.height(6.dp))
                        BudgetChip(budget, ink)
                    }
                    style.live?.let { kind ->
                        Spacer(Modifier.height(10.dp))
                        LiveStage(kind, data, hidden, ink, interactive)
                    }
                    // С индикатором бюджета нижний отступ меньше, чтобы карточка почти не росла.
                    Spacer(Modifier.height(if (style.live != null) 8.dp else if (data.live.budget() != null) 10.dp else 16.dp))
                }
                if (skin?.fx == SkinFx.STICKER && interactive) {
                    // Зона кота: справа под кнопками. Долгое нажатие по-прежнему открывает выбор стиля.
                    Box(Modifier.matchParentSize()) {
                        val label = stringResource(R.string.card_noodle_change_quip)
                        Box(
                            Modifier
                                .align(Alignment.BottomEnd)
                                .fillMaxWidth(1f - SKIN_TEXT_FRACTION)
                                .fillMaxHeight(0.62f)
                                .combinedClickable(
                                    interactionSource = remember { MutableInteractionSource() },
                                    indication = null,
                                    onLongClick = onChangeStyle,
                                    onClick = {
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        taps++
                                    },
                                )
                                .semantics { contentDescription = label },
                        )
                    }
                }
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .then(if (skin != null) Modifier.background(Brush.verticalGradient(style.colors)) else Modifier)
                    .padding(start = pad, end = pad, bottom = pad),
            ) {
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
        val parts = data.parts
        if (showBack && parts != null) {
            CardBack(parts, data, hidden, ink, muted, pad, Modifier.matchParentSize()) { flipped = false }
        }
    }
}

/** Кнопка в шапке карточки; поверх иллюстрации — на тёмной подложке, чтобы значок читался. */
@Composable
private fun CardButton(
    icon: ImageVector,
    description: String,
    tint: Color,
    onArt: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick, modifier = modifier.requiredSize(48.dp)) {
        Box(
            Modifier
                .size(36.dp)
                .then(if (onArt) Modifier.background(Color.Black.copy(alpha = 0.4f), CircleShape) else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, description, tint = tint)
        }
    }
}

/**
 * Движение пальца вбок — это свайп, а не нажатие: без этого свайп по карточке переворачивал бы её.
 * Отменяет только нажатие: события вложенные и внешние жесты получают раньше.
 */
private fun Modifier.cancelClickOnSideDrag(): Modifier = pointerInput(Unit) {
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        while (true) {
            val change = awaitPointerEvent(PointerEventPass.Final).changes.firstOrNull { it.id == down.id }
            if (change == null || !change.pressed) break
            if (abs(change.position.x - down.position.x) > viewConfiguration.touchSlop) change.consume()
        }
    }
}

/** Маленький индикатор бюджета: точка состояния, шкала и подпись. */
@Composable
private fun BudgetChip(budget: CardBudget, ink: Color) {
    // Тёмные чернила — значит, карточка светлая и цвета нужны плотнее.
    val light = ink.luminance() < 0.5f
    val color = when (budget.state) {
        CardBudgetState.OK -> if (light) Color(0xFF0B7A53) else Color(0xFF86F0C8)
        CardBudgetState.CLOSE -> if (light) Color(0xFF8A5A00) else Color(0xFFFFC96B)
        CardBudgetState.CATEGORY_OVER, CardBudgetState.OVER -> if (light) Color(0xFFC0303D) else Color(0xFFFF9CA4)
    }
    val text = when (budget.state) {
        CardBudgetState.OK, CardBudgetState.CLOSE -> stringResource(R.string.card_budget_percent, budget.percent)
        CardBudgetState.CATEGORY_OVER -> stringResource(R.string.card_budget_category_over)
        CardBudgetState.OVER -> stringResource(R.string.card_budget_over)
    }
    Row(
        Modifier
            .clip(CircleShape)
            .background(ink.copy(alpha = 0.11f))
            .padding(horizontal = 10.dp, vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(32.dp).height(4.dp).clip(CircleShape).background(ink.copy(alpha = 0.22f))) {
            Box(Modifier.fillMaxHeight().fillMaxWidth((budget.percent / 100f).coerceIn(0.06f, 1f)).background(color))
        }
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Оборот карточки: сколько лежит на каждом счёте и общий баланс. */
@Composable
private fun CardBack(
    parts: BalanceParts,
    data: BalanceData,
    hidden: Boolean,
    ink: Color,
    muted: Color,
    pad: Dp,
    modifier: Modifier,
    onBack: () -> Unit,
) {
    val currency = stringResource(R.string.currency_symbol)
    val back by rememberUpdatedState(onBack)
    Column(
        modifier
            // Нажатие по обороту возвращает лицевую сторону и не достаёт до её кнопок.
            .pointerInput(Unit) { detectTapGestures { back() } }
            .verticalScroll(rememberScrollState())
            .padding(horizontal = pad, vertical = minOf(pad, 16.dp)),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.card_breakdown_title),
                style = MaterialTheme.typography.labelLarge,
                color = muted,
                modifier = Modifier.weight(1f),
            )
            if (LocalNoodleEnabled.current) BreakdownNoodle(data.live)
            Box(Modifier.height(24.dp), contentAlignment = Alignment.Center) {
                CardButton(Icons.Rounded.Flip, stringResource(R.string.card_flip_back), muted, onArt = false, onClick = onBack)
            }
        }
        Spacer(Modifier.height(8.dp))
        parts.accounts.forEach { item ->
            Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    item.account.displayName(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = ink,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                )
                Text("${Money.masked(item.balanceMinor, hidden)} $currency", style = MaterialTheme.typography.titleSmall, color = ink)
            }
        }
        HorizontalDivider(Modifier.padding(vertical = 4.dp), color = ink.copy(alpha = 0.22f))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.total_balance),
                style = MaterialTheme.typography.titleSmall,
                color = ink,
                modifier = Modifier.weight(1f).padding(end = 8.dp),
            )
            Text("${Money.masked(data.total, hidden)} $currency", style = MaterialTheme.typography.titleMedium, color = ink)
        }
    }
}

/** Noodle на обороте: выражение зависит от бюджета; появляется с подскоком и отвечает на нажатие. */
@Composable
private fun BreakdownNoodle(live: CardLive) {
    val mood = when (live.budget()?.state) {
        CardBudgetState.OVER, CardBudgetState.CATEGORY_OVER -> NoodleMood.SURPRISE
        CardBudgetState.CLOSE -> NoodleMood.THINKING
        CardBudgetState.OK -> NoodleMood.JOY
        null -> NoodleMood.CALM
    }
    var taps by remember { mutableIntStateOf(0) }
    val scale = remember { Animatable(0.7f) }
    LaunchedEffect(taps) {
        scale.snapTo(0.8f)
        scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy))
    }
    val label = stringResource(R.string.card_noodle_react)
    NoodleImage(
        mood,
        size = 40.dp,
        modifier = Modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
            }
            .clickable(onClickLabel = label) { taps++ }
            .semantics { contentDescription = label },
    )
}

/**
 * Свайп по сумме влево скрывает и показывает баланс. Движение вправо не забираем:
 * оно открывает достижения.
 */
@Composable
private fun Modifier.swipeToHide(onToggle: () -> Unit): Modifier {
    val toggle by rememberUpdatedState(onToggle)
    val haptic = LocalHapticFeedback.current
    return pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            val start = awaitHorizontalTouchSlopOrCancellation(down.id) { change, over ->
                if (over < 0) change.consume()
            } ?: return@awaitEachGesture
            var moved = start.position.x - down.position.x
            val finished = horizontalDrag(start.id) {
                moved += it.positionChange().x
                it.consume()
            }
            if (finished && moved < -40.dp.toPx()) {
                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                toggle()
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
