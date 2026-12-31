package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.TxType
import kotlin.math.abs

/** Id плитки «новая категория» в форме. В БД не попадает: при сохранении заменяется настоящим id. */
const val NEW_CATEGORY_KEY = "new"

/** Категория, которую предлагается создать вместе с сохранением операции. */
data class NewCategory(
    /** Понятие из словаря: у такой категории постоянный id, и переименование не приводит к дублю. */
    val conceptId: String?,
    val type: TxType,
    val name: String,
    val iconKey: String,
    val colorArgb: Long,
) {
    val stableId: String? get() = conceptId?.let { "k_$it" }
}

/** Выбор категории: существующая ([key]) или новая ([new], тогда [key] = [NEW_CATEGORY_KEY]). */
data class CategoryChoice(val key: String, val source: CategoryGuess.Source, val new: NewCategory? = null)

/** Сравнение названий категорий и разбор описания. Чистый Kotlin. */
object CategoryNames {
    const val MAX_LENGTH = 40
    private val splitter = Regex("[^\\p{L}\\p{N}]+")

    fun tokens(text: String): List<String> = text.lowercase().replace('ё', 'е').split(splitter).filter { it.isNotEmpty() }

    /** «парковку» и «Парковка» — одно слово: общая основа и похожая длина. */
    private fun sameWord(a: String, b: String): Boolean {
        if (a == b) return true
        val short = minOf(a.length, b.length)
        if (short < 3) return false
        val stem = maxOf(3, short - 2)
        return a.take(stem) == b.take(stem) && abs(a.length - b.length) <= if (short <= 4) 1 else 3
    }

    private fun significant(name: String) = tokens(name).filter { it.length >= 3 }

    /** Все слова названия встречаются в описании. */
    fun mentions(note: String, name: String): Boolean {
        val words = significant(name)
        val inNote = tokens(note)
        return words.isNotEmpty() && words.all { w -> inNote.any { sameWord(it, w) } }
    }

    fun sameName(a: String, b: String): Boolean {
        val x = tokens(a)
        val y = tokens(b)
        return x.size == y.size && x.isNotEmpty() && x.zip(y).all { (p, q) -> sameWord(p, q) }
    }

    /** Существующая категория того же типа с таким или почти таким названием. */
    fun find(name: String, type: TxType, categories: List<CategoryEntity>, displayName: (CategoryEntity) -> String): CategoryEntity? {
        val same = categories.filter { it.type == type }
        return same.firstOrNull { tokens(displayName(it)) == tokens(name) }
            ?: same.firstOrNull { sameName(displayName(it), name) }
    }

    private val stopWords = (
        "для при без под про мне мой моя мои свой это эта этот тот еще уже очень там тут потом раз штук штука " +
            "покупка покупки купить оплата оплатить платеж расход расходы траты доход доходы деньги денег сумма разное " +
            "прочее другое услуги услуга перевод долг долги всякое мелочь вещи сегодня вчера позавчера утром вечером днем " +
            "ночью мама маме маму папа папе папу брат брату сестра сестре друг другу жена жене муж мужу сын сыну дочь дочке " +
            "такой какой который операция новая новый сом сомов рублей наличными картой карту счет счета " +
            "for the and with from this that some new pay paid payment buy bought spent money misc other stuff thing things " +
            "today yesterday cash card үчүн акча төлөм сатып алдым бердим бүгүн кечээ"
        ).split(' ').toSet()

    private val verb = Regex(
        "(отдал|дал|скинул|заказал|взял|снял|купил|потратил|заплатил|оплатил|получил|занял|вернул|подарил|сделал|поменял|" +
            "починил|ходил|сходил|съездил|поел|выпил|пошел|отправил|перевел|заправил|записал|добавь|запиши)[аио]?"
    )
    private val adjective = Regex(".{3,}(ый|ий|ой|ая|яя|ое|ее|ые|ие|ую|юю)")

    private fun nominative(word: String): String = when {
        word.endsWith("ую") -> word.dropLast(2) + "ая"
        word.endsWith("юю") -> word.dropLast(2) + "яя"
        listOf("ку", "цу", "гу").any { word.endsWith(it) } -> word.dropLast(1) + "а"
        word.endsWith("ию") -> word.dropLast(1) + "я"
        else -> word
    }

    /** Название от ИИ: короткое и из букв, иначе не берём. */
    fun fromHint(raw: String): String? = raw.trim().trim('«', '»', '"', '.').replace(Regex("\\s+"), " ")
        .takeIf { it.length in 3..MAX_LENGTH && it.split(' ').size <= 3 && it.any(Char::isLetter) }
        ?.replaceFirstChar { it.uppercase() }

