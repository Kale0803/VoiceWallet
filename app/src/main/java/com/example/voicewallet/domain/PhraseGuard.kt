package com.example.voicewallet.domain

import java.math.BigDecimal

/** Почему сумму из фразы нельзя подставить без вопроса пользователю. */
enum class AmountIssue {
    /** Названо несколько операций сразу. */
    SEVERAL,

    /** «300 или 400». */
    EITHER,

    /** «три пятьдесят», «двести с половиной». */
    UNCLEAR,
}

/** [negated] — «не покупал», «отмени»: это не новая операция, записывать нечего. */
data class PhraseCheck(val negated: Boolean = false, val amount: AmountIssue? = null)

/**
 * Замечает фразы, по которым нельзя молча создавать операцию. Работает одинаково, разбирал фразу ИИ или
 * локальные правила. Лучше лишний раз спросить сумму, чем записать неверную.
 */
object PhraseGuard {
    private fun word(pattern: String) = Regex("""(?<![\p{L}])(?:$pattern)(?![\p{L}])""")

    private val commentMarker = Regex(
        """(?<![\p{L}])(?:с заметкой|с комментарием|заметка|комментарий|примечание|пометка|with note|note|comment)(?![\p{L}])\s*[:\-—,]?\s*""",
        RegexOption.IGNORE_CASE,
    )

    /** «такси 200, заметка: ехал в аэропорт» -> («такси 200», «ехал в аэропорт»). Числа в заметке — не сумма. */
    fun splitComment(raw: String): Pair<String, String?> {
        val m = commentMarker.find(raw) ?: return raw to null
        val main = raw.substring(0, m.range.first).trim().trimEnd(',', '.', ';')
        val comment = raw.substring(m.range.last + 1).trim()
        return if (main.isEmpty() || comment.isEmpty()) raw to null else main to comment
    }

    fun withComment(note: String, comment: String): String {
        val text = comment.replaceFirstChar { it.uppercase() }
        return if (note.isBlank()) text else "$note. $text"
    }

    private val negation = word(
        """не\s+(?:покупал\p{L}*|тратил\p{L}*|потратил\p{L}*|платил\p{L}*|заплатил\p{L}*|получал\p{L}*|получил\p{L}*|""" +
            """записывай|добавляй|сохраняй|(?:надо|нужно)\s+(?:записывать|добавлять|сохранять))|""" +
            """(?:don['’]?t|do not)\s+(?:record|add|save|log)|(?:didn['’]?t|did not)\s+(?:buy|spend|pay|get)|жазба|жазбагыла"""
    )

    /** Отмена — только повелительная форма в начале фразы: «удалил зуб 3000» и «отменил подписку» — не отмена. */
    private val cancelCommand = Regex(
        """^(?:(?:пожалуйста|please)[\s,]+)?(?:(?:отмени|отменить|удали|удалить|өчүр)(?![\p{L}])|""" +
            """(?:cancel|delete|undo)(?![\p{L}])(?=\s*\d|\s+(?:it|that|this|the|last)(?![\p{L}])|\s*$))"""
    )
    private val wordPair = Regex("""^\s*\p{L}+\s+(\d+)\s+\p{L}+\s+(\d+)(?:\s*сом\p{L}*)?[\s.!]*$""")
    private val either = Regex("""\d\s*[\p{L}.]{0,8}\s*(?<![\p{L}])(?:или|либо|or|же)(?![\p{L}])\s*\d""")
    private val separator = Regex("""[,;]|(?<![\p{L}])(?:и|а|плюс|потом|ещё|еще|and|then|plus|жана|анан)(?![\p{L}])""")
    /** «жарым кило эт» — это количество, поэтому «жарым» считается только после числа. */
    private val half = Regex(
        """(?<![\p{L}])(?:с половиной|and a half)(?![\p{L}])|(?:\d|(?<![\p{L}])(?:бир|эки|үч|уч|төрт|беш|жүз|жуз|миң))\s+жарым(?![\p{L}])"""
    )
    private val filler = word(
        """и|а|плюс|потом|ещё|еще|and|then|plus|жана|анан|сом\p{L}*|som|kgs|руб\p{L}*|тыс\p{L}*|тыйын\p{L}*"""
    )

    fun check(raw: String): PhraseCheck {
        val main = splitComment(raw).first.trim().lowercase()
        if (negation.containsMatchIn(main) || cancelCommand.containsMatchIn(main)) return PhraseCheck(negated = true)

        val words = NumberWords.expandColloquial(main)
        if (NumberWords.hasAdjacentNumbers(words) || half.containsMatchIn(words)) return PhraseCheck(amount = AmountIssue.UNCLEAR)

        var text = NumberWords.expandColloquial(NumberWords.normalizeAll(words))
        // Слова о дате убираем: «5 декабря» — не вторая сумма.
        SpokenDate.find(text, java.time.LocalDate.now()).ranges.sortedByDescending { it.first }
            .forEach { text = text.replaceRange(it, " ") }
        if (either.containsMatchIn(text)) return PhraseCheck(amount = AmountIssue.EITHER)

        val amounts = PhraseParser.amountCandidates(text).filter {
            val minor = PhraseParser.toMinor(it)
            minor != null && BigDecimal.valueOf(minor, 2) >= BigDecimal.TEN
        }
        val several = amounts.zipWithNext().any { (a, b) ->
            val between = text.substring(a.range.last + 1, b.range.first)
            // Между суммами есть разделитель и своё описание: «300 на такси и 200 на обед».
            separator.containsMatchIn(between) && filler.replace(between, " ").any { it.isLetter() }
        }
        // «такси 200 обед 300»: две пары «слово — сумма» без всякого разделителя.
        val pairs = wordPair.find(text)?.let { m -> m.groupValues.drop(1).all { (it.toLongOrNull() ?: 0) >= 50 } } == true
        return PhraseCheck(amount = if (several || pairs) AmountIssue.SEVERAL else null)
    }
}
