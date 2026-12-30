package com.example.voicewallet.domain

import com.example.voicewallet.data.RepeatPeriod

/**
 * Локальный разбор вопросов об отчётах и просьб что-то изменить (ru, ky, en), с учётом предыдущего вопроса.
 * null — фраза не про это: её разбирает прежний [IntentParser] (операции, переводы, балансы) или ИИ.
 * Обычную трату («потратил 500 на еду») этот разбор не должен перехватывать никогда.
 */
object FinanceParser {

    private fun rx(p: String) = Regex(p, RegexOption.IGNORE_CASE)

    /** Основа в начале слова. */
    private fun String.has(vararg stems: String) = stems.any { rx("(?<![\\p{L}])(?:$it)").containsMatchIn(this) }

    /** Только повелительные формы и «хочу …»: «отменил подписку, вернули 500» — это операция, а не просьба удалить. */
    private fun forms(vararg words: String) = words.map { "(?:$it)(?![\\p{L}])" }.toTypedArray()

    private val create = forms(
        "создай", "создать", "добавь", "добавить", "поставь", "поставить", "заведи", "завести", "установи", "установить",
        "create", "add", "set", "кош", "кошуу", "түз", "түзүү", "коюп", "кой",
    )
    private val change = forms(
        "измени", "изменить", "поменяй", "поменять", "перенеси", "перенести", "увеличь", "увеличить", "уменьши", "уменьшить",
        "снизь", "снизить", "подними", "поднять", "сделай", "change", "update", "reduce", "increase", "move", "set",
        "өзгөрт", "азайт", "көбөйт", "жылдыр",
    )
    private val delete = forms("удали", "удалить", "убери", "убрать", "отмени", "отменить", "delete", "remove", "өчүр", "алып сал")
    private val question = arrayOf(
        "сколько", "как", "какой", "какая", "какие", "каких", "почему", "что", "когда", "где", "хватит", "смогу", "покажи", "сравни", "проанализ",
        "how", "what", "why", "when", "which", "show", "compare", "will", "can\\b", "am i",
        "канча", "кандай", "кайсы", "эмне", "качан", "көрсөт", "салыштыр", "жетеби",
    )

    fun parse(raw: String, context: DialogContext = DialogContext()): FinanceRequest? {
        val text = raw.trim().lowercase().replace('ё', 'е')
        if (text.isEmpty()) return null
        return command(text) ?: query(text) ?: answerTo(context.pending, text) ?: followUp(text, context)
    }

    /** Короткий ответ на уточняющий вопрос: «на еду», «3000», «за интернет». */
    private fun answerTo(pending: FinanceRequest?, t: String): FinanceRequest? {
        if (pending == null) return null
        val words = t.split(Regex("\\s+"))
        if (words.size > 4 || t.has("нет", "отмен", "не надо", "no\\b", "cancel", "жок")) return null
        val sum = amount(t)
        val rest = words.filter { it !in setOf("на", "за", "для", "for", "the") && it.none(Char::isDigit) && !it.startsWith("сом") }
            .joinToString(" ").ifBlank { null }
        return pending.copy(
            amountMinor = sum ?: pending.amountMinor,
            categoryText = rest ?: pending.categoryText,
            name = rest ?: pending.name,
        )
    }

    // ---------- действия и переходы ----------

