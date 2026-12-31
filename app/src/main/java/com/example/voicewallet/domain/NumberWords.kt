package com.example.voicewallet.domain

/**
 * Числа, названные словами, в цифры: «двести пятьдесят сом» -> «250 сом». Русский, английский, кыргызский.
 * Распознаватель речи обычно сам пишет цифры, а это запасной путь на случай, когда он вернул слова.
 *
 * Осторожно по замыслу, чтобы не выдумать сумму:
 *  - если во фразе уже есть цифры, текст не трогаем;
 *  - слова должны складываться в правильное число («три пять» — это не 8, оно не склеивается);
 *  - из нескольких чисел берётся то, за которым стоит валюта, иначе последнее;
 *  - число меньше 10 берётся только рядом с валютой («кофе один» — не 1 сом);
 *  - кыргызское «он» (10) совпадает с русским «он», поэтому одно, без второго числового слова, не считается.
 */
object NumberWords {
    private enum class Kind { ADD, HUNDRED, SCALE, CONNECTOR }
    private enum class Cls { NONE, HUNDREDS, TENS, TEENS, UNITS }

    private class Word(val value: Long, val kind: Kind, val weak: Boolean = false)

    private fun add(map: MutableMap<String, Word>, value: Long, vararg forms: String, weak: Boolean = false) =
        forms.forEach { map[it] = Word(value, Kind.ADD, weak) }

    private val dictionary: Map<String, Word> = buildMap {
        // русский
        add(this, 1, "один", "одна", "одну", "одно"); add(this, 2, "два", "две"); add(this, 3, "три"); add(this, 4, "четыре")
        add(this, 5, "пять"); add(this, 6, "шесть"); add(this, 7, "семь"); add(this, 8, "восемь"); add(this, 9, "девять")
        add(this, 10, "десять"); add(this, 11, "одиннадцать"); add(this, 12, "двенадцать"); add(this, 13, "тринадцать")
        add(this, 14, "четырнадцать"); add(this, 15, "пятнадцать"); add(this, 16, "шестнадцать"); add(this, 17, "семнадцать")
        add(this, 18, "восемнадцать"); add(this, 19, "девятнадцать")
        add(this, 20, "двадцать"); add(this, 30, "тридцать"); add(this, 40, "сорок"); add(this, 50, "пятьдесят")
        add(this, 60, "шестьдесят"); add(this, 70, "семьдесят"); add(this, 80, "восемьдесят"); add(this, 90, "девяносто")
        add(this, 100, "сто"); add(this, 200, "двести"); add(this, 300, "триста"); add(this, 400, "четыреста")
        add(this, 500, "пятьсот"); add(this, 600, "шестьсот"); add(this, 700, "семьсот"); add(this, 800, "восемьсот")
        add(this, 900, "девятьсот")
        for (f in listOf("тысяча", "тысячу", "тысячи", "тысяч", "тыс", "тыща", "тыщу", "тыщи", "тыщ", "косарь", "косаря", "косарей")) put(f, Word(1_000, Kind.SCALE))
        for (f in listOf("сотка", "сотку", "сотки", "соток", "сотня", "сотню", "сотни", "сотен")) put(f, Word(100, Kind.HUNDRED))
        add(this, 50, "полтинник", "полтинника")
        add(this, 500, "пятихатка", "пятихатку", "пятихатки")
        for (f in listOf("миллион", "миллиона", "миллионов")) put(f, Word(1_000_000, Kind.SCALE))

        // английский
        add(this, 1, "one"); add(this, 2, "two"); add(this, 3, "three"); add(this, 4, "four"); add(this, 5, "five")
        add(this, 6, "six"); add(this, 7, "seven"); add(this, 8, "eight"); add(this, 9, "nine"); add(this, 10, "ten")
        add(this, 11, "eleven"); add(this, 12, "twelve"); add(this, 13, "thirteen"); add(this, 14, "fourteen")
        add(this, 15, "fifteen"); add(this, 16, "sixteen"); add(this, 17, "seventeen"); add(this, 18, "eighteen")
        add(this, 19, "nineteen"); add(this, 20, "twenty"); add(this, 30, "thirty"); add(this, 40, "forty")
        add(this, 50, "fifty"); add(this, 60, "sixty"); add(this, 70, "seventy"); add(this, 80, "eighty"); add(this, 90, "ninety")
        put("hundred", Word(100, Kind.HUNDRED)); put("thousand", Word(1_000, Kind.SCALE)); put("million", Word(1_000_000, Kind.SCALE))
        put("and", Word(0, Kind.CONNECTOR))

        // кыргызский
        add(this, 1, "бир"); add(this, 2, "эки"); add(this, 3, "үч", "уч"); add(this, 4, "төрт"); add(this, 5, "беш")
        add(this, 6, "алты"); add(this, 7, "жети"); add(this, 8, "сегиз"); add(this, 9, "тогуз"); add(this, 10, "он", weak = true)
        add(this, 20, "жыйырма"); add(this, 30, "отуз"); add(this, 40, "кырк"); add(this, 50, "элүү", "элуу"); add(this, 60, "алтымыш")
        add(this, 70, "жетимиш"); add(this, 80, "сексен"); add(this, 90, "токсон")
        put("жүз", Word(100, Kind.HUNDRED)); put("жуз", Word(100, Kind.HUNDRED)); put("миң", Word(1_000, Kind.SCALE))
    }

