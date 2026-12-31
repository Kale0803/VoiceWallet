package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType
import java.math.BigDecimal
import java.math.RoundingMode
import java.time.LocalDate

data class ParsedPhrase(
    val type: TxType,
    /** null — сумму в фразе найти не удалось. */
    val amountMinor: Long?,
    /** Описание без суммы, валюты и слов про дату. */
    val note: String,
    /** 0 — сегодня, 1 — вчера, 2 — позавчера. */
    val daysAgo: Int,
    /** Дату назвали так, что без уточнения её записывать нельзя. */
    val dateIssue: DateIssue? = null,
)

/**
 * Разбирает распознанную фразу ("вчера такси 1 200", "salary 50 thousand")
 * на тип операции, сумму, дату и описание. Чистый Kotlin, без Android-зависимостей.
 *
 * Числа словами ("двести пятьдесят", "эки жүз элүү") переводятся в цифры в [NumberWords];
 * Android SpeechRecognizer обычно и сам возвращает цифры.
 */
object PhraseParser {

    /**
     * Группы тысяч: «1 200», а также «1,200» и «1.200» (так пишут некоторые распознаватели речи).
     * Три знака после разделителя в сомах не бывают, поэтому это не дробная часть.
     */
    private val amountRegex = Regex(
        """([1-9]\d{0,2}(?:[ \u00A0,.]\d{3})+(?!\d)|\d+)(?:[.,](\d{1,2}))?""" +
            """(?:\s*(тысяч\p{L}*|тыс\.?|thousand|k|миллион\p{L}*|млн\.?|million)(?=[\s.,!?]|$))?"""
    )

    private val currencyRegex = Regex(
        """(?<![\p{L}])(руб\p{L}*|сом(?:ов|а|у|ы|го|дук|ду)?|сум\p{L}*|р|usd|kgs|rub|som|dollars?|bucks|долл\p{L}*|евро|eur)(?![\p{L}])|[₽$€]"""
    )

    private val incomeStems = listOf(
        "получил", "заработал", "пришел", "пришёл", "айлык", "таптым", "зарплат", "аванс", "доход", "пришл", "пришё",
        "начислил", "премия", "премию", "кэшбэк", "кешбэк", "вернули", "возврат", "подарили",
        "received", "earned", "salary", "income", "refund", "cashback", "paycheck",
        "киреше", "маяна", "түшт", "сыйлык",
    )

    private val expenseStems = listOf(
        "потратил", "купил", "заплатил", "оплатил", "spent", "bought", "paid",
        "сарптад", "корот", "жумша", "төлөд", "сатып", "харжад", "чыгым",
    )

    /** Фраза в нижнем регистре с числами, записанными цифрами. */
    internal fun prepare(raw: String): String =
        NumberWords.expandColloquial(NumberWords.normalize(NumberWords.expandColloquial(raw.trim().lowercase())))

    fun parse(raw: String, today: LocalDate = LocalDate.now()): ParsedPhrase {
        val text = prepare(raw)
        val words = text.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

        val isIncome = gotPaid.containsMatchIn(text) ||
            words.any { w -> incomeStems.any { w.startsWith(it) } } &&
            words.none { w -> expenseStems.any { w.startsWith(it) } }

        val date = SpokenDate.find(text, today)
        val dated = date.ranges.sortedByDescending { it.first }.fold(text) { acc, r -> acc.replaceRange(r, " ") }
        val match = pickAmount(dated)
        val amountMinor = match?.let { toMinor(it) }

        var note = if (match != null) dated.removeRange(match.range) else dated
        note = note.replace(currencyRegex, " ")
        note = tidy(note)
        // «потратил на продукты» -> «продукты»; если кроме глагола ничего нет, оставляем как есть.
        note = tidy(note.replace(verbRegex, " ")).ifEmpty { note }
        note = note.replaceFirstChar { it.uppercase() }

        return ParsedPhrase(
            type = if (isIncome) TxType.INCOME else TxType.EXPENSE,
            amountMinor = amountMinor,
            note = note,
            daysAgo = date.daysAgo,
            dateIssue = date.issue,
        )
    }