    private fun command(t: String): FinanceRequest? {
        if (t.has("не\\s+(?:надо|нужно|удаляй|меняй|создавай)", "don'?t")) return null
        val isCreate = t.has(*create)
        val isChange = t.has(*change)
        val isDelete = t.has(*delete)
        val asks = t.has(*question)

        if (!asks && t.has("открой", "открыть", "перейди", "open", "go to", "ач\\b", "ачып")) {
            section(t)?.let { return FinanceRequest(Topic.OPEN, section = it, period = periodIn(t), months = monthsIn(t)) }
        }
        if (asks) return null

        val budget = t.has("бюджет", "лимит", "budget", "limit")
        val goal = t.has("цел[ьию]", "goal", "максат")
        val payment = t.has("регулярн", "подписк", "платеж", "payment", "subscription", "төлөм", "жазылуу") ||
            (isCreate && repeatOf(t) != null)
        val category = t.has("категори", "category")
        val operation = t.has("операци", "транзакци", "запись", "трату", "расход", "transaction", "expense", "operation", "чыгым")

        return when {
            category && isCreate && !budget && !payment ->
                FinanceRequest(Topic.CREATE_CATEGORY, name = nameAfter(t, "категори\\S*|category"))
            payment && isDelete -> FinanceRequest(Topic.DELETE_PAYMENT, name = paymentName(t))
            payment && isChange -> FinanceRequest(Topic.EDIT_PAYMENT, name = paymentName(t), amountMinor = amount(t), dayOfMonth = day(t))
            payment && isCreate -> FinanceRequest(
                Topic.ADD_PAYMENT, name = paymentName(t), amountMinor = amount(t), dayOfMonth = day(t),
                repeat = repeatOf(t) ?: RepeatPeriod.MONTHLY,
            )
            budget && isDelete -> FinanceRequest(Topic.DELETE_BUDGET, categoryText = t)
            budget && (isChange || isCreate) -> FinanceRequest(Topic.SET_BUDGET, categoryText = t, amountMinor = amount(t))
            goal && isChange && amount(t) != null -> FinanceRequest(Topic.EDIT_GOAL, name = goalName(t), amountMinor = amount(t))
            goal && (isCreate || t.has("новая цель", "хочу цель")) ->
                FinanceRequest(Topic.CREATE_GOAL, name = goalName(t), amountMinor = amount(t))
            operation && isDelete && t.has("последн", "last", "акыркы") -> FinanceRequest(Topic.DELETE_LAST_TX)
            operation && isChange && t.has("последн", "last", "акыркы") -> FinanceRequest(Topic.EDIT_LAST_TX, amountMinor = amount(t))
            else -> null
        }
    }

    private fun section(t: String): ReportSection? = when {
        t.has("аналитик", "analytic", "анализ") -> ReportSection.ANALYTICS
        t.has("бюджет", "budget") -> ReportSection.BUDGETS
        t.has("цел", "goal", "максат") -> ReportSection.GOALS
        t.has("регулярн", "платеж", "подписк", "payment", "төлөм") -> ReportSection.PAYMENTS
        t.has("прогноз", "план", "forecast", "plan", "болжол") -> ReportSection.FORECAST
        t.has("обзор", "отчет", "overview", "report", "отчеттор") -> ReportSection.OVERVIEW
        else -> null
    }

    // ---------- вопросы ----------