    private val currencyStems = listOf("сом", "руб", "usd", "kgs", "rub", "som", "dollar", "долл", "евро", "eur", "бакс", "buck", "тенге", "теңге", "tenge", "фунт", "pound", "юан", "yuan", "лир", "lira", "дирхам", "dirham", "йен", "yen")
    private val letters = Regex("\\p{L}+")
    private val gap = Regex("[\\s-]*")

    private class Tok(val text: String, val start: Int, val end: Int, val word: Word?)
    private class Run(val first: Int, val last: Int, val value: Long, val weakOnly: Boolean)

    private val halves = listOf(
        Regex("(?<![\\p{L}])полтор[аы]\\s+(тысяч\\p{L}*|тыщ\\p{L}*)") to "1500",
        Regex("(?<![\\p{L}])полтор[аы]\\s+миллиона") to "1500000",
        Regex("(?<![\\p{L}])пол[\\s-]?(тысячи|тыщи)") to "500",
        Regex("(?<![\\p{L}])пол[\\s-]?миллиона") to "500000",
    )

    /** «2 тысячи 500», «25 миң», «3 косаря», «2 сотки»: число цифрами и разряд словом. */
    private val scaled = Regex(
        """(?<![\d.,])(\d{1,3}(?:[ \u00A0]\d{3})+|\d+(?:[.,]\d{1,2})?)\s*""" +
            """(миллион\p{L}*|млн|million|тысяч\p{L}*|тыщ\p{L}*|тыс\.?|thousand|миң\p{L}*|косар\p{L}*|k|сотк\p{L}*|соток|сотни|сотен)""" +
            """(?!\p{L})(?:\s+(?:и\s+|and\s+)?(\d{3}|\d{2}(?=\s*сом))(?![\d.,]))?"""
    )
    /** Обороты, которые называют число целиком: «пару сотен», «half a million», «эки жарым миң». */
    private val phrases: List<Pair<Regex, String>> = listOf(
        """пол(?:торы|тора)\s+(?:сотни|сотен|сотки)""" to "150",
        """(?:пару|пара)\s+(?:сотен|соток|сотни)""" to "200",
        """(?:пару|пара)\s+(?:тысяч|тыщ)""" to "2000",
        """(?:a\s+)?couple\s+(?:of\s+)?hundred""" to "200",
        """(?:a\s+)?couple\s+(?:of\s+)?thousand""" to "2000",
        """half\s+a\s+million""" to "500000",
        """half\s+a\s+thousand""" to "500",
        """a\s+hundred""" to "100",
        """a\s+thousand""" to "1000",
        """a\s+million""" to "1000000",
        """a\s+grand""" to "1000",
    ).map { (pattern, value) -> Regex("""(?<![\p{L}\p{N}])(?:$pattern)(?![\p{L}])""") to value }

