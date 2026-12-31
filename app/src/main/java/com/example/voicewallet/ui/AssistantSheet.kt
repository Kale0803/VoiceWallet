package com.example.voicewallet.ui

import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.TextField
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.Mic
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledIconButton
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import com.example.voicewallet.domain.NoodleMood
import com.example.voicewallet.domain.ReportSection
import androidx.compose.material3.TextButton
import androidx.compose.foundation.layout.BoxWithConstraints

/**
 * Панель ИИ-помощника: диалог, живая расшифровка речи, ввод текстом и быстрые фразы.
 * Помощник только понимает фразу; операции с деньгами по-прежнему подтверждает пользователь.
 * Если ИИ недоступен (нет прокси, сети или он выключен), работают простые команды без ИИ, и панель это показывает.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun AssistantSheet(
    vm: MainViewModel,
    listening: Boolean,
    partial: String?,
    processing: Boolean,
    onMic: () -> Unit,
    onStop: () -> Unit,
    onDismiss: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val chat by vm.chat.collectAsStateWithLifecycle()
    val aiEnabled by vm.aiEnabled.collectAsStateWithLifecycle()
    val aiActive = vm.aiConfigured && aiEnabled
    val listState = rememberLazyListState()
    var input by remember { mutableStateOf("") }

    LaunchedEffect(chat.size, partial, processing) {
        val last = chat.size + (if (listening || processing) 1 else 0) - 1
        if (last >= 0) listState.animateScrollToItem(last)
    }

    fun send() {
        val t = input.trim()
        if (t.isEmpty() || processing) return
        input = ""
        vm.submitPhrase(t)
    }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = cs.surface,
        shape = SheetShape,
    ) {
        Column(
            Modifier
                .fillMaxWidth()
                .fillMaxHeight(0.9f)
                .imePadding()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp),
        ) {
            // Шапка
            Row(verticalAlignment = Alignment.CenterVertically) {
                AssistantOrb(active = listening || processing, size = 44.dp)
                Spacer(Modifier.size(12.dp))
                Column(Modifier.weight(1f)) {
                    Text(stringResource(R.string.assistant_title), style = MaterialTheme.typography.titleLarge)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (aiActive) appColors.incomeFill else cs.onSurfaceVariant),
                        )
                        Spacer(Modifier.size(6.dp))
                        Text(
                            stringResource(if (aiActive) R.string.assistant_mode_ai else R.string.assistant_mode_local),
                            style = MaterialTheme.typography.bodySmall,
                            color = cs.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                if (chat.isNotEmpty()) {
                    IconButton(onClick = vm::clearChat) {
                        Icon(Icons.Rounded.DeleteSweep, contentDescription = stringResource(R.string.assistant_clear), tint = cs.onSurfaceVariant)
                    }
                }
            }
            Spacer(Modifier.height(12.dp))

            // Диалог
            Box(Modifier.weight(1f).fillMaxWidth()) {
                if (chat.isEmpty() && !listening && !processing) {
                    EmptyAssistant(onPick = { vm.submitPhrase(it) })
                } else {
                    LazyColumn(
                        state = listState,
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.fillMaxSize(),
                    ) {
                        items(chat, key = { it.id }) { Bubble(it, onOpen = vm::openSection) }
                        if (listening) {
                            item(key = "live") {
                                LiveBubble(partial ?: stringResource(R.string.listening))
                            }
                        } else if (processing) {
                            item(key = "think") {
                                Column {
                                    if (LocalNoodleEnabled.current) NoodleImage(NoodleMood.THINKING, size = 72.dp)
                                    LiveBubble(stringResource(R.string.processing), fromUser = false)
                                }
                            }
                        }
                    }
                }
            }
            Spacer(Modifier.height(8.dp))

            if (chat.isNotEmpty() && !listening && !processing) {
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    assistantHints().forEach { Pill(it, selected = false, onClick = { vm.submitPhrase(it) }) }
                }
                Spacer(Modifier.height(8.dp))
            }

            // Ввод
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 12.dp)) {
                TextField(
                    value = input,
                    onValueChange = { input = it.take(300) },
                    placeholder = { Text(stringResource(R.string.assistant_input_hint), maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = CircleShape,
                    colors = appFieldColors(),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Send),
                    keyboardActions = KeyboardActions(onSend = { send() }),
                    modifier = Modifier.weight(1f),
                )
                Spacer(Modifier.size(8.dp))
                if (input.isNotBlank()) {
                    FilledIconButton(onClick = ::send, enabled = !processing, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Rounded.Send, contentDescription = stringResource(R.string.assistant_send))
                    }
                } else if (listening) {
                    FilledTonalIconButton(onClick = onStop, modifier = Modifier.size(52.dp)) {
                        Icon(Icons.Rounded.Stop, contentDescription = stringResource(R.string.stop))
                    }
                } else {
                    FilledIconButton(
                        onClick = onMic,
                        enabled = !processing,
                        colors = IconButtonDefaults.filledIconButtonColors(containerColor = cs.primary, contentColor = cs.onPrimary),
                        modifier = Modifier.size(52.dp),
                    ) {
                        Icon(Icons.Rounded.Mic, contentDescription = stringResource(R.string.voice_input))
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EmptyAssistant(onPick: (String) -> Unit) {
    val cs = MaterialTheme.colorScheme
    BoxWithConstraints(Modifier.fillMaxSize()) {
    // На низком экране (или с клавиатурой) места под картинку нет: остаётся прежний значок.
    val roomy = maxHeight >= 440.dp
    Column(
        Modifier.fillMaxSize(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        if (LocalNoodleEnabled.current && roomy) {
            NoodleImage(NoodleMood.CALM, size = 132.dp)
        } else {
            AssistantOrb(active = false, size = 64.dp)
        }
        Spacer(Modifier.height(16.dp))
        Text(stringResource(R.string.assistant_empty_title), style = MaterialTheme.typography.headlineSmall)
        Spacer(Modifier.height(6.dp))
        Text(
            stringResource(R.string.assistant_empty_sub),
            style = MaterialTheme.typography.bodyMedium,
            color = cs.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 24.dp),
        )
        Spacer(Modifier.height(20.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            assistantHints().forEach { s ->
                Pill("«$s»", selected = false, onClick = { onPick(s) })
            }
        }
    }
    }
}

@Composable
private fun Bubble(m: ChatMessage, onOpen: (ReportSection) -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = if (m.fromUser) {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 20.dp, bottomEnd = 6.dp)
    } else {
        RoundedCornerShape(topStart = 20.dp, topEnd = 20.dp, bottomStart = 6.dp, bottomEnd = 20.dp)
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (m.fromUser) Arrangement.End else Arrangement.Start) {
        Column(
            Modifier
                .widthIn(max = 320.dp)
                .then(if (m.fromUser) Modifier.background(cs.primary, shape) else Modifier.appCard(shape))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        ) {
            Text(
                m.text,
                style = MaterialTheme.typography.bodyLarge,
                color = if (m.fromUser) cs.onPrimary else cs.onSurface,
            )
            m.rows.forEach { row ->
                Spacer(Modifier.height(6.dp))
                Row(Modifier.fillMaxWidth()) {
                    Text(
                        row.label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = cs.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    Spacer(Modifier.size(8.dp))
                    Text(row.value, style = MaterialTheme.typography.bodyMedium)
                }
                row.progress?.let {
                    Box(Modifier.fillMaxWidth().padding(top = 3.dp).height(4.dp).clip(CircleShape).background(cs.surfaceContainerHighest)) {
                        Box(Modifier.fillMaxWidth(it.coerceIn(0f, 1f)).fillMaxHeight().background(cs.primary))
                    }
                }
            }
            m.section?.let { section ->
                TextButton(onClick = { onOpen(section) }) {
                    Text(stringResource(R.string.as_open, stringResource(AssistantText.title(section))))
                }
            }
            if (!m.fromUser) {
                Spacer(Modifier.height(4.dp))
                Text(
                    stringResource(if (m.ai) R.string.assistant_badge_ai else R.string.assistant_badge_local),
                    style = MaterialTheme.typography.labelSmall,
                    color = if (m.ai) cs.primary else cs.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun LiveBubble(text: String, fromUser: Boolean = true) {
    val cs = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "live")
    val a = transition.animateFloat(0.4f, 1f, infiniteRepeatable(tween(700, easing = LinearEasing), RepeatMode.Reverse), label = "a")
    Row(Modifier.fillMaxWidth(), horizontalArrangement = if (fromUser) Arrangement.End else Arrangement.Start) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = cs.onSurfaceVariant,
            modifier = Modifier
                .widthIn(max = 320.dp)
                .graphicsLayer { alpha = a.value }
                .appCard(RoundedCornerShape(20.dp))
                .padding(horizontal = 14.dp, vertical = 10.dp),
        )
    }
}

/** Светящийся круг помощника. Пульсирует, пока слушает или думает. */
@Composable
internal fun AssistantOrb(active: Boolean, size: androidx.compose.ui.unit.Dp) {
    val cs = MaterialTheme.colorScheme
    val transition = rememberInfiniteTransition(label = "orb")
    val pulse = transition.animateFloat(
        1f, if (active) 1.35f else 1.08f,
        infiniteRepeatable(tween(if (active) 900 else 2200, easing = LinearEasing), RepeatMode.Reverse),
        label = "pulse",
    )
    Box(Modifier.size(size * 1.4f), contentAlignment = Alignment.Center) {
        Box(
            Modifier
                .size(size)
                .graphicsLayer { scaleX = pulse.value; scaleY = pulse.value; alpha = 0.35f }
                .clip(CircleShape)
                .background(Brush.radialGradient(listOf(cs.primary, androidx.compose.ui.graphics.Color.Transparent))),
        )
        Box(
            Modifier
                .size(size)
                .clip(CircleShape)
                .background(Brush.linearGradient(appColors.accent)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Rounded.AutoAwesome, contentDescription = null, tint = androidx.compose.ui.graphics.Color.White, modifier = Modifier.size(size * 0.5f))
        }
    }
}
