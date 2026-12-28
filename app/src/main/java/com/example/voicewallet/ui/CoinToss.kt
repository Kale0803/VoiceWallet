package com.example.voicewallet.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.EmojiEvents
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch

/** Сколько раз монета переворачивается; целое число оборотов — падает всегда лицом. */
private const val COIN_TURNS = 5

/** Получение достижения: значок подбрасывают как монету, он крутится и падает лицом к пользователю. */
@Composable
fun CoinTossOverlay(id: String, onDismiss: () -> Unit) {
    val height = remember { Animatable(-240f) } // dp над точкой приземления
    val angle = remember { Animatable(0f) }
    val textAlpha = remember { Animatable(0f) }
    var landed by remember { mutableStateOf(false) }
    val haptic = LocalHapticFeedback.current

    LaunchedEffect(Unit) {
        coroutineScope {
            launch { angle.animateTo(360f * COIN_TURNS, tween(1400, easing = CubicBezierEasing(0.25f, 0.4f, 0.55f, 1f))) }
            height.animateTo(150f, tween(700, easing = LinearOutSlowInEasing))
            height.animateTo(0f, tween(700, easing = FastOutLinearInEasing))
        }
        landed = true
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        height.animateTo(22f, tween(130, easing = LinearOutSlowInEasing))
        height.animateTo(0f, tween(150, easing = FastOutLinearInEasing))
        textAlpha.animateTo(1f, tween(250))
    }

    BackHandler(onBack = onDismiss)

    Box(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.93f))
            .clickable(remember { MutableInteractionSource() }, indication = null, onClick = onDismiss),
        contentAlignment = Alignment.Center,
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.padding(24.dp)) {
            Box(
                Modifier
                    .size(200.dp)
                    .graphicsLayer {
                        translationY = -height.value.dp.toPx()
                        rotationX = angle.value % 360f
                        cameraDistance = 16f * density
                    },
                contentAlignment = Alignment.Center,
            ) {
                // Во второй половине оборота к пользователю повёрнута обратная сторона.
                if (angle.value % 360f in 90f..270f) {
                    CoinBack()
                } else {
                    Image(painterResource(id.achievementDrawableRes), contentDescription = null, modifier = Modifier.fillMaxSize())
                }
            }
            Spacer(Modifier.height(28.dp))
            Column(Modifier.alpha(if (landed) textAlpha.value else 0f), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.ach_unlocked_title), style = MaterialTheme.typography.labelLarge, color = Color(0xFFFFD56A))
                Spacer(Modifier.height(6.dp))
                Text(
                    stringResource(id.achievementTitleRes),
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                    textAlign = TextAlign.Center,
                )
                Spacer(Modifier.height(16.dp))
                Text(stringResource(R.string.ach_tap_to_close), style = MaterialTheme.typography.bodySmall, color = Color.White.copy(alpha = 0.6f))
            }
        }
    }
}

@Composable
private fun CoinBack() {
    val gold = Color(0xFFE8B84A)
    Box(
        Modifier
            .fillMaxSize()
            .background(Brush.linearGradient(listOf(Color(0xFFFFE29A), gold, Color(0xFFB9852A))), CircleShape)
            .border(8.dp, Color(0xFFC9962F), CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        Icon(Icons.Rounded.EmojiEvents, contentDescription = null, tint = Color(0xFF8A5F14), modifier = Modifier.size(96.dp))
    }
}
