package com.example.voicewallet.ui

import android.provider.Settings
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalAccessibilityManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.voicewallet.R
import com.example.voicewallet.data.NoodleController
import com.example.voicewallet.domain.NoodleMood
import com.example.voicewallet.domain.NoodleReaction
import com.example.voicewallet.domain.NoodleTrigger
import kotlinx.coroutines.delay

/** Включён ли Noodle. По умолчанию нет: вне AppRoot (предпросмотры, тесты) он не появляется сам. */
val LocalNoodleEnabled = compositionLocalOf { false }

@get:DrawableRes
val NoodleMood.art: Int
    get() = when (this) {
        NoodleMood.NEUTRAL -> R.drawable.noodle_neutral
        NoodleMood.CALM -> R.drawable.noodle_calm
        NoodleMood.JOY -> R.drawable.noodle_joy
        NoodleMood.SUCCESS -> R.drawable.noodle_success
        NoodleMood.THINKING -> R.drawable.noodle_thinking
        NoodleMood.SURPRISE -> R.drawable.noodle_surprise
        NoodleMood.SLEEP -> R.drawable.noodle_sleep
    }

/**
 * Картинка целиком, без искажений и обрезки. У основного образа непрозрачный фон и пропорции 3:4,
 * поэтому рамка повторяет их, а чуть скруглены только пустые углы фона.
 */
@Composable
fun NoodleImage(mood: NoodleMood, size: Dp, modifier: Modifier = Modifier) {
    val box = if (mood == NoodleMood.NEUTRAL) {
        modifier.height(size).aspectRatio(3f / 4f).clip(RoundedCornerShape(14.dp))
    } else {
        modifier.size(size)
    }
    // Рядом всегда есть подпись, поэтому для экранного диктора картинка декоративная.
    Image(painterResource(mood.art), contentDescription = null, modifier = box, contentScale = ContentScale.Fit)
}

/** Реакция поверх верхней части экрана: сама уходит, закрывается касанием, остальное нажимается как обычно. */
@Composable
fun NoodleReactionHost(noodle: NoodleController, blocked: Boolean, modifier: Modifier = Modifier) {
    val current by noodle.current.collectAsStateWithLifecycle()
    val enabled by noodle.enabled.collectAsStateWithLifecycle()
    val animationsOn by noodle.animations.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val systemAnimations = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
    val animate = animationsOn && systemAnimations
    val visible = current.takeIf { enabled && !blocked }
    // Последняя реакция нужна, пока карточка уезжает.
    var last by remember { mutableStateOf<NoodleTrigger?>(null) }
    if (visible != null) last = visible

    val accessibility = LocalAccessibilityManager.current
    LaunchedEffect(visible) {
        if (visible != null) {
            delay(accessibility?.calculateRecommendedTimeoutMillis(SHOW_MILLIS, containsIcons = true, containsText = true) ?: SHOW_MILLIS)
            noodle.dismiss()
        }
    }

    AnimatedVisibility(
        visible = visible != null,
        modifier = modifier,
        enter = if (animate) fadeIn() + slideInVertically { -it / 2 } else EnterTransition.None,
        exit = if (animate) fadeOut() + slideOutVertically { -it / 2 } else ExitTransition.None,
    ) {
        last?.let { NoodleCard(it, animate, onClick = noodle::dismiss) }
    }
}

@Composable
fun NoodleCard(trigger: NoodleTrigger, animate: Boolean, onClick: () -> Unit = {}) {
    val (title, text) = when (trigger.reaction) {
        NoodleReaction.FIRST_TRANSACTION ->
            stringResource(R.string.noodle_first_title) to stringResource(R.string.noodle_first_text)
        NoodleReaction.GOAL_REACHED ->
            stringResource(R.string.noodle_goal_title) to stringResource(R.string.noodle_goal_text, trigger.name)
        NoodleReaction.BUDGET_KEPT ->
            stringResource(R.string.noodle_budget_title) to stringResource(R.string.noodle_budget_text)
        NoodleReaction.MILESTONE ->
            stringResource(R.string.noodle_milestone_title) to stringResource(R.string.noodle_milestone_text, trigger.count)
        NoodleReaction.ACHIEVEMENT_UNLOCKED ->
            stringResource(R.string.noodle_ach_title) to stringResource(R.string.noodle_ach_text, trigger.name)
        NoodleReaction.VOICE ->
            stringResource(R.string.noodle_voice_title) to stringResource(R.string.noodle_voice_text)
    }
    // Один короткий «прыжок» при появлении, равномерным масштабом.
    val scale = remember(trigger) { Animatable(if (animate) 0.8f else 1f) }
    LaunchedEffect(trigger, animate) {
        if (animate) scale.animateTo(1f, spring(dampingRatio = Spring.DampingRatioMediumBouncy)) else scale.snapTo(1f)
    }
    val shape = RoundedCornerShape(26.dp)
    Row(
        Modifier
            .fillMaxWidth()
            .shadow(16.dp, shape)
            .appCard(shape)
            .clip(shape)
            .clickable(onClickLabel = stringResource(R.string.close), onClick = onClick)
            .semantics { liveRegion = LiveRegionMode.Polite }
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        NoodleImage(
            trigger.reaction.mood,
            size = 84.dp,
            modifier = Modifier.graphicsLayer { scaleX = scale.value; scaleY = scale.value },
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private const val SHOW_MILLIS = 4_500L
