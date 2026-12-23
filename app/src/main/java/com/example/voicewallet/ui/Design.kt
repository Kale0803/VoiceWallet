package com.example.voicewallet.ui

import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.material3.SheetValue
import android.os.SystemClock
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.InteractionSource
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.data.AccountEntity
import com.example.voicewallet.data.AccountType
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Payments

/* Общие элементы интерфейса. Все экраны собираются из них, чтобы выглядеть одинаково. */

/** Узкий телефон: подписи и крупные кнопки нужно упрощать. */
@Composable
fun isNarrowScreen(): Boolean = LocalConfiguration.current.screenWidthDp < 360

/** Лёгкое «вдавливание» при нажатии. */
@Composable
fun Modifier.pressScale(source: InteractionSource, pressedScale: Float = 0.97f): Modifier {
    val pressed by source.collectIsPressedAsState()
    val scale by animateFloatAsState(
        if (pressed) pressedScale else 1f,
        spring(stiffness = Spring.StiffnessMediumLow),
        label = "press",
    )
    return graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

@Composable
fun AppCard(
    modifier: Modifier = Modifier,
    shape: Shape = CardShape,
    onClick: (() -> Unit)? = null,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    verticalArrangement: Arrangement.Vertical = Arrangement.Top,
    content: @Composable ColumnScope.() -> Unit,
) {
    val source = remember { MutableInteractionSource() }
    val indication = LocalIndication.current
    Column(
        modifier
            .pressScale(source)
            .appCard(shape)
            .clip(shape)
            .then(if (onClick != null) Modifier.clickable(source, indication, onClick = onClick) else Modifier)
            .padding(contentPadding),
        verticalArrangement = verticalArrangement,
        content = content,
    )
}

/** «Карта кошелька»: градиент и крупные круги. Текст внутри белый. */
@Composable
fun HeroCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val colors = appColors.hero
    val shape = RoundedCornerShape(30.dp)
    Column(
        modifier
            .fillMaxWidth()
            .shadow(18.dp, shape, clip = false, ambientColor = colors.last(), spotColor = colors.last())
            .clip(shape)
            .background(Brush.linearGradient(colors))
            .drawBehind {
                drawCircle(Color.White.copy(alpha = 0.07f), size.width * 0.42f, Offset(size.width * 0.98f, -size.height * 0.05f))
                drawCircle(Color.White.copy(alpha = 0.05f), size.width * 0.26f, Offset(size.width * 0.74f, size.height * 0.02f))
            }
            .padding(22.dp),
    ) {
        CompositionLocalProvider(LocalContentColor provides Color.White) { content() }
    }
}

@Composable
fun ScreenHeader(
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    trailing: @Composable () -> Unit = {},
) {
    Row(modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineMedium)
            if (subtitle != null) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing()
    }
}