    private val gotPaid = Regex("""(?<![\p{L}])(got paid|was paid|paid me)(?![\p{L}])""")

    private val verbRegex = Regex(
        """(?<![\p{L}])(потратил[аи]?|истратил[аи]?|заплатил[аи]?|оплатил[аи]?|купил[аи]?|получил[аи]?|заработал[аи]?|отдал[аи]?|""" +
            """i spent|i paid|i bought|i got paid|got paid|got|spent|paid|bought|сарптадым|короттум|жумшадым|төлөдүм|сатып алдым|алдым)(?![\p{L}])"""
    )
    private val edgeFiller = Regex("""^(?:(?:на|за|в|и|по|около|примерно|on|for|about|a|i)(?![\p{L}])\s*)+|(?:(?<![\p{L}])(?:на|за|в|и|по|около|примерно|on|for|about|a)\s*)+$""")

    private fun tidy(s: String): String = s.replace(Regex("\\s+"), " ")
        .trim(' ', ',', '.', '!', '?', '-')
        .replace(edgeFiller, "")
        .trim(' ', ',', '.', '!', '?', '-')

    /** Число с такими словами после него — это количество или дата, а не деньги. */
    private val notMoney = Regex(
        """^\s*(?:(?:шт|кг|г|л|раза?)(?![\p{L}])|(?:штук|килограм|грамм|литр|числа|цент|копе|тыйын|cents?|этаж|квартал|микрорайон|январ|феврал|марта|апрел|мая|июн|июл|август|сентябр|октябр|ноябр|декабр|час|минут|лет|год)|%|:\d)"""
    )
    private val priceWord = Regex("""(?<![\p{L}])(за|на|for)\s*$""")

    /**
     * Из нескольких чисел берёт: то, после которого названа валюта; иначе то, перед которым «за»/«на»;
     * иначе самое большое («iphone 15 50000»).
     */
    /** Все числа, которые могут быть деньгами: без количества, времени и номеров. */
    internal fun amountCandidates(text: String): List<MatchResult> = amountRegex.findAll(text)
        .filter { !notMoney.containsMatchIn(text.substring(it.range.last + 1)) }
        .filter { !(it.range.first >= 2 && text[it.range.first - 1] == ':' && text[it.range.first - 2].isDigit()) }
        .toList()

    private fun pickAmount(text: String): MatchResult? {
        val all = amountCandidates(text)
        if (all.size <= 1) return all.firstOrNull()
        return all.firstOrNull { m ->
            val tail = text.substring(m.range.last + 1).trimStart()
            currencyRegex.find(tail)?.range?.first == 0
        }
            ?: all.lastOrNull { priceWord.containsMatchIn(text.substring(0, it.range.first)) }
            ?: all.maxByOrNull { toMinor(it) ?: 0L }
    }

    /** null — число неправдоподобно большое: лучше спросить сумму, чем записать мусор. */
    internal fun toMinor(m: MatchResult): Long? {
        val intPart = m.groupValues[1].replace(Regex("[ \u00A0,.]"), "")
        val frac = m.groupValues[2]
        val suffix = m.groupValues[3]
        val multiplier = when {
            suffix.isEmpty() -> 1
            suffix.startsWith("миллион") || suffix.startsWith("млн") || suffix == "million" -> 1_000_000
            else -> 1_000
        }
        val number = BigDecimal(if (frac.isEmpty()) intPart else "$intPart.$frac")
            .multiply(BigDecimal(multiplier))
        if (number > BigDecimal.valueOf(Money.MAX_MINOR, 2)) return null
        return number.movePointRight(2).setScale(0, RoundingMode.HALF_UP).toLong()
    }
}
