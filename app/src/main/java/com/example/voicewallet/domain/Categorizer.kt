package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TxType

/** [key] — id категории: встроенной или созданной пользователем. */
data class CategoryGuess(val key: String, val source: Source) {
    constructor(category: Category, source: Source) : this(category.key, source)

    /** Встроенная категория или null, если это своя. */
    val category: Category? get() = Category.fromKeyOrNull(key)

    enum class Source { HISTORY, RULES, LLM, DEFAULT, NEW }
}

interface Categorizer {
    /** Возвращает null, если категорию определить не удалось. */
    suspend fun categorize(text: String, type: TxType): CategoryGuess?
}

/**
 * Гибрид по убыванию доверия: то, как пользователь уже записывал такое раньше ([history]), затем встроенные
 * офлайн-правила, затем LLM (если он настроен). Иначе «Прочее», а пользователь выберет вручную.
 */
class HybridCategorizer(
    private val rules: Categorizer,
    private val llm: Categorizer?,
    private val history: Categorizer? = null,
) {
    suspend fun categorize(text: String, type: TxType): CategoryGuess =
        history?.categorize(text, type)
            ?: rules.categorize(text, type)
            ?: llm?.categorize(text, type)
            ?: CategoryGuess(Category.defaultFor(type), CategoryGuess.Source.DEFAULT)
}