@Composable
fun SectionHeader(
    title: String,
    modifier: Modifier = Modifier,
    trailingText: String? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
        if (trailingText != null) {
            Text(
                trailingText,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        if (actionLabel != null) TextButton(onClick = onAction) { Text(actionLabel) }
    }
}

/** Переключатель с «переезжающим» выделением. */
@Composable
fun SegmentedControl(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    indicator: Color = if (appColors.isDark) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainerLow,
    selectedContent: Color = MaterialTheme.colorScheme.onSurface,
) {
    val cs = MaterialTheme.colorScheme
    val position by animateFloatAsState(selected.toFloat(), spring(stiffness = Spring.StiffnessMediumLow), label = "segment")
    val indicatorColor by animateColorAsState(indicator, label = "segmentColor")
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(cs.surfaceContainer)
            .padding(4.dp)
            .drawBehind {
                val w = size.width / labels.size
                drawRoundRect(
                    indicatorColor,
                    topLeft = Offset(position * w, 0f),
                    size = Size(w, size.height),
                    cornerRadius = CornerRadius(12.dp.toPx()),
                )
            }
            .selectableGroup(),
    ) {
        labels.forEachIndexed { i, label ->
            val color by animateColorAsState(if (i == selected) selectedContent else cs.onSurfaceVariant, label = "segmentText")
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(12.dp))
                    .selectable(selected = i == selected, role = Role.Tab, onClick = { onSelect(i) })
                    .padding(horizontal = 2.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    // На узких экранах четыре подписи не помещаются крупным кеглем.
                    style = if (LocalConfiguration.current.screenWidthDp < 360) MaterialTheme.typography.labelMedium
                    else MaterialTheme.typography.labelLarge,
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** Чип-фильтр или вариант выбора. */
@Composable
fun Pill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leading: (@Composable () -> Unit)? = null,
) {
    val cs = MaterialTheme.colorScheme
    val background by animateColorAsState(if (selected) cs.onSurface else cs.surfaceContainerLow, label = "pillBg")
    val content by animateColorAsState(if (selected) cs.surface else cs.onSurface, label = "pillFg")
    Row(
        modifier
            .minimumInteractiveComponentSize()
            .clip(CircleShape)
            .background(background)
            .border(1.dp, if (selected) Color.Transparent else cs.outlineVariant, CircleShape)
            .selectable(selected = selected, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CompositionLocalProvider(LocalContentColor provides content) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(6.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1)
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
) {
    val source = remember { MutableInteractionSource() }
    Button(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        interactionSource = source,
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.pressScale(source).heightIn(min = 52.dp),
    ) { ButtonContent(text, icon) }
}

@Composable
fun SecondaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    icon: ImageVector? = null,
    contentColor: Color = MaterialTheme.colorScheme.onSurface,
) {
    val source = remember { MutableInteractionSource() }
    FilledTonalButton(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(18.dp),
        interactionSource = source,
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
            contentColor = contentColor,
        ),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        modifier = modifier.pressScale(source).heightIn(min = 52.dp),
    ) { ButtonContent(text, icon) }
}

@Composable
private fun ButtonContent(text: String, icon: ImageVector?) {
    if (icon != null) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(20.dp))
        Spacer(Modifier.width(8.dp))
    }
    Text(text, style = MaterialTheme.typography.labelLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
fun ProgressBar(fraction: Float, color: Color, modifier: Modifier = Modifier, height: Dp = 8.dp) {
    val value by animateFloatAsState(fraction.coerceIn(0f, 1f), tween(600), label = "progress")
    Box(
        modifier
            .fillMaxWidth()
            .height(height)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh),
    ) {
        if (value > 0f) {
            Box(Modifier.fillMaxWidth(value.coerceAtLeast(0.02f)).fillMaxHeight().clip(CircleShape).background(color))
        }
    }
}

@Composable
fun IconBadge(icon: ImageVector, tint: Color, modifier: Modifier = Modifier, size: Dp = 40.dp) {
    Box(
        modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(size * 0.52f))
    }
}

/** Пустое состояние: значок, заголовок, пояснение и, если есть смысл, действие. */
@Composable
fun EmptyBlock(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: () -> Unit = {},
) {
    Column(
        modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        IconBadge(icon, MaterialTheme.colorScheme.primary, size = 64.dp)
        Spacer(Modifier.height(16.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
        if (subtitle != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
        if (actionLabel != null) {
            Spacer(Modifier.height(16.dp))
            PrimaryButton(actionLabel, onAction)
        }
    }
}

@Composable
fun SkeletonBlock(modifier: Modifier, shape: Shape = RoundedCornerShape(12.dp)) {
    val transition = rememberInfiniteTransition(label = "skeleton")
    val alpha by transition.animateFloat(0.45f, 1f, infiniteRepeatable(tween(800), RepeatMode.Reverse), label = "alpha")
    Box(modifier.alpha(alpha).clip(shape).background(MaterialTheme.colorScheme.surfaceContainerHigh))
}

/** Заглушка списка, пока база ещё не прочитана. */
@Composable
fun SkeletonList(rows: Int = 4) {
    AppCard {
        repeat(rows) {
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                SkeletonBlock(Modifier.size(44.dp), CircleShape)
                Spacer(Modifier.width(14.dp))
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SkeletonBlock(Modifier.fillMaxWidth(0.6f).height(14.dp))
                    SkeletonBlock(Modifier.fillMaxWidth(0.35f).height(10.dp))
                }
                SkeletonBlock(Modifier.width(64.dp).height(14.dp))
            }
        }
    }
}

@Composable
fun appFieldColors() = TextFieldDefaults.colors(
    focusedIndicatorColor = Color.Transparent,
    unfocusedIndicatorColor = Color.Transparent,
    disabledIndicatorColor = Color.Transparent,
    errorIndicatorColor = Color.Transparent,
    focusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainer,
    errorContainerColor = MaterialTheme.colorScheme.errorContainer,
)

@Composable
fun AppTextField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    modifier: Modifier = Modifier,
    keyboardType: KeyboardType = KeyboardType.Text,
    placeholder: String? = null,
    error: String? = null,
) {
    TextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { text -> { Text(text) } },
        singleLine = true,
        isError = error != null,
        supportingText = error?.let { text -> { Text(text) } },
        keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
        shape = RoundedCornerShape(16.dp),
        colors = appFieldColors(),
        modifier = modifier.fillMaxWidth(),
    )
}

