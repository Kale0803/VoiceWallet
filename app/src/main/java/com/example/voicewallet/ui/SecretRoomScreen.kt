package com.example.voicewallet.ui

import android.app.Activity
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.min
import androidx.core.view.WindowCompat
import com.example.voicewallet.BuildConfig
import com.example.voicewallet.R
import com.example.voicewallet.domain.NoodleMood
import java.text.DateFormat
import java.util.Date

private val Gold = Color(0xFFF2CF85)
private val Night = Color(0xFF14122B)

/**
 * Секретная комната. [showNoodle] = false убирает и маскота, и кольцо, чтобы в макете не было пустой дыры.
 * Комната всегда тёмная, независимо от темы приложения.
 */
@Composable
fun SecretRoomScreen(openedAt: Long?, showNoodle: Boolean, animations: Boolean, onBack: () -> Unit) {
    BackHandler(onBack = onBack)
    val context = LocalContext.current
    val view = LocalView.current
    val systemAnimations = remember {
        Settings.Global.getFloat(context.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) != 0f
    }
    val animate = animations && systemAnimations

    // Светлые значки строки состояния на время комнаты.
    DisposableEffect(Unit) {
        val bars = (view.context as? Activity)?.window?.let { WindowCompat.getInsetsController(it, view) }
        val wasLight = bars?.isAppearanceLightStatusBars
        bars?.isAppearanceLightStatusBars = false
        onDispose { if (wasLight != null) bars.isAppearanceLightStatusBars = wasLight }
    }

    val appear = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) { appear.animateTo(1f, tween(450)) }

    Box(
        Modifier
            .fillMaxSize()
            .graphicsLayer { alpha = appear.value }
            .background(Night)
            // Нажатия не должны проходить к экрану под комнатой.
            .pointerInput(Unit) { detectTapGestures {} },
    ) {
        Image(painterResource(R.drawable.secret_room_bg), null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
        Box(
            Modifier.fillMaxSize().background(
                Brush.verticalGradient(
                    0f to Night.copy(alpha = 0.55f), 0.18f to Color.Transparent,
                    0.5f to Color.Transparent, 1f to Night.copy(alpha = 0.92f),
                ),
            ),
        )
        BoxWithConstraints(Modifier.fillMaxSize().safeDrawingPadding()) {
            val portal = min(maxWidth * 0.82f, maxHeight * 0.45f)
            val screen = maxHeight
            Column(
                Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = screen)
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(14.dp, Alignment.Bottom),
            ) {
                if (showNoodle) Portal(portal, animate)
                MessageCard(openedAt)
                BackButton(onBack)
            }
        }
    }
}

@Composable
private fun Portal(size: androidx.compose.ui.unit.Dp, animate: Boolean) {
    val angle: State<Float>
    val glow: State<Float>
    if (animate) {
        val transition = rememberInfiniteTransition(label = "portal")
        angle = transition.animateFloat(0f, 360f, infiniteRepeatable(tween(60_000, easing = LinearEasing)), label = "angle")
        glow = transition.animateFloat(0.75f, 1f, infiniteRepeatable(tween(2_400), RepeatMode.Reverse), label = "glow")
    } else {
        angle = remember { mutableFloatStateOf(0f) }
        glow = remember { mutableFloatStateOf(1f) }
    }
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Image(
            painterResource(R.drawable.secret_portal_frame),
            null,
            Modifier.fillMaxSize().graphicsLayer { rotationZ = angle.value; alpha = glow.value },
            contentScale = ContentScale.Fit,
        )
        NoodleImage(NoodleMood.JOY, size = size * 0.64f)
    }
}

@Composable
private fun MessageCard(openedAt: Long?) {
    val shape = RoundedCornerShape(22.dp)
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        // Не ниже пропорций подложки; при крупном шрифте карточка растёт вместе с текстом.
        val minHeight = maxWidth * 9f / 16f
        Box(Modifier.fillMaxWidth().heightIn(min = minHeight).clip(shape), contentAlignment = Alignment.Center) {
            Image(
                painterResource(R.drawable.secret_scroll_card),
                null,
                Modifier.matchParentSize(),
                contentScale = ContentScale.FillBounds,
            )
            Column(
                Modifier.fillMaxWidth().padding(horizontal = 26.dp, vertical = 22.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(stringResource(R.string.secret_title), style = MaterialTheme.typography.titleLarge, color = Gold, textAlign = TextAlign.Center)
                Text(stringResource(R.string.secret_message), style = MaterialTheme.typography.bodyMedium, color = Color.White, textAlign = TextAlign.Center)
                val version = stringResource(R.string.secret_version, BuildConfig.VERSION_NAME)
                val opened = openedAt?.let {
                    stringResource(R.string.secret_opened, DateFormat.getDateInstance(DateFormat.LONG).format(Date(it)))
                }
                Text(
                    listOfNotNull(version, opened).joinToString("\n"),
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.75f),
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

@Composable
private fun BackButton(onBack: () -> Unit) {
    val shape = RoundedCornerShape(32.dp)
    Row(
        Modifier
            .clip(shape)
            .background(Night.copy(alpha = 0.85f))
            .clickable(role = Role.Button, onClick = onBack)
            .heightIn(min = 56.dp)
            .padding(start = 8.dp, end = 20.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.secret_back_portal), null, Modifier.size(44.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.secret_back), style = MaterialTheme.typography.titleMedium, color = Color.White)
    }
}

/** Подсказка с ключом во время серии нажатий. */
@Composable
fun SecretHint(left: Int, modifier: Modifier = Modifier) {
    Row(
        modifier.appCard(RoundedCornerShape(28.dp)).padding(start = 8.dp, end = 18.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Image(painterResource(R.drawable.secret_key_unlock), null, Modifier.size(40.dp))
        Spacer(Modifier.width(10.dp))
        Text(stringResource(R.string.secret_hint, left), style = MaterialTheme.typography.titleSmall)
    }
}
