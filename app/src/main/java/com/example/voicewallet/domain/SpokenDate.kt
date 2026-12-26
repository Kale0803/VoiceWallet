package com.example.voicewallet.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

/** Почему дату из фразы нельзя взять без вопроса пользователю. */
enum class DateIssue {
    /** «завтра», «на следующей неделе»: будущей операцией записывать нечего. */
    FUTURE,

    /** «на прошлой неделе», «пару дней назад»: конкретный день не назван. */
    VAGUE,
}

/** [ranges] — куски текста со словами о дате: они не сумма и не описание. */
data class DateFound(val daysAgo: Int = 0, val issue: DateIssue? = null, val ranges: List<IntRange> = emptyList())

/** Дата из фразы на русском, английском или кыргызском. Текст уже в нижнем регистре. */
object SpokenDate {
    private fun word(pattern: String) = Regex("""(?<![\p{L}\p{N}])(?:$pattern)(?![\p{L}\p{N}])""")

    private val future = word(
        """послезавтра|завтра|(?:на )?следующей неделе|(?:в )?следующем месяце|day after tomorrow|tomorrow|next week|next month|эртең(?!\s+менен)"""
    )
    private val vague = word(
        """(?:на )?прошлой неделе|(?:в )?прошлом месяце|(?:пару|несколько) дней назад|на днях|недавно|""" +
            """last week|last month|a few days ago|a couple of days ago|өткөн жумада|өткөн аптада|өткөн айда|бир нече күн мурун"""
    )
    private val simple = listOf(
        word("""позавчера|day before yesterday|бүрсүгүнү""") to 2,
        word("""вчера|вчерашн\p{L}*|yesterday|кечээ""") to 1,
        word("""сегодня|сегодняшн\p{L}*|today|бүгүн""") to 0,
        word("""неделю назад|a week ago|бир апта мурун""") to 7,
    )

    private val numberWords: Map<String, Int> = buildMap {
        listOf(
            "один одну a one бир", "два две two эки", "три three үч", "четыре four төрт", "пять five беш",
            "шесть six алты", "семь seven жети", "восемь eight сегиз", "девять nine тогуз", "десять ten он",
            "одиннадцать eleven", "двенадцать twelve", "тринадцать thirteen", "четырнадцать fourteen",
        ).forEachIndexed { i, forms -> forms.split(' ').forEach { put(it, i + 1) } }
    }
    private val daysAgoRegex = word(
        """(?:(\d{1,3}|${numberWords.keys.joinToString("|")})\s+)?(?:день|дня|дней|days?|күн)\s+(?:назад|ago|мурун|мурда)"""
    )

    private val monthsRu = "января февраля марта апреля мая июня июля августа сентября октября ноября декабря".split(' ')
    private val monthsEn = "january february march april may june july august september october november december".split(' ')
    private val ruDate = word("""(\d{1,2})(?:-?го)?\s+(${monthsRu.joinToString("|")})(?:\s+(20\d\d)(?:\s+года)?)?""")
    private val enDayMonth = word("""(\d{1,2})(?:st|nd|rd|th)?\s+(?:of\s+)?(${monthsEn.joinToString("|")})(?:\s+(20\d\d))?""")
    private val enMonthDay = word("""(${monthsEn.joinToString("|")})\s+(\d{1,2})(?:st|nd|rd|th)?(?!\s*(?:сом|som|dollars?|usd|kgs|k))(?:,?\s+(20\d\d))?""")
    private val dotted = word("""(\d{1,2})\.(\d{1,2})\.(20\d\d)""")
    private val dayOfMonth = word("""(\d{1,2})(?:-?го)?\s+числа""")

    private val weekdays: List<Pair<String, DayOfWeek>> = listOf(
        "понедельник|monday|дүйшөмбү\\p{L}*" to DayOfWeek.MONDAY,
        "вторник|tuesday|шейшемби\\p{L}*" to DayOfWeek.TUESDAY,
        "среду|wednesday|шаршемби\\p{L}*" to DayOfWeek.WEDNESDAY,
        "четверг|thursday|бейшемби\\p{L}*" to DayOfWeek.THURSDAY,
        "пятницу|friday" to DayOfWeek.FRIDAY,
        "субботу|saturday|ишемби\\p{L}*" to DayOfWeek.SATURDAY,
        "воскресенье|sunday|жекшемби\\p{L}*" to DayOfWeek.SUNDAY,
    )
    private val weekdayRegex = weekdays.map { (names, day) ->
        word("""(?:(?:в|во|on)\s+)?(?:(прошлый|прошлую|прошлое|last|өткөн)\s+)?(?:$names)""") to day
    }

    fun find(text: String, today: LocalDate): DateFound {
        future.find(text)?.let { return DateFound(issue = DateIssue.FUTURE, ranges = listOf(it.range)) }
        vague.find(text)?.let { return DateFound(issue = DateIssue.VAGUE, ranges = listOf(it.range)) }

        daysAgoRegex.find(text)?.let { m ->
            val n = m.groupValues[1]
            val days = if (n.isEmpty()) 1 else n.toIntOrNull() ?: numberWords.getValue(n)
            return DateFound(days, ranges = listOf(m.range))
        }
        ruDate.find(text)?.let { return calendar(it, it.groupValues[1], monthsRu.indexOf(it.groupValues[2]) + 1, it.groupValues[3], today) }
        enDayMonth.find(text)?.let { return calendar(it, it.groupValues[1], monthsEn.indexOf(it.groupValues[2]) + 1, it.groupValues[3], today) }
        enMonthDay.find(text)?.let { return calendar(it, it.groupValues[2], monthsEn.indexOf(it.groupValues[1]) + 1, it.groupValues[3], today) }
        dotted.find(text)?.let { return calendar(it, it.groupValues[1], it.groupValues[2].toInt(), it.groupValues[3], today) }
        dayOfMonth.find(text)?.let { return calendar(it, it.groupValues[1], today.monthValue, today.year.toString(), today) }

        for ((regex, day) in weekdayRegex) {
            val m = regex.find(text) ?: continue
            val date = today.with(
                if (m.groupValues[1].isEmpty()) TemporalAdjusters.previousOrSame(day) else TemporalAdjusters.previous(day)
            )
            return DateFound(ChronoUnit.DAYS.between(date, today).toInt(), ranges = listOf(m.range))
        }
        for ((regex, days) in simple) {
            val m = regex.find(text) ?: continue
            return DateFound(days, ranges = regex.findAll(text).map { it.range }.toList())
        }
        return DateFound()
    }

    /** Без года берётся последняя такая дата в прошлом; почти год назад — скорее всего, имели в виду будущее. */
    private fun calendar(m: MatchResult, day: String, month: Int, year: String, today: LocalDate): DateFound {
        val ranges = listOf(m.range)
        fun date(y: Int) = runCatching { LocalDate.of(y, month, day.toInt()) }.getOrNull()
        var result = date(year.toIntOrNull() ?: today.year) ?: return DateFound(issue = DateIssue.VAGUE, ranges = ranges)
        if (year.isEmpty() && result.isAfter(today)) result = date(today.year - 1) ?: result
        val ago = ChronoUnit.DAYS.between(result, today)
        return when {
            ago < 0 -> DateFound(issue = DateIssue.FUTURE, ranges = ranges)
            // «5 января» в декабре: то ли прошлое, то ли будущее — спрашиваем.
            year.isEmpty() && ago > 300 -> DateFound(issue = DateIssue.VAGUE, ranges = ranges)
            else -> DateFound(ago.toInt(), ranges = ranges)
        }
    }
}
