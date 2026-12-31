package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType

/**
 * Понятие, которому соответствует одна категория, и все слова, которыми его называют.
 * Поэтому «ветеринар», «ветклиника» и «прививка собаке» не плодят три категории.
 *
 * [words]: основа слова (совпадает с началом слова), «=слово» — только слово целиком,
 * «a+b» — нужны обе части. [builtIn] — понятие уже покрыто встроенной категорией.
 */
data class CategoryConcept(
    val id: String,
    val type: TxType,
    val ru: String,
    val en: String,
    val ky: String,
    val iconKey: String,
    val colorArgb: Long,
    val words: List<String>,
    val builtIn: String? = null,
) {
    fun name(language: String): String = when (language) {
        "ru" -> ru
        "ky" -> ky
        else -> en
    }

    /** Чем длиннее совпавшие основы, тем точнее понятие; 0 — не подходит. */
    fun score(tokens: List<String>): Int = words.maxOfOrNull { synonym ->
        val parts = synonym.split('+')
        val all = parts.all { part ->
            if (part.startsWith('=')) part.drop(1) in tokens else tokens.any { it.startsWith(part) }
        }
        if (all) parts.sumOf { it.removePrefix("=").length } else 0
    } ?: 0
}

object CategoryConcepts {
    private fun expense(id: String, ru: String, en: String, ky: String, icon: String, color: Long, vararg words: String) =
        CategoryConcept(id, TxType.EXPENSE, ru, en, ky, icon, color, words.toList())

    private fun income(id: String, ru: String, en: String, ky: String, icon: String, color: Long, vararg words: String) =
        CategoryConcept(id, TxType.INCOME, ru, en, ky, icon, color, words.toList())

    val all: List<CategoryConcept> = listOf(
        expense("vet", "Ветеринар", "Veterinary", "Ветеринар", "pets", 0xFF14B8A6L,
            "ветеринар", "ветклиник", "ветаптек", "veterinar", "=vet", "прививк+собак", "прививк+кот", "прививк+кош"),
        expense("pets", "Питомцы", "Pets", "Үй жаныбарлары", "pets", 0xFFF97316L,
            "питомц", "зоомагазин", "зоотовар", "собак", "собач", "кошк", "кошач", "=кот", "=коту", "=кота", "=pets", "=pet", "=ит"),
        expense("parking", "Парковка", "Parking", "Унаа токтотуу", "car", 0xFF3B82F6L,
            "парковк", "паркинг", "стоянк", "автостоянк", "parking", "унаа+токтот"),
        expense("car_service", "Автосервис", "Car service", "Автосервис", "repair", 0xFF64748BL,
            "автосервис", "шиномонтаж", "автомойк", "техосмотр", "мойк+машин", "ремонт+машин", "ремонт+авто", "car+wash", "car+repair"),
        expense("computer", "Компьютерная техника", "Computers", "Компьютердик техника", "laptop", 0xFF6366F1L,
            "компьютер", "ноутбук", "принтер", "монитор", "клавиатур", "computer", "laptop"),
        expense("gadgets", "Телефон и гаджеты", "Phones and gadgets", "Телефон жана гаджеттер", "phone", 0xFF8B5CF6L,
            "наушник", "смартфон", "гаджет", "чехол", "зарядк", "ремонт+телефон", "headphones", "smartphone"),
        CategoryConcept("education", TxType.EXPENSE, "Образование", "Education", "Билим берүү", "school", 0xFF6366F1L,
            listOf("обучен", "учеб", "английск", "репетитор", "урок", "курс", "tuition", "english", "lesson", "course", "англис", "окуу", "сабак"),
            builtIn = "education"),
        expense("sport", "Спорт", "Sport", "Спорт", "fitness", 0xFF10B981L,
            "=спорт", "спортзал", "фитнес", "тренажер", "тренажёр", "тренировк", "бассейн", "абонемент+зал", "gym", "fitness", "workout"),
        expense("beauty", "Красота", "Beauty", "Сулуулук", "scissors", 0xFFEC4899L,
            "парикмахер", "стрижк", "подстри", "барбер", "маникюр", "педикюр", "косметик", "салон+красот", "haircut", "barber", "чач"),
        expense("laundry", "Химчистка и стирка", "Laundry", "Кир жуу", "laundry", 0xFF06B6D4L,
            "химчистк", "прачечн", "стирк", "laundry", "кир+жуу"),
        expense("flowers", "Цветы", "Flowers", "Гүлдөр", "florist", 0xFFF472B6L,
            "=цветы", "=цветов", "букет", "flowers", "=гүл"),
        expense("kids", "Дети", "Kids", "Балдар", "kids", 0xFFF59E0BL,
            "детсад", "садик", "детск", "игрушк", "подгузник", "памперс", "бакча", "kindergarten", "toys"),
        expense("travel", "Путешествия", "Travel", "Саякат", "flight", 0xFF3B82F6L,
            "авиабилет", "билет+самол", "отель", "гостиниц", "путешеств", "=тур", "flight", "hotel", "саякат"),
        expense("charity", "Благотворительность", "Charity", "Кайрымдуулук", "gift", 0xFF84CC16L,
            "благотворит", "пожертвов", "садака", "садага", "charity", "donation"),

        income("rent_income", "Аренда", "Rent", "Ижара", "home", 0xFF8B5CF6L, "аренд", "квартирант", "=rent", "ижара"),
        income("sales", "Продажи", "Sales", "Сатуу", "shopping", 0xFF14B8A6L, "продал", "продаж", "sold", "=sale", "саттым"),
        income("interest", "Проценты", "Interest", "Пайыздар", "savings", 0xFF10B981L, "процент", "депозит", "вклад", "дивиденд", "interest", "dividend"),
        income("cashback", "Кэшбэк и возвраты", "Cashback and refunds", "Кэшбэк жана кайтаруу", "payments", 0xFF06B6D4L,
            "кэшбэк", "кешбэк", "возврат", "вернули", "cashback", "refund"),
        income("benefits", "Пенсия и пособия", "Pension and benefits", "Пенсия жана жөлөкпул", "payments", 0xFF64748BL,
            "пенси", "пособи", "стипенд", "жөлөкпул", "pension", "scholarship"),
    )

    /** Название своей категории: созданная из словаря и не переименованная следует за языком приложения. */
    fun localizedName(id: String, customName: String?, language: String): String? {
        if (customName == null) return null
        val concept = all.firstOrNull { "k_${it.id}" == id } ?: return customName
        return if (customName in listOf(concept.ru, concept.en, concept.ky)) concept.name(language) else customName
    }

    fun best(tokens: List<String>, type: TxType): CategoryConcept? = all.asSequence()
        .filter { it.type == type }
        .map { it to it.score(tokens) }
        .filter { it.second > 0 }
        .maxByOrNull { it.second }
        ?.first
}