/** Нижняя шторка с формой: поля прокручиваются, кнопки всегда на виду. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FormSheet(
    title: String,
    confirmLabel: String,
    confirmEnabled: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    extra: (@Composable () -> Unit)? = null,
    showCancel: Boolean = true,
    /** Идёт запись: кнопка неактивна, шторку не закрыть. */
    busy: Boolean = false,
    error: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val currentBusy by rememberUpdatedState(busy)
    // Повторное нажатие, пока первое ещё записывается, не должно дважды добавить деньги в цель, перевод и т. п.
    var confirmedAt by remember { mutableLongStateOf(0L) }
    val confirmOnce = {
        val now = SystemClock.elapsedRealtime()
        if (confirmedAt == 0L || now - confirmedAt > 1_000) {
            confirmedAt = now
            onConfirm()
        }
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(
            skipPartiallyExpanded = true,
            confirmValueChange = { !currentBusy || it != SheetValue.Hidden },
        ),
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        shape = SheetShape,
    ) {
        Column(Modifier.imePadding()) {
            Column(
                Modifier
                    .weight(1f, fill = false)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(title, style = MaterialTheme.typography.titleLarge)
                content()
            }
            Column(Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp, bottom = 12.dp)) {
                if (error != null) {
                    Text(
                        error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = appColors.expense,
                        modifier = Modifier.padding(bottom = 8.dp),
                    )
                }
                PrimaryButton(confirmLabel, confirmOnce, Modifier.fillMaxWidth(), enabled = confirmEnabled && !busy)
                extra?.invoke()
                if (showCancel) {
                    TextButton(onClick = onDismiss, modifier = Modifier.fillMaxWidth()) {
                        Text(stringResource(R.string.cancel), color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }
    }
}

/** Постоянный цвет счёта: по нему банк узнаётся на главной, в списке и в формах. */
fun AccountEntity.accent(): Color = when (systemKey) {
    "cash" -> Color(0xFF12976F)
    "simbank" -> Color(0xFF3B82F6)
    "optima" -> Color(0xFF8B5CF6)
    "mbank" -> Color(0xFF0E9FB5)
    else -> listOf(Color(0xFFD98509), Color(0xFF6366F1), Color(0xFFDB4A8B), Color(0xFF0891B2))[(id % 4).toInt()]
}

/** Значок счёта: купюры для наличных, первая буква названия для банка. */
@Composable
fun AccountBadge(account: AccountEntity, modifier: Modifier = Modifier, size: Dp = 44.dp) {
    val color = account.accent()
    if (account.type == AccountType.CASH) {
        IconBadge(Icons.Rounded.Payments, color, modifier, size)
    } else {
        Box(
            modifier.size(size).clip(RoundedCornerShape(size * 0.34f)).background(color.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(account.displayName().take(1).uppercase(), style = MaterialTheme.typography.titleMedium, color = color)
        }
    }
}

/** Крупная сумма по центру: главное поле любой денежной формы. */
@Composable
fun AmountField(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    color: Color = MaterialTheme.colorScheme.onSurface,
    allowNegative: Boolean = false,
    label: String? = null,
) {
    val cs = MaterialTheme.colorScheme
    val style = MaterialTheme.typography.displayMedium.copy(textAlign = TextAlign.Center, color = color)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(cs.surfaceContainer)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        if (label != null) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
        }
        BasicTextField(
            value = value,
            onValueChange = { v ->
                onValueChange(v.filter { it.isDigit() || it == '.' || it == ',' || (allowNegative && it == '-') })
            },
            textStyle = style,
            singleLine = true,
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
            cursorBrush = SolidColor(cs.primary),
            modifier = modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.Center) {
                    if (value.isEmpty()) Text("0", style = style, color = cs.onSurfaceVariant.copy(alpha = 0.4f))
                    inner()
                }
            },
        )
        Text(stringResource(R.string.currency_symbol), style = MaterialTheme.typography.titleMedium, color = cs.onSurfaceVariant)
    }
}

/** Выбор счёта «таблеткой» с цветной точкой счёта. */
@Composable
fun AccountPill(account: AccountEntity, selected: Boolean, onClick: () -> Unit) {
    Pill(
        account.displayName(),
        selected = selected,
        onClick = onClick,
        leading = { Box(Modifier.size(8.dp).background(account.accent(), CircleShape)) },
    )
}
