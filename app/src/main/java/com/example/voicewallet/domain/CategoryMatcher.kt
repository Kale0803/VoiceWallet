package com.example.voicewallet.domain

/** Сопоставляет сказанное слово («продукты», «кафе») с названиями категорий. */
object CategoryMatcher {
    private val splitter = Regex("[^\\p{L}\\p{N}]+")

    /** @param names id категории -> её название на языке интерфейса. */
    fun match(phrase: String, names: Map<String, String>): Set<String> {
        val words = phrase.lowercase().split(splitter).filter { it.length >= 3 }
        if (words.isEmpty()) return emptySet()
        return names.filter { (_, name) ->
            val nameWords = name.lowercase().split(splitter).filter { it.isNotEmpty() }
            words.any { w ->
                // основа слова: «продукты» -> «продук», чтобы ловить падежи и множественное число
                val stem = w.take(maxOf(3, w.length - 2))
                nameWords.any { it.startsWith(stem) }
            }
        }.keys
    }
}
