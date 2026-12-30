package com.example.voicewallet.domain

/** Находит категорию в разговорной фразе: по названиям (на любом языке) и бытовым словам. */
object CategoryFinder {
    private val splitter = Regex("[^\\p{L}\\p{N}]+")

    /** Основы бытовых названий встроенных категорий. Слово должно начинаться с основы. */
    private val aliases: Map<String, List<String>> = mapOf(
        "food" to listOf("еда", "еду", "еды", "еде", "едой", "продукт", "покушать", "кафе", "ресторан", "тамак", "азык", "food", "grocer"),
        "transport" to listOf("транспорт", "такси", "проезд", "бензин", "маршрутк", "унаа", "transport", "taxi"),
        "home" to listOf("жиль", "жильё", "квартир", "аренд", "турак", "rent", "housing"),
        "health" to listOf("здоров", "аптек", "лекарств", "врач", "ден соолук", "дарыкана", "health", "pharmacy"),
        "fun" to listOf("развлеч", "развлек", "кино", "көңүл", "entertain", "fun"),
        "shopping" to listOf("покупк", "шопинг", "одежд", "кийим", "shopping", "cloth"),
        "bills" to listOf("коммунал", "счета за", "bills", "utilit"),
        "education" to listOf("образован", "учеб", "учёб", "курсы", "билим", "окуу", "educat"),
    )

    /** @param names id категории -> все её названия одной строкой. */
    fun find(text: String, names: Map<String, String>): String? {
        val words = text.lowercase().split(splitter).filter { it.length >= 3 }
        // Сначала точные названия, чтобы своя категория «Кафе» выигрывала у бытового «кафе» → еда.
        for (w in words) {
            names.entries.firstOrNull { (_, n) -> n.lowercase().split(splitter).any { sameWord(w, it) } }?.let { return it.key }
        }
        for (w in words) {
            aliases.entries.firstOrNull { (id, stems) -> id in names && stems.any { w.startsWith(it) } }?.let { return it.key }
        }
        return null
    }

    /** «Спорт» ~ «спорта», «связь» ~ «связи»: общая основа и разница только в окончании. */
    private fun sameWord(spoken: String, name: String): Boolean {
        if (name.length < 3) return false
        if (spoken == name) return true
        val stem = name.take(maxOf(3, name.length - 2))
        return name.length >= 4 && spoken.startsWith(stem) && spoken.length <= name.length + 3
    }
}
