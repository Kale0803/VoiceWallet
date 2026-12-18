package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TxType

data class CategoryGuess(val category: Category, val source: Source) {
    enum class Source { RULES, LLM, DEFAULT }
}

interface Categorizer {
    /** Возвращает null, если категорию определить не удалось. */
    suspend fun categorize(text: String, type: TxType): CategoryGuess?
}

/**
 * Гибрид: сначала быстрые офлайн-правила, и только если они ничего не нашли —
 * LLM (если он настроен). Иначе — «Прочее», а пользователь выберет вручную.
 */
class HybridCategorizer(
    private val rules: Categorizer,
    private val llm: Categorizer?,
) {
    suspend fun categorize(text: String, type: TxType): CategoryGuess =
        rules.categorize(text, type)
            ?: llm?.categorize(text, type)
            ?: CategoryGuess(Category.defaultFor(type), CategoryGuess.Source.DEFAULT)
}
