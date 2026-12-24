package com.example.voicewallet.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringArrayResource
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.example.voicewallet.R

/** Последние показанные подсказки: при следующем показе выбираются другие. */
private var lastHints: Set<String> = emptySet()

/**
 * По одной случайной фразе из каждого набора. Новые при каждом открытии экрана и возвращении в приложение.
 * Все фразы из наборов проверяются тестом: приложение обязано их понимать.
 */
@Composable
private fun randomHints(vararg pools: Int): List<String> {
    val lists = pools.map { stringArrayResource(it).toList() }
    var round by remember { mutableIntStateOf(0) }
    var resumed by remember { mutableIntStateOf(0) }
    // Первый ON_RESUME приходит сразу при открытии: набор тогда уже свежий.
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        if (resumed++ > 0) round++
    }
    return remember(round, lists) {
        lists.map { pool -> pool.filter { it !in lastHints }.ifEmpty { pool }.random() }
            .also { lastHints = it.toSet() }
    }
}

/** Примеры для пустого экрана. */
@Composable
fun homeHints(): List<String> = randomHints(R.array.hint_expense, R.array.hint_other, R.array.hint_income)

/** Примеры в окне помощника: расход, вопрос, перевод и ещё что-нибудь. */
@Composable
fun assistantHints(): List<String> =
    randomHints(R.array.hint_expense, R.array.hint_question, R.array.hint_transfer, R.array.hint_other)
