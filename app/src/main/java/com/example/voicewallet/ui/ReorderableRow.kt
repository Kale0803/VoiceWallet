package com.example.voicewallet.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.example.voicewallet.R

/**
 * Горизонтальный список, порядок которого меняется перетаскиванием после долгого нажатия.
 * Пока палец на экране, порядок живёт только здесь; после отпускания новый порядок отдаётся в [onReorder].
 */
@Composable
fun <T> ReorderableRow(
    items: List<T>,
    id: (T) -> Long,
    onReorder: (List<Long>) -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val ids = items.map(id)
    val byId = items.associateBy(id)
    var order by remember { mutableStateOf(ids) }
    var draggedId by remember { mutableStateOf<Long?>(null) }
    var startLeft by remember { mutableFloatStateOf(0f) }
    var grabX by remember { mutableFloatStateOf(0f) }
    var dragX by remember { mutableFloatStateOf(0f) }
    val listState = rememberLazyListState()
    val edgePx = with(LocalDensity.current) { 56.dp.toPx() }
    val haptics = LocalHapticFeedback.current
    val currentIds by rememberUpdatedState(ids)
    val currentOnReorder by rememberUpdatedState(onReorder)

    LaunchedEffect(ids) { if (draggedId == null) order = ids }

    // Новые элементы показываются сразу, удалённые исчезают сразу, не дожидаясь эффекта выше.
    val shown = order.filter { it in byId } + ids.filter { it !in order }

    fun infoOf(key: Long) = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }

    fun swapIfNeeded() {
        val key = draggedId ?: return
        val dragged = infoOf(key) ?: return
        val center = startLeft + dragX + dragged.size / 2f
        val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != key && center >= it.offset && center <= it.offset + it.size
        } ?: return
        val from = order.indexOf(key)
        val to = order.indexOf(target.key as Long)
        if (from < 0 || to < 0) return
        val middle = target.offset + target.size / 2f
        if ((to > from && center <= middle) || (to < from && center >= middle)) return
        // Иначе список «поедет» за первым видимым элементом, когда тот меняется местами.
        val first = listState.firstVisibleItemIndex
        if (from == first || to == first) listState.requestScrollToItem(first, listState.firstVisibleItemScrollOffset)
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    // Автопрокрутка, пока перетаскиваемая карточка у края.
    LaunchedEffect(draggedId) {
        if (draggedId == null) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) {
            val now = withFrameNanos { it }
            val seconds = (now - last) / 1_000_000_000f
            last = now
            val info = listState.layoutInfo
            val x = startLeft + grabX + dragX
            val edge = edgePx
            val from = x - info.viewportStartOffset
            val push = when {
                from < edge -> -((edge - from) / edge).coerceAtMost(1f)
                from > info.viewportSize.width - edge -> ((from - (info.viewportSize.width - edge)) / edge).coerceAtMost(1f)
                else -> 0f
            }
            if (push != 0f) {
                listState.scrollBy(push * info.viewportSize.width * 1.2f * seconds)
                swapIfNeeded()
            }
        }
    }

    val moveLeft = stringResource(R.string.move_left)
    val moveRight = stringResource(R.string.move_right)

    fun moveBy(key: Long, step: Int) {
        val from = order.indexOf(key)
        val to = from + step
        if (from < 0 || to !in order.indices) return
        order = order.toMutableList().apply { add(to, removeAt(from)) }
        currentOnReorder(order)
    }

    LazyRow(
        modifier = modifier,
        state = listState,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        contentPadding = contentPadding,
    ) {
        items(shown, key = { it }) { key ->
            val item = byId[key] ?: return@items
            val dragging = draggedId == key
            val lift by animateFloatAsState(if (dragging) 1f else 0f, label = "lift")
            Box(
                Modifier
                    .animateItem(placementSpec = if (dragging) null else spring(stiffness = 500f))
                    .zIndex(if (dragging) 1f else 0f)
                    .semantics {
                        customActions = listOf(
                            CustomAccessibilityAction(moveLeft) { moveBy(key, -1); true },
                            CustomAccessibilityAction(moveRight) { moveBy(key, 1); true },
                        )
                    }
                    .pointerInput(key) {
                        awaitEachGesture {
                            val down = awaitFirstDown(requireUnconsumed = false)
                            val press = awaitLongPressOrCancellation(down.id) ?: return@awaitEachGesture
                            val info = infoOf(key) ?: return@awaitEachGesture
                            startLeft = info.offset.toFloat()
                            grabX = press.position.x
                            dragX = 0f
                            draggedId = key
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            try {
                                while (true) {
                                    // Initial: карточка не должна получить нажатие, а список — прокрутку.
                                    val event = awaitPointerEvent(PointerEventPass.Initial)
                                    val change = event.changes.firstOrNull { it.id == down.id } ?: break
                                    val delta = change.positionChange().x
                                    change.consume()
                                    if (!change.pressed) break
                                    dragX += delta
                                    swapIfNeeded()
                                }
                            } finally {
                                draggedId = null
                                if (order != currentIds) currentOnReorder(order)
                            }
                        }
                    }
                    .graphicsLayer {
                        if (draggedId == key) {
                            translationX = infoOf(key)?.let { startLeft + dragX - it.offset } ?: 0f
                        }
                        scaleX = 1f + 0.07f * lift
                        scaleY = 1f + 0.07f * lift
                        shadowElevation = 12.dp.toPx() * lift
                        shape = RoundedCornerShape(18.dp)
                    },
            ) {
                content(item)
            }
        }
    }
}
