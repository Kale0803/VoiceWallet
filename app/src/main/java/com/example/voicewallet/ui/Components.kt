package com.example.voicewallet.ui

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.dp
import com.example.voicewallet.R
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.Money
import com.example.voicewallet.voice.VoiceLang

/** Переключатель «Расход / Доход». */
@Composable
fun TypeToggle(type: TxType, onChange: (TxType) -> Unit, modifier: Modifier = Modifier) {
    val expense = type == TxType.EXPENSE
    SegmentedControl(
        labels = listOf(stringResource(R.string.expense), stringResource(R.string.income)),
        selected = if (expense) 0 else 1,
        onSelect = { onChange(if (it == 0) TxType.EXPENSE else TxType.INCOME) },
        modifier = modifier,
        indicator = if (expense) appColors.expenseSoft else appColors.incomeSoft,
        selectedContent = if (expense) appColors.expense else appColors.income,
    )
}

/** Компактный переключатель языка голоса «RU | EN». */
@Composable
fun LangPill(lang: VoiceLang, onChange: (VoiceLang) -> Unit, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Row(
        modifier
            .clip(RoundedCornerShape(16.dp))
            .background(cs.surfaceContainer)
            .padding(3.dp),
    ) {
        VoiceLang.entries.forEach { l ->
            val selected = lang == l
            val bg by animateColorAsState(
                if (selected) cs.primaryContainer else Color.Transparent,
                label = "langBg",
            )
            Box(
                Modifier
                    .clip(RoundedCornerShape(13.dp))
                    .background(bg)
                    .clickable { onChange(l) }
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    l.label,
                    style = MaterialTheme.typography.labelLarge,
                    color = if (selected) cs.onPrimaryContainer else cs.onSurfaceVariant,
                )
            }
        }
    }
}

/**
 * Сумма, плавно «докручивающаяся» до нового значения. Анимируется доля пути, а не сама сумма:
 * конечное значение всегда точное, даже если оно не помещается во Float.
 */
@Composable
fun AnimatedMoney(
    minor: Long,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    prefix: String = "",
    suffix: String = "",
    /** Включено «скрывать баланс»: вместо суммы — точки, без анимации счётчика. */
    hidden: Boolean = false,
    /**
     * Задан — размер подбирается под ширину заранее: от размера [style] вниз по 1 sp до этого,
     * а если и он не помещается, то ещё ниже. Сумма не переносится и не обрезается.
     */
    minSize: TextUnit = TextUnit.Unspecified,
) {
    var from by remember { mutableLongStateOf(minor) }
    var to by remember { mutableLongStateOf(minor) }
    val progress = remember { Animatable(1f) }
    LaunchedEffect(minor) {
        if (minor != to) {
            from = to
            to = minor
            progress.snapTo(0f)
            progress.animateTo(1f, tween(600))
        }
    }
    val shown = if (progress.value >= 1f) to else from + ((to - from) * progress.value.toDouble()).toLong()
    if (minSize != TextUnit.Unspecified) {
        FittedText(prefix + if (hidden) Money.MASK else Money.format(shown), suffix, style, color, minSize, modifier)
        return
    }
    if (hidden) {
        Text("$prefix${Money.MASK}$suffix", style = style, color = color, modifier = modifier, maxLines = 1, softWrap = false)
        return
    }
    val text = "$prefix${Money.format(shown)}$suffix"
    // Очень большие суммы и крупный системный шрифт: уменьшаем, пока сумма не поместится в строку.
    var scale by remember(text.length, style) { mutableFloatStateOf(if (text.length > 13) 0.78f else 1f) }
    Text(
        text,
        style = style.copy(fontSize = style.fontSize * scale, lineHeight = style.lineHeight * scale),
        color = color,
        modifier = modifier,
        maxLines = 1,
        softWrap = false,
        onTextLayout = { if (it.didOverflowWidth && scale > 0.5f) scale *= 0.9f },
    )
}

/** Сумма одной строкой: размер подбирается под доступную ширину, название валюты мельче цифр. */
@Composable
private fun FittedText(number: String, suffix: String, style: TextStyle, color: Color, minSize: TextUnit, modifier: Modifier) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(modifier) {
        val max = constraints.maxWidth
        val text = buildAnnotatedString {
            append(number)
            withStyle(SpanStyle(fontSize = 0.6.em)) { append(suffix) }
        }
        fun styleFor(size: Float) =
            style.copy(fontSize = size.sp, lineHeight = (size * 1.2f).sp, fontFeatureSettings = "tnum")
        fun fits(size: Float) =
            measurer.measure(text, styleFor(size), softWrap = false, maxLines = 1).size.width <= max
        val size = remember(text, max, style, LocalDensity.current) {
            var candidate = style.fontSize.value
            while (candidate > minSize.value && !fits(candidate)) candidate -= 1f
            while (candidate > 8f && !fits(candidate)) candidate -= 1f
            candidate
        }
        Text(text, style = styleFor(size), color = color, maxLines = 1, softWrap = false)
    }
}
