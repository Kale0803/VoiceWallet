package com.example.voicewallet.domain

/** Категория расходов, заведённая пользователем: «Апам», «Нурбек», «Айдай жеңе». */
data class RecipientRef(val categoryId: String, val name: String)

/**
 * Деньги, отправленные человеку из категорий расходов, уходят от пользователя:
 * это расход, а не перевод между своими счетами.
 */
object Recipients {
    private val splitter = Regex("[^\\p{L}\\p{N}]+")

    /** Обращения, которые в речи могут опустить или распознать по-разному. */
    private val kinship = setOf("жене", "женге", "джене", "эже", "байке", "аке", "эне")

    private val suffixes = setOf(
        "", "а", "я", "у", "ю", "е", "ы", "и", "й", "о", "ой", "ей", "ом", "ем",
        "га", "ге", "го", "ка", "ке", "ко", "на", "не", "ан", "ен",
        "дан", "ден", "дон", "тан", "тен", "тон", "нан", "нен",
    )
    private val ablative = listOf("дан", "ден", "дон", "тан", "тен", "тон", "нан", "нен")

    private val sendWord = Regex(
        "(?<![\\p{L}])(перев[её]л[аи]?|перевод[а-я]*|переведи|перевести|перекинул[аи]?|перекинь|отправил[аи]?|отправь|" +
            "скинул[аи]?|скинь|кинул[аи]?|кинь|отдал[аи]?|дал[аи]?|transfer(?:red)?|sent|send|gave|" +
            "котор|которуп|которуу|которду[мк]?|котордум|которгом|жибердим|жибер|жөнөттүм|жөнөт|өткөрдүм|өткөр|салдым|бердим)(?![\\p{L}])"
    )
    private val toMe = Regex("(?<![\\p{L}])(мне|мага|me|получил[аи]?|пришел|пришёл|пришла|пришли|received|келди|түштү|алдым)(?![\\p{L}])")

    private val sentToMe = Regex(
        "(?<![\\p{L}])(перев[её]л[аи]?|перевод[а-я]*|отправил[аи]?|скинул[аи]?|кинул[аи]?|sent|transferred|которду[мк]?|которду|котор|жиберди)(?![\\p{L}])"
    )
    private val forMe = Regex("(?<![\\p{L}])(мне|мага|me)(?![\\p{L}])")
    private val gotTransfer = Regex("(?<![\\p{L}])(получил[аи]?|пришел|пришёл|received)(?![\\p{L}]).*(перевод|transfer)")

    /** «Айбек перевел мне», «получил перевод»: деньги пришли пользователю, даже если имени нет в категориях. */
    fun isMoneyToMe(text: String): Boolean {
        val lower = text.lowercase()
        return forMe.containsMatchIn(lower) && sentToMe.containsMatchIn(lower) || gotTransfer.containsMatchIn(lower)
    }

    private fun normalize(word: String) = word.replace('ё', 'е').replace('ң', 'н').replace('ө', 'о').replace('ү', 'у')

    private fun words(text: String) = text.lowercase().split(splitter).filter { it.isNotEmpty() }.map(::normalize)

    private fun sameWord(spoken: String, name: String): Boolean {
        fun fits(stem: String) = spoken.startsWith(stem) && spoken.substring(stem.length) in suffixes
        return fits(name) || (name.length > 3 && name.last() in "аяыиуюоеьйэ" && fits(name.dropLast(1)))
    }

    fun saysSend(text: String): Boolean = sendWord.containsMatchIn(text.lowercase())

    /** Кого назвали. null — никого или подходят несколько категорий: получателя не угадываем. */
    fun find(text: String, recipients: List<RecipientRef>): RecipientRef? {
        val spoken = words(text)
        val scored = recipients.mapNotNull { r ->
            val name = words(r.name)
            val required = name.filter { it !in kinship }.ifEmpty { name }
            if (required.isEmpty() || required.any { n -> spoken.none { sameWord(it, n) } }) return@mapNotNull null
            r to name.count { n -> spoken.any { sameWord(it, n) } }
        }
        val best = scored.maxOfOrNull { it.second } ?: return null
        return scored.filter { it.second == best }.singleOrNull()?.first
    }

    /** «Нурбек перевел мне», «перевод от Нурбека», «Нурбектен келди» — это деньги пользователю. */
    fun isIncoming(text: String, recipient: RecipientRef): Boolean {
        if (toMe.containsMatchIn(text.lowercase())) return true
        val spoken = words(text)
        val names = words(recipient.name)
        return spoken.withIndex().any { (i, w) ->
            names.any { n ->
                sameWord(w, n) && (spoken.getOrNull(i - 1) in listOf("от", "from") ||
                    ablative.any { w.endsWith(it) && !n.endsWith(it) })
            }
        }
    }

    /** Описание без слов «перевел», «перевод»: остаётся кому и за что. */
    fun cleanNote(note: String, recipient: RecipientRef): String {
        val rest = note.lowercase().replace(sendWord, " ").replace(Regex("\\s+"), " ").trim(' ', ',', '.', '-')
        return rest.ifEmpty { recipient.name.trim() }.replaceFirstChar { it.uppercase() }
    }
}
