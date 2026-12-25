package com.example.voicewallet.domain

import java.math.BigDecimal
import java.math.MathContext
import java.math.RoundingMode

/** Сумма в иностранной валюте, названная в фразе. [amountMinor] — в сотых долях этой валюты. */
data class ForeignAmount(val code: String, val amountMinor: Long)

/**
 * Замечает, что сумму назвали не в сомах: «кофе 5 долларов», «$12», «перевод 1500 рублей».
 * Валюта считается названной, только если стоит вплотную к числу: «долларовый счёт» ничего не значит.
 */
object ForeignCurrency {

    private val words = linkedMapOf(
        "USD" to """доллар\p{L}*|долл|бакс\p{L}*|dollars?|bucks?|usd""",
        "EUR" to """евро|euros?|eur""",
        "RUB" to """рубл\p{L}*|rubles?|roubles?|rub""",
        "KZT" to """тенге\p{L}*|теңге\p{L}*|tenge|kzt""",
        "GBP" to """фунт\p{L}*(?:\s+стерлинг\p{L}*)?|pounds?(?:\s+sterling)?|gbp""",
        "CNY" to """юан\p{L}*|yuan|cny|rmb""",
        "TRY" to """лир[аыу]?|liras?""",
        "AED" to """дирхам\p{L}*|dirhams?|aed""",
        "JPY" to """йен\p{L}*|иен\p{L}*|yen|jpy""",
        "UZS" to """uzs""",
    )
    private val symbols = mapOf('$' to "USD", '€' to "EUR", '₽' to "RUB", '₸' to "KZT", '£' to "GBP", '¥' to "CNY", '₺' to "TRY")

    private const val NUMBER = """([1-9]\d{0,2}(?:[ \u00A0,.]\d{3})+(?!\d)|\d+)(?:[.,](\d{1,2}))?"""
    private const val ADJECTIVE =
        """(?:(?:американск|российск|русск|казахск|казахстанск|китайск|английск|британск|турецк|японск|american|russian|chinese|british|us)\p{L}*\s+)?"""
    private const val CENTS = """(?:\s+(?:(?:и|and)\s+)?(\d{1,2})\s*(?:цент\p{L}*|копе\p{L}*|cents?|тиын\p{L}*))?"""
    private val anyWord = words.values.joinToString("|")
    private val symbolClass = symbols.keys.joinToString("", "[", "]")

    private val after = Regex("""(?<![\d\p{L}.,])$NUMBER\s*$ADJECTIVE(?:($symbolClass)|($anyWord)(?![\p{L}]))$CENTS""")
    private val before = Regex("""(?:($symbolClass)|(?<![\p{L}])(usd|eur|rub|kzt|gbp|cny)(?![\p{L}]))\s*$NUMBER""")
    private val uzbek = Regex("""(?<![\d\p{L}.,])$NUMBER\s*узбекск\p{L}*\s+сум\p{L}*""")
    private val som = Regex("""\d\s*(?:сом(?:ов|а|у|ы|го|дук|ду)?|som|kgs)(?![\p{L}])""")
    private val leftovers = Regex(
        """(?<![\p{L}])(?:$ADJECTIVE(?:$anyWord|узбекск\p{L}*\s+сум\p{L}*)|(?:(?<![\p{L}])(?:and|и)\s+)?\d{1,2}\s*(?:цент\p{L}*|копе\p{L}*|cents?))(?![\p{L}])|$symbolClass""",
        RegexOption.IGNORE_CASE,
    )

    /** null — в фразе нет суммы в другой валюте (или сумма в сомах названа прямо). */
    fun detect(raw: String): ForeignAmount? {
        val text = NumberWords.expandColloquial(NumberWords.normalize(NumberWords.expandColloquial(raw.trim().lowercase())))
        if (som.containsMatchIn(text)) return null
        uzbek.find(text)?.let { return amount("UZS", it.groupValues[1], it.groupValues[2], "") }
        after.find(text)?.let { m ->
            val code = m.groupValues[3].firstOrNull()?.let { symbols[it] } ?: codeOf(m.groupValues[4])
            return amount(code, m.groupValues[1], m.groupValues[2], m.groupValues[5])
        }
        before.find(text)?.let { m ->
            val code = m.groupValues[1].firstOrNull()?.let { symbols[it] } ?: m.groupValues[2].uppercase()
            return amount(code, m.groupValues[3], m.groupValues[4], "")
        }
        return null
    }

    /** Убирает из описания названия валют: «Кофе долларов» -> «Кофе». */
    fun cleanNote(note: String): String = leftovers.replace(note, " ")
        .replace(Regex("\\s+"), " ").trim(' ', ',', '.', '-')

    private fun codeOf(word: String): String = words.entries.first { Regex(it.value).matches(word) }.key

    private fun amount(code: String, whole: String, fraction: String, cents: String): ForeignAmount? {
        val integer = whole.replace(Regex("[ \u00A0,.]"), "")
        val part = fraction.ifEmpty { if (cents.isEmpty()) "" else cents.padStart(2, '0') }
        val value = BigDecimal(if (part.isEmpty()) integer else "$integer.$part")
        if (value.signum() <= 0 || value > BigDecimal.valueOf(Money.MAX_MINOR, 2)) return null
        return ForeignAmount(code, value.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong())
    }
}

/**
 * Предложенная конвертация, которую пользователь видит до сохранения. [rate] — сколько сомов за единицу валюты,
 * строкой, чтобы его можно было поправить руками; пустая строка — курса нет (ни сети, ни кэша).
 */
data class FxQuote(
    val code: String,
    val foreignMinor: Long,
    val rate: String,
    /** Дата курса (ISO) и источник; null, если курса нет или его ввели вручную. */
    val date: String? = null,
    val source: String? = null,
) {
    val somMinor: Long? get() = Fx.convert(foreignMinor, rate)

    /** Пометка для заметки операции. Курс указывается, только если записанная сумма действительно посчитана по нему. */
    fun noteTag(savedMinor: Long): String {
        val original = "${Money.plain(foreignMinor)} $code"
        return if (somMinor == savedMinor) "($original × ${rate.replace(',', '.')})" else "($original)"
    }
}

object Fx {
    private val tag = Regex("""\s*\(\d+(?:\.\d+)? [A-Z]{3}(?: × \d+(?:\.\d+)?)?\)$""")

    fun parseRate(text: String): BigDecimal? =
        text.trim().replace(',', '.').toBigDecimalOrNull()?.takeIf { it.signum() > 0 && it < BigDecimal(1_000_000) }

    fun convert(foreignMinor: Long, rate: String): Long? {
        val r = parseRate(rate) ?: return null
        val som = BigDecimal(foreignMinor).multiply(r).setScale(0, RoundingMode.HALF_UP)
        if (som.signum() <= 0 || som > BigDecimal(Money.MAX_MINOR)) return null
        return som.toLong()
    }

    /** 87.450000 -> «87.45»: шести значащих цифр хватает и для узбекского сума. */
    fun plainRate(rate: BigDecimal): String = rate.round(MathContext(6)).stripTrailingZeros().toPlainString()

    /** Приписывает пометку о валюте, не давая обрезке заметки её потерять. */
    fun withTag(note: String, tag: String): String {
        val room = FinanceRules.MAX_NOTE - tag.length - 1
        val base = note.trim().take(room).trim()
        return if (base.isEmpty()) tag else "$base $tag"
    }

    fun withoutTag(note: String): String = note.replace(tag, "")
}
