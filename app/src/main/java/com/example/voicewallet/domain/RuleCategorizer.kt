package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TxType

/**
 * Офлайн-категоризация по словарю основ слов (русский + английский).
 * Однословные основы сравниваются с началом слова, многословные — по вхождению.
 */
class RuleCategorizer : Categorizer {

    private val rules: Map<Category, List<String>> = mapOf(
        Category.FOOD to listOf(
            "продукт", "магазин", "супермаркет", "еда", "еды", "кафе", "ресторан", "обед", "ужин",
            "завтрак", "кофе", "чай", "пицц", "бургер", "шаурм", "столов", "булоч", "хлеб",
            "молок", "овощ", "фрукт", "перекус", "доставка еды",
            "азык", "тамак", "сүт", "grocer", "food", "coffee", "lunch", "dinner", "breakfast", "restaurant", "cafe",
            "pizza", "burger", "snack", "tea",
        ),
        Category.TRANSPORT to listOf(
            "такси", "метро", "автобус", "маршрутк", "троллейбус", "проезд", "бензин", "заправк",
            "парковк", "убер", "яндекс го",
            "жол кире", "унаа", "taxi", "uber", "bus", "fuel", "gas", "petrol", "parking", "metro", "train",
        ),
        Category.HOME to listOf(
            "аренд", "квартир", "ремонт", "мебел", "хозтовар", "посуд",
            "ижара", "rent", "furniture", "repair",
        ),
        Category.HEALTH to listOf(
            "аптек", "лекарств", "врач", "больниц", "стоматолог", "анализ", "витамин",
            "дарыкана", "дары", "дарыгер", "pharmacy", "doctor", "medicine", "dentist", "hospital",
        ),
        Category.FUN to listOf(
            "кино", "театр", "концерт", "игр", "подписк", "netflix", "spotify", "бар", "клуб",
            "развлеч",
            "cinema", "movie", "concert", "game", "subscription", "bar",
        ),
        Category.SHOPPING to listOf(
            "одежд", "обув", "куртк", "джинс", "покупк", "маркетплейс", "озон", "wildberries",
            "подарок", "подарк",
            "кийим", "белек", "amazon", "clothes", "shoes", "shopping", "gift",
        ),
        Category.BILLS to listOf(
            "коммунал", "свет", "электричеств", "вода", "воду", "интернет", "связь", "телефон",
            "мобильн", "налог", "штраф",
            "жарык", "utilities", "electricity", "internet", "phone", "tax", "bill",
        ),
        Category.EDUCATION to listOf(
            "курс", "учеб", "книг", "школ", "универ", "репетитор",
            "course", "book", "tuition", "school",
        ),

        Category.SALARY to listOf(
            "зарплат", "аванс", "оклад", "премия", "премию",
            "айлык", "маяна", "salary", "paycheck", "bonus",
        ),
        Category.GIFT to listOf(
            "подарок", "подарил", "подарк",
            "gift", "present",
        ),
        Category.FREELANCE to listOf(
            "фриланс", "заказ", "проект", "подработк",
            "freelance", "gig", "invoice",
        ),
        Category.OTHER_INCOME to listOf(
            "кэшбэк", "кешбэк", "возврат", "проценты", "дивиденд", "перевод",
            "cashback", "refund", "interest", "dividend",
        ),
    )

    override suspend fun categorize(text: String, type: TxType): CategoryGuess? {
        val normalized = text.lowercase()
        val words = normalized.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

        val best = Category.forType(type)
            .map { cat ->
                val score = rules[cat].orEmpty().count { stem ->
                    if (' ' in stem) normalized.contains(stem) else words.any { it.startsWith(stem) }
                }
                cat to score
            }
            .filter { it.second > 0 }
            .maxByOrNull { it.second }
            ?: return null

        return CategoryGuess(best.first, CategoryGuess.Source.RULES)
    }
}
