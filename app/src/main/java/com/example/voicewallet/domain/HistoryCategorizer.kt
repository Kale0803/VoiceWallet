package com.example.voicewallet.domain

import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType

/**
 * Учится на ваших операциях, ничего отдельно не храня: что вы уже записали с такой заметкой и в какую категорию,
 * туда фраза и попадёт. Исправили категорию один раз, и в следующий раз приложение предложит её.
 * Поэтому у «обучения» нет своих данных: оно меняется вместе с историей (правка и удаление операций тоже учитываются),
 * входит в резервную копию и не уходит в сеть.
 */
object HistoryLearner {
    /** Слова сравниваются по первым 5 буквам, чтобы «магазин» и «магазине» считались одним словом. */
    private const val STEM_LENGTH = 5
    private const val MAX_ROWS = 2_000
    private const val EXACT_WINDOW = 3
    private const val MIN_WEIGHT = 2
    private const val MIN_SHARE = 0.7

    private val stopWords = setOf("для", "что", "при", "под", "над", "про", "the", "for", "and", "with", "from", "this", "that")

    fun normalize(note: String): String = Fx.withoutTag(note).lowercase().replace(Regex("[^\\p{L}\\p{N}]+"), " ").trim()

    /** Значимые слова заметки: не короче 3 букв, не числа и не служебные слова. */
    fun stems(note: String): Set<String> =
        normalize(note).split(' ')
            .filter { it.length >= 3 && !it.all(Char::isDigit) && it !in stopWords }
            .map { it.take(STEM_LENGTH) }
            .toSet()

    /**
     * Ключ категории или null, если истории недостаточно.
     * 1. Заметка целиком уже встречалась: берём большинство из трёх последних таких операций (при равенстве побеждает свежая).
     * 2. Иначе голосуют значимые слова. Слово считается, только если подкреплено весом не меньше 2 (две операции или заметка,
     *    состоящая из одного этого слова) и категория набирает не меньше 70%: одна случайная запись правила не создаёт.
     */
    fun guess(note: String, type: TxType, history: List<TransactionEntity>, usable: (String) -> Boolean): String? {
        val target = normalize(note)
        val words = stems(note)
        // Заметка из одних чисел и коротких слов («250», «за») ничего не говорит о категории.
        if (target.isEmpty() || words.isEmpty()) return null
        val rows = history.asSequence()
            .filter { it.type == type && it.note.isNotBlank() && usable(it.categoryKey) }
            .sortedByDescending { it.timestamp }
            .take(MAX_ROWS)
            .map { it to stems(it.note) }
            .toList()

        val exact = rows.filter { normalize(it.first.note) == target }.take(EXACT_WINDOW)
        if (exact.isNotEmpty()) {
            val counts = exact.groupingBy { it.first.categoryKey }.eachCount()
            val best = counts.values.max()
            return exact.first { counts.getValue(it.first.categoryKey) == best }.first.categoryKey
        }

        val score = HashMap<String, Int>()
        for (word in words) {
            val weights = HashMap<String, Int>()
            for ((tx, rowStems) in rows) {
                if (word !in rowStems) continue
                weights.merge(tx.categoryKey, if (rowStems.size == 1) MIN_WEIGHT else 1, Int::plus)
            }
            val total = weights.values.sum()
            val top = weights.maxByOrNull { it.value } ?: continue
            if (total >= MIN_WEIGHT && top.value.toDouble() / total >= MIN_SHARE) score.merge(top.key, top.value, Int::plus)
        }
        return score.maxByOrNull { it.value }?.key
    }
}

/**
 * [history] и [categories] читаются при каждом вызове, поэтому свежая правка видна сразу.
 * Подходит только существующая, не скрытая категория того же типа, иначе пусть решают обычные правила.
 */
class HistoryCategorizer(
    private val history: suspend () -> List<TransactionEntity>,
    private val categories: suspend () -> List<CategoryEntity>,
) : Categorizer {
    override suspend fun categorize(text: String, type: TxType): CategoryGuess? {
        val usable = categories().filter { it.type == type && !it.isHidden && CategoryRules.canHide(it.id) }.map { it.id }.toSet()
        val key = HistoryLearner.guess(text, type, history()) { it in usable } ?: return null
        return CategoryGuess(key, CategoryGuess.Source.HISTORY)
    }
}
