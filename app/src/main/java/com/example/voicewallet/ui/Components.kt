package com.example.voicewallet.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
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
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
    val cs = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .background(cs.surfaceContainer)
            .padding(4.dp),
    ) {
        listOf(TxType.EXPENSE to R.string.expense, TxType.INCOME to R.string.income).forEach { (t, label) ->
            val selected = type == t
            val isExpense = t == TxType.EXPENSE
            val bg by animateColorAsState(
                when {
                    !selected -> Color.Transparent
                    isExpense -> cs.errorContainer
                    else -> cs.primaryContainer
                },
                label = "toggleBg",
            )
            val fg by animateColorAsState(
                when {
                    !selected -> cs.onSurfaceVariant
                    isExpense -> cs.onErrorContainer
                    else -> cs.onPrimaryContainer
                },
                label = "toggleFg",
            )
            Box(
                Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(14.dp))
                    .background(bg)
                    .clickable { onChange(t) }
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(stringResource(label), color = fg, style = MaterialTheme.typography.labelLarge)
            }
        }
    }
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

/** Сумма, плавно «докручивающаяся» до нового значения. */
@Composable
fun AnimatedMoney(
    minor: Long,
    style: TextStyle,
    color: Color,
    modifier: Modifier = Modifier,
    prefix: String = "",
    suffix: String = "",
) {
    val animated by animateFloatAsState(minor.toFloat(), tween(600), label = "money")
    Text(
        "$prefix${Money.format(animated.toLong())}$suffix",
        style = style,
        color = color,
        modifier = modifier,
    )
}