    private val halfBases = listOf("один одна бир one", "два две эки two", "три үч уч three", "четыре төрт four", "пять беш five")
        .flatMapIndexed { i, forms -> forms.split(' ').map { it to i + 1 } }.toMap()
    private val andHalf = Regex(
        """(?<![\p{L}\p{N}])(\d{1,3}|${halfBases.keys.joinToString("|")})\s+(?:с половиной|жарым|and a half)\s+""" +
            """(тысяч\p{L}*|тыщ\p{L}*|thousand|миң\p{L}*|миллион\p{L}*|million|сотни|сотен|hundred|жүз|жуз)(?!\p{L})"""
    )

    private fun expandHalves(text: String): String = andHalf.replace(text) { m ->
        val base = m.groupValues[1].toLongOrNull() ?: halfBases.getValue(m.groupValues[1]).toLong()
        val unit = m.groupValues[2]
        val scale = when {
            unit.startsWith("миллион") || unit == "million" -> 1_000_000L
            unit.startsWith("сот") || unit == "hundred" || unit.startsWith("жү") || unit == "жуз" -> 100L
            else -> 1_000L
        }
        (base * scale + scale / 2).toString()
    }

    /** «1.5к» (кириллицей) и «2 grand» сразу после цифр. */
    private val shortThousand = Regex("""(?<=\d)(?:к|\s+grand)(?!\p{L})""")

    private val tyiyn = Regex("""(\d+)\s*сом\p{L}*\s+(\d{1,2})\s*тыйын\p{L}*""")

    private fun expandScaled(text: String): String = scaled.replace(text) { m ->
        val unit = m.groupValues[2]
        val scale = when {
            unit.startsWith("миллион") || unit == "млн" || unit == "million" -> 1_000_000L
            unit.startsWith("сот") -> 100L
            else -> 1_000L
        }
        val number = m.groupValues[1].replace(Regex("[ \u00A0]"), "").replace(',', '.').toBigDecimal()
        val rest = m.groupValues[3].toLongOrNull() ?: 0L
        val total = number.multiply(scale.toBigDecimal()).add(rest.toBigDecimal())
        total.stripTrailingZeros().toPlainString()
    }

    /** Разговорные формы вокруг цифр: «полторы тысячи», «2 тысячи 500», «300 сом 50 тыйын». Вызывать до [normalize]. */
    fun expandColloquial(raw: String): String {
        val phrased = phrases.fold(raw.replace(shortThousand, " тысяч")) { acc, (regex, value) -> regex.replace(acc, value) }
        val halved = halves.fold(expandHalves(phrased)) { acc, (regex, value) -> regex.replace(acc, value) }
        return tyiyn.replace(expandScaled(halved)) { "${it.groupValues[1]}.${it.groupValues[2].padStart(2, '0')} сом" }
    }

    private fun tokens(text: String) =
        letters.findAll(text).map { Tok(it.value, it.range.first, it.range.last + 1, dictionary[it.value]) }.toList()

    private fun followedByCurrency(text: String, toks: List<Tok>, r: Run): Boolean {
        val next = toks.getOrNull(r.last + 1) ?: return false
        return gap.matches(text.substring(toks[r.last].end, next.start)) && currencyStems.any { next.text.startsWith(it) }
    }

    /** Все числа словами в цифры, даже если их несколько: нужно, чтобы заметить «двести … и триста …». */
    internal fun normalizeAll(text: String): String {
        val toks = tokens(text)
        return findRuns(text, toks)
            .filter { !it.weakOnly && (it.value >= 10 || followedByCurrency(text, toks, it)) }
            .asReversed()
            .fold(text) { acc, r -> acc.replaceRange(toks[r.first].start, toks[r.last].end, r.value.toString()) }
    }