    private fun query(t: String): FinanceRequest? {
        val period = periodIn(t)
        val months = monthsIn(t)
        val percent = percentIn(t)
        fun r(topic: Topic, amountMinor: Long? = null) =
            FinanceRequest(topic, period = period, categoryText = t, amountMinor = amountMinor, percent = percent, months = months)

        val asks = t.has(*question)
        val spendWord = t.has("трат", "расход", "трач", "потрат", "уход", "spend", "expens", "чыгым", "сарпта", "короту")
        val budget = t.has("бюджет", "лимит", "budget")
        val goal = t.has("цел[ьию]", "накоп", "копить", "отклад", "goal", "save\\b", "saving", "максат", "топто", "чогулт")

        // Сценарии: «а если тратить на 20% меньше», «если буду меньше тратить на еду».
        if (t.has("если", "what if", "if i") && (t.has("меньше", "больше", "сократ", "less", "more", "cut", "аз\\b", "азыраак", "көбүрөөк"))) {
            val more = t.has("больше", "more", "көбүрөөк")
            return r(Topic.SCENARIO).copy(percent = percent?.let { if (more) -it else it })
        }
        if (goal && t.has("быстрее", "faster", "тезирээк")) return r(Topic.SAVING_PLAN)
        if (goal && months != null && amount(t) != null && asks) return r(Topic.AFFORD, amount(t))
        if (t.has("зарплат", "salary", "payday", "айлык", "маяна") && asks && t.has("хватит", "until", "till", "before", "до", "чейин", "жетеби")) {
            return r(Topic.UNTIL_SALARY)
        }
        if (budget && asks) {
            return when {
                t.has("превыс", "перерасход", "exceed", "over", "ашып", "аштым") -> r(Topic.BUDGET_OVER)
                t.has("хватит", "до конца", "enough", "last", "жетеби") -> r(Topic.BUDGET_PACE)
                else -> r(Topic.BUDGETS)
            }
        }
        if (t.has("регулярн", "подписк", "платеж", "subscription", "recurring", "payment", "төлөм", "жазылуу") && asks) {
            return if (t.has("в месяц", "каждый месяц", "ежемесяч", "нагрузк", "per month", "monthly", "every month", "айына", "ай сайын")) {
                r(Topic.PAYMENT_LOAD)
            } else r(Topic.PAYMENTS).copy(name = paymentName(t))
        }
        if (goal && (asks || t.has("помоги", "help", "жардам"))) {
            return if (t.has("когда", "сколько нужно", "каждый месяц", "в месяц", "откладывать", "when", "per month", "each month", "качан", "айына", "ай сайын")) {
                r(Topic.GOAL_PLAN, amount(t))
            } else r(Topic.GOALS)
        }
        if (t.has("баланс", "денег", "деньг", "остат", "balance", "money", "акча", "калдык") &&
            (t.has("будет", "ожида", "прогноз", "к концу", "через", "will", "expect", "forecast", "end of", "in \\d", "болот", "аягында", "кийин"))
        ) return r(Topic.FORECAST)
        if (t.has("прогноз", "forecast", "болжол")) return r(Topic.FORECAST)
        if (t.has("почему", "why", "эмнеге", "эмне үчүн") && t.has("меньше", "мало", "уменьш", "изменил", "упал", "less", "changed", "drop", "азайд", "аз\\b", "баланс", "balance")) {
            return r(Topic.BALANCE_CHANGE)
        }
        if (t.has("средн", "average", "орточо") && (spendWord || asks)) return r(Topic.AVERAGE)
        if (t.has("вырос", "растут", "росл", "увеличил", "подорожал", "grew", "increas", "went up", "өстү", "көбөйд")) return r(Topic.CATEGORY_GROWTH)
        if (t.has("повторя", "привыч", "необычн", "странн", "pattern", "unusual", "recurring spend", "кайталан", "адаттан") &&
            (spendWord || t.has("привыч", "pattern"))
        ) return r(Topic.PATTERNS)
        if (t.has("сравни", "compare", "салыштыр")) {
            if (months != null && months > 1) return r(Topic.TREND)
            // «Сравни март и апрель» разбирает прежний разбор.
            return if (spendWord && t.has("прошл", "предыдущ", "last", "previous", "өткөн")) r(Topic.COMPARE) else null
        }
        if (t.has("на что", "куда", "какая категори", "какой категори", "в какой категори", "which categor", "what do i spend", "where", "эмнеге эң", "кайсы категори", "кайда") &&
            (spendWord || t.has("деньги", "денег", "money", "акча", "влия", "affect"))
        ) return r(Topic.TOP_CATEGORIES)
        if (t.has("слишком", "too much", "өтө көп") && (spendWord || t.has("денег", "деньги", "money", "акча"))) return r(Topic.OVERVIEW)
        if (t.has("как у меня дела", "как мои дела", "финанс", "how am i doing", "finances", "financial", "каржы")) return r(Topic.OVERVIEW)
        return null
    }

    // ---------- уточнения ----------

    /** «А в прошлом?», «а на еду?», «а за три месяца?» — продолжение предыдущего вопроса. */
    private fun followUp(t: String, context: DialogContext): FinanceRequest? {
        val last = context.last ?: return null
        val words = t.split(Regex("[^\\p{L}\\p{N}%]+")).filter { it.isNotEmpty() }
        if (words.isEmpty() || words.size > 6) return null
        val starts = words[0] in setOf("а", "и", "ну", "and", "what", "how", "ал", "анда")
        // Число без процента и месяцев — это уже новая сумма, то есть, возможно, операция.
        if (!starts) return null
        if (amount(t) != null && percentIn(t) == null && monthsIn(t) == null) return null
        if (t.has("сколько (?:у меня|всего)", "баланс", "balance")) return null

        val period = periodIn(t) ?: if (t.has("прошл", "предыдущ", "previous", "last one", "өткөн")) Period.LAST_MONTH else null
        val months = monthsIn(t)
        val percent = percentIn(t)
        val rest = words.drop(1).filter { it !in setOf("что", "about", "на", "по", "for", "on", "если", "if", "за", "в") }
        val categoryText = rest.takeIf { it.isNotEmpty() && period == null && months == null && percent == null }?.joinToString(" ")
        if (period == null && months == null && percent == null && categoryText == null) return null
        return last.copy(
            period = period ?: last.period,
            months = months ?: last.months,
            percent = percent ?: last.percent,
            categoryText = categoryText ?: last.categoryText,
        )
    }

    // ---------- части фразы ----------