    /** Название новой категории из описания («за химчистку» -> «Химчистка»); null, если взять нечего. */
    fun fromDescription(note: String): String? {
        val words = note.lowercase().split(splitter).filter { w ->
            w.length >= 3 && w.none(Char::isDigit) && w.replace('ё', 'е') !in stopWords && !verb.matches(w.replace('ё', 'е'))
        }
        val first = words.firstOrNull() ?: return null
        val picked = if (adjective.matches(first) && words.size > 1) listOf(first, words[1]) else listOf(first)
        return picked.joinToString(" ") { nominative(it) }.take(MAX_LENGTH).replaceFirstChar { it.uppercase() }
    }
}

/**
 * Подбирает категорию по описанию. По убыванию доверия:
 *  1. как вы записывали это раньше;
 *  2. ваша категория, названная в описании;
 *  3. словарь понятий с синонимами;
 *  4. название, предложенное ИИ, если такая категория уже есть;
 *  5. встроенные правила;
 *  6. новая категория: по подсказке ИИ, иначе по словам описания.
 * «Прочее» остаётся, только когда в описании нет ничего, из чего сделать название.
 * Сама ничего не записывает.
 */
class SmartCategorizer(
    private val history: Categorizer?,
    private val rules: HybridCategorizer,
    private val categories: suspend () -> List<CategoryEntity>,
    private val displayName: (CategoryEntity) -> String,
    private val language: () -> String,
) {
    suspend fun choose(note: String, type: TxType, aiName: String? = null): CategoryChoice {
        val other = Category.defaultFor(type).key
        history?.categorize(note, type)?.let { return CategoryChoice(it.key, it.source) }

        val all = categories().filter { it.type == type }
        // Названия встроенных («Дом», «Еда») слишком общие, поэтому в тексте ищем только свои и переименованные.
        all.filter { it.customName != null && it.id != other && CategoryNames.mentions(note, displayName(it)) }
            .maxByOrNull { displayName(it).length }
            ?.let { return CategoryChoice(it.id, CategoryGuess.Source.RULES) }

        CategoryConcepts.best(CategoryNames.tokens(note), type)?.let { return resolve(it, all) }

        val hint = aiName?.let { CategoryNames.fromHint(it) }
        if (hint != null) {
            CategoryNames.find(hint, type, all, displayName)?.takeIf { it.id != other }
                ?.let { return CategoryChoice(it.id, CategoryGuess.Source.LLM) }
        }

        val guess = rules.categorize(note, type)
        if (guess.source != CategoryGuess.Source.DEFAULT && guess.key != other) return CategoryChoice(guess.key, guess.source)

        val name = hint?.takeIf { CategoryNames.find(it, type, all, displayName) == null }
            ?: CategoryNames.fromDescription(note)
            ?: return CategoryChoice(other, CategoryGuess.Source.DEFAULT)
        CategoryNames.find(name, type, all, displayName)?.let { return CategoryChoice(it.id, CategoryGuess.Source.RULES) }
        // Подсказка ИИ или слово из описания могут называть известное понятие другими словами.
        CategoryConcepts.best(CategoryNames.tokens(name), type)?.let { return resolve(it, all) }
        val color = NEW_COLORS[Math.floorMod(name.lowercase().hashCode(), NEW_COLORS.size)]
        return proposal(NewCategory(null, type, name, "star", color))
    }

    private fun resolve(concept: CategoryConcept, all: List<CategoryEntity>): CategoryChoice {
        val found = concept.builtIn?.let { id -> all.firstOrNull { it.id == id } }
            ?: all.firstOrNull { it.id == "k_${concept.id}" }
            ?: listOf(concept.ru, concept.en, concept.ky).firstNotNullOfOrNull { CategoryNames.find(it, concept.type, all, displayName) }
        return if (found != null) CategoryChoice(found.id, CategoryGuess.Source.RULES)
        else proposal(NewCategory(concept.id, concept.type, concept.name(language()), concept.iconKey, concept.colorArgb))
    }

    private fun proposal(new: NewCategory) = CategoryChoice(NEW_CATEGORY_KEY, CategoryGuess.Source.NEW, new)

    private companion object {
        val NEW_COLORS = listOf(0xFFF59E0BL, 0xFF3B82F6L, 0xFF8B5CF6L, 0xFFEC4899L, 0xFF14B8A6L, 0xFF6366F1L, 0xFF06B6D4L, 0xFFF97316L)
    }
}