    /** «три пятьдесят», «two fifty»: два числа подряд, и непонятно, это 350, 3.50 или 50. */
    internal fun hasAdjacentNumbers(text: String): Boolean {
        val toks = tokens(text)
        return findRuns(text, toks).zipWithNext().any { (a, b) ->
            !a.weakOnly && !b.weakOnly && b.value >= 10 && b.first == a.last + 1 &&
                gap.matches(text.substring(toks[a.last].end, toks[b.first].start))
        }
    }

    fun normalize(text: String): String {
        if (text.any { it.isDigit() }) return text
        val toks = tokens(text)
        if (toks.none { it.word != null && it.word.kind != Kind.CONNECTOR }) return text

        val runs = findRuns(text, toks)
        val candidates = runs.filter { !it.weakOnly && (it.value >= 10 || followedByCurrency(text, toks, it)) }
        val chosen = candidates.firstOrNull { followedByCurrency(text, toks, it) } ?: candidates.lastOrNull() ?: return text
        return text.replaceRange(toks[chosen.first].start, toks[chosen.last].end, chosen.value.toString())
    }

    /** Разбивает слова на цепочки «правильных» чисел. Цепочка обрывается там, где порядок слов нарушен. */
    private fun findRuns(text: String, toks: List<Tok>): List<Run> {
        val runs = ArrayList<Run>()
        var i = 0
        while (i < toks.size) {
            val w = toks[i].word
            if (w == null || w.kind == Kind.CONNECTOR) { i++; continue }
            var total = 0L
            var cur = 0L
            var cls = Cls.NONE
            var lastScale = Long.MAX_VALUE
            var last = i
            var weakOnly = true
            var j = i
            while (j < toks.size) {
                var word = toks[j].word ?: break
                var tokenIndex = j
                if (j > i && !gap.matches(text.substring(toks[j - 1].end, toks[j].start))) break
                if (word.kind == Kind.CONNECTOR) { // «one hundred and five»: союз внутри числа
                    val next = toks.getOrNull(j + 1) ?: break
                    val nw = next.word ?: break
                    if (j == i || nw.kind == Kind.CONNECTOR || !gap.matches(text.substring(toks[j].end, next.start))) break
                    word = nw
                    tokenIndex = j + 1
                }
                val ok = when (word.kind) {
                    Kind.ADD -> {
                        val c = classOf(word)
                        val allowed = c.ordinal > cls.ordinal && cls != Cls.TEENS && !(cls == Cls.TENS && c == Cls.TEENS)
                        if (allowed) { cur += word.value; cls = c }
                        allowed
                    }
                    Kind.HUNDRED -> {
                        // «twelve hundred» = 1200, «twenty five hundred» = 2500.
                        val allowed = cls != Cls.HUNDREDS
                        if (allowed) { cur = (if (cur == 0L) 1 else cur) * 100; cls = Cls.HUNDREDS }
                        allowed
                    }
                    Kind.SCALE -> {
                        val allowed = word.value < lastScale
                        if (allowed) { total += (if (cur == 0L) 1 else cur) * word.value; cur = 0; cls = Cls.NONE; lastScale = word.value }
                        allowed
                    }
                    Kind.CONNECTOR -> false
                }
                if (!ok) break
                if (!word.weak) weakOnly = false
                last = tokenIndex
                j = tokenIndex + 1
            }
            runs += Run(i, last, total + cur, weakOnly)
            i = last + 1
        }
        return runs
    }

    /** Кыргызское «он» — десяток («он беш» = 15), поэтому после него идут единицы, в отличие от «десять». */
    private fun classOf(w: Word) = when {
        w.weak -> Cls.TENS
        w.value >= 100 -> Cls.HUNDREDS
        w.value >= 20 -> Cls.TENS
        w.value >= 10 -> Cls.TEENS
        else -> Cls.UNITS
    }
}
