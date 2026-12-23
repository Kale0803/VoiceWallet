package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType
import java.math.BigDecimal
import java.math.RoundingMode

data class ParsedPhrase(
    val type: TxType,
    /** null — сумму в фразе найти не удалось. */
    val amountMinor: Long?,
    /** Описание без суммы, валюты и слов про дату. */
    val note: String,
    /** 0 — сегодня, 1 — вчера, 2 — позавчера. */
    val daysAgo: Int,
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
        """(?<![\p{L}])(руб\p{L}*|сом(?:ов|а)?|сум\p{L}*|р|usd|kgs|rub|som|dollars?|bucks|долл\p{L}*|евро|eur)(?![\p{L}])|[₽$€]"""
    )

    private val dateRegex = Regex(
        """(?<![\p{L}])(позавчера|вчера|сегодня|yesterday|today|бүрсүгүнү|кечээ|бүгүн)(?![\p{L}])"""
    )

    private val incomeStems = listOf(
        "получил", "заработал", "зарплат", "аванс", "доход", "пришл", "пришё",
        "начислил", "премия", "премию", "кэшбэк", "кешбэк", "вернули", "возврат", "подарили",
        "received", "earned", "salary", "income", "refund", "cashback", "paycheck",
        "киреше", "маяна", "түшт", "сыйлык",
    )

    private val expenseStems = listOf(
        "потратил", "купил", "заплатил", "оплатил", "spent", "bought", "paid",
        "сарптад", "төлөд", "сатып", "харжад", "чыгым",
    )

    fun parse(raw: String): ParsedPhrase {
        val text = NumberWords.normalize(raw.trim().lowercase())
        val words = text.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

        val isIncome = words.any { w -> incomeStems.any { w.startsWith(it) } } &&
            words.none { w -> expenseStems.any { w.startsWith(it) } }

        val daysAgo = when {
            "позавчера" in text || "бүрсүгүнү" in text -> 2
            "вчера" in text || "yesterday" in text || "кечээ" in text -> 1
            else -> 0
        }

        val match = amountRegex.find(text)
        val amountMinor = match?.let { toMinor(it) }

        var note = if (match != null) text.removeRange(match.range) else text
        note = note.replace(currencyRegex, " ")
            .replace(dateRegex, " ")
            .replace(Regex("\\s+"), " ")
            .trim(' ', ',', '.', '!', '-')
        note = note.replaceFirstChar { it.uppercase() }

        return ParsedPhrase(
            type = if (isIncome) TxType.INCOME else TxType.EXPENSE,
            amountMinor = amountMinor,
            note = note,
            daysAgo = daysAgo,
        )
    }

    /** null — число неправдоподобно большое: лучше спросить сумму, чем записать мусор. */
    private fun toMinor(m: MatchResult): Long? {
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