    private fun periodIn(t: String): Period? {
        val p = IntentParser.period(t)
        // THIS_MONTH — значение по умолчанию: считаем его названным, только если о месяце сказали.
        return if (p != Period.THIS_MONTH || t.has("этот месяц", "этом месяце", "this month", "ушул ай", "бул ай")) p else null
    }

    private val numberWords = mapOf(
        "один" to 1, "два" to 2, "две" to 2, "три" to 3, "четыре" to 4, "пять" to 5, "шесть" to 6, "двенадцать" to 12,
        "one" to 1, "two" to 2, "three" to 3, "four" to 4, "five" to 5, "six" to 6, "twelve" to 12,
        "бир" to 1, "эки" to 2, "үч" to 3, "төрт" to 4, "беш" to 5, "алты" to 6,
    )

    internal fun monthsIn(t: String): Int? {
        if (t.has("полгода", "half a year", "жарым жыл")) return 6
        rx("(?<![\\p{L}\\p{N}])(\\d{1,2}|${numberWords.keys.joinToString("|")})\\s+(?:последн\\S*\\s+)?(?:месяц|month|ай(?![\\p{L}])|айд|айга)")
            .find(t)?.let { m -> return (m.groupValues[1].toIntOrNull() ?: numberWords[m.groupValues[1]])?.coerceIn(1, 60) }
        if (t.has("через год", "за год вперед", "in a year", "бир жылдан")) return 12
        if (t.has("через месяц", "in a month", "бир айдан")) return 1
        return null
    }

    private fun percentIn(t: String): Int? =
        rx("(\\d{1,3})\\s*(?:%|процент|percent|пайыз)").find(t)?.groupValues?.get(1)?.toInt()?.coerceIn(0, 100)

    private fun day(t: String): Int? =
        rx("(?<![\\p{N}])(\\d{1,2})\\s*[-‑]?\\s*(?:го\\s+числа|числа|числу|-?е\\s+число|th\\b|st\\b|nd\\b|rd\\b|күнү|сине|ына)")
            .find(t)?.groupValues?.get(1)?.toInt()?.takeIf { it in 1..31 }

    /** Сумма без чисел, которые значат дату, срок или процент. */
    private fun amount(t: String): Long? {
        val cleaned = t
            .replace(rx("\\d{1,3}\\s*(?:%|процент\\S*|percent|пайыз)"), " ")
            .replace(rx("\\d{1,2}\\s*[-‑]?\\s*(?:го\\s+числа|числа|числу|th\\b|st\\b|nd\\b|rd\\b|күнү)"), " ")
            .replace(rx("(?<![\\p{L}\\p{N}])(\\d{1,2}|${numberWords.keys.joinToString("|")})\\s+(?:месяц\\S*|months?|ай(?![\\p{L}])|айда\\S*)"), " ")
        return PhraseParser.parse(cleaned).amountMinor
    }

    private fun repeatOf(t: String): RepeatPeriod? = when {
        t.has("каждый день", "ежедневн", "every day", "daily", "күн сайын") -> RepeatPeriod.DAILY
        t.has("каждую неделю", "еженедельн", "every week", "weekly", "апта сайын") -> RepeatPeriod.WEEKLY
        t.has("каждый месяц", "ежемесячн", "в месяц", "every month", "monthly", "ай сайын", "айына") -> RepeatPeriod.MONTHLY
        t.has("каждый год", "ежегодн", "every year", "yearly", "annually", "жыл сайын") -> RepeatPeriod.YEARLY
        else -> null
    }

    private fun paymentName(t: String): String? =
        rx("(?<![\\p{L}])(?:за|на|for)\\s+((?!кажд|следующ|the\\b|next\\b|\\d)\\p{L}[\\p{L}-]+)").find(t)?.groupValues?.get(1)
            ?: listOf("интернет", "internet", "аренд", "связь", "связи", "телефон", "netflix", "spotify", "коммунал", "кредит", "садик", "спортзал")
                .firstOrNull { it in t }

    private fun goalName(t: String): String? =
        rx("(?:на|for)\\s+((?!\\d)\\p{L}[\\p{L}-]+)").findAll(t).map { it.groupValues[1] }
            .firstOrNull { w -> listOf("сом", "тысяч", "цел", "месяц", "накоп").none { w.startsWith(it) } }

    private fun nameAfter(t: String, marker: String): String? =
        rx("(?:$marker)\\s+[«\"]?([\\p{L}\\p{N}][\\p{L}\\p{N} -]{0,39})").find(t)?.groupValues?.get(1)?.trim()
}
