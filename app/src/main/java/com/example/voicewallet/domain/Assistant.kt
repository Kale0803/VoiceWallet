package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TxType
import java.time.LocalDate
import java.time.YearMonth

/**
 * Структурированное намерение пользователя. Его формирует разбор фразы (локальный или внешний ИИ),
 * но выполняет приложение: после проверки и, для денежных операций, после подтверждения.
 * Намерение никогда не содержит SQL и не меняет данные само.
 */
sealed interface VoiceIntent {
    data class AddTransaction(
        val type: TxType,
        val amountMinor: Long?,
        val note: String,
        val daysAgo: Int,
        val account: AccountMatch,
        /** Название категории от ИИ (существующей или новой); локальный разбор его не даёт. */
        val category: String? = null,
        /** Категория, выбранная по имени получателя («перевел Апам»): подбирать её заново не нужно. */
        val categoryId: String? = null,
    ) : VoiceIntent

    data class Transfer(val amountMinor: Long?, val from: AccountMatch, val to: AccountMatch) : VoiceIntent
    data class AdjustBalance(val account: AccountMatch, val newBalanceMinor: Long?) : VoiceIntent
    /** «Плюс 250 на мбанк», «снизь баланс на 100»: [deltaMinor] со знаком; null — сумму не назвали. */
    data class ChangeBalance(val account: AccountMatch, val deltaMinor: Long?, val decrease: Boolean) : VoiceIntent
    data object QueryTotalBalance : VoiceIntent
    data class QueryAccountBalance(val account: AccountMatch) : VoiceIntent

    /** [categoryText] — как категория названа в речи; сопоставляется с настоящими категориями позже. */
    data class QuerySpent(val period: Period, val categoryText: String?) : VoiceIntent
    data class QueryTopExpenses(val period: Period) : VoiceIntent
    data class CompareMonths(val first: YearMonth, val second: YearMonth) : VoiceIntent
    data object QueryBudgetLeft : VoiceIntent
    /** Доходы за период. Приходит только от ИИ. */
    data class QueryIncome(val period: Period) : VoiceIntent

    /** Свободный ответ ИИ на разговор или вопрос о приложении. Только текст: данных не меняет. */
    data class Reply(val text: String) : VoiceIntent
    /** Вопрос об отчётах или просьба изменить данные. Изменения выполняются только после подтверждения. */
    data class Finance(val request: FinanceRequest) : VoiceIntent
    data object Unknown : VoiceIntent
}

/** Какой счёт имел в виду пользователь. Счёт никогда не выбирается наугад. */
sealed interface AccountMatch {
    data object NotMentioned : AccountMatch
    data class Found(val id: Long) : AccountMatch
    data class Ambiguous(val ids: List<Long>) : AccountMatch
}

/** Счёт и слова, которыми его могут назвать вслух (в нижнем регистре). */
data class AccountRef(
    val id: Long,
    val aliases: List<String>,
    /** Названия, заданные пользователем: узнаются с любыми падежными окончаниями и без пробелов. */
    val names: List<String> = emptyList(),
)

data class AccountHit(val accountId: Long, val start: Int, val end: Int)

object AccountAliases {
    /** Как называют встроенные счета в речи (основы слов, чтобы ловить падежи: «наличными», «мбанка»). */
    fun forSystemKey(key: String?): List<String> = when (key) {
        "cash" -> listOf("наличн", "налом", "наличк", "кэш", "кеш", "cash", "накта", "накталай")
        "simbank" -> listOf("симбанк", "сим банк", "simbank", "sim bank")
        "optima" -> listOf("оптима банк", "optima bank", "оптим", "optima")
        "mbank" -> listOf("мбанк", "м банк", "эмбанк", "эм банк", "mbank", "m bank")
        else -> emptyList()
    }

    /** Слова, которые только похожи на название счёта («кэшбэк», «оптимальный»). */
    private val FALSE_FRIENDS = listOf("cashback", "кэшб", "кешб", "оптимал", "optimal", "optimi", "оптимиз")

    fun isFalseFriend(token: String) = FALSE_FRIENDS.any { token.startsWith(it) }
}

object AccountMatcher {
    private val letterOrDigit = Regex("[\\p{L}\\p{N}]")

    /** Русские и кыргызские окончания, с которыми название счёта произносят в речи. */
    private const val ENDINGS = "(?:ами|ями|ого|ему|ому|ой|ей|ою|ом|ем|ам|ям|ах|ях|ов|ев|ый|ий|ая|яя|ую|юю|ые|ие|" +
        "дан|ден|тан|тен|дон|дөн|нын|нун|га|ге|ка|ке|го|гө|ды|ди|ны|ни|дун|а|я|ы|и|у|ю|о|е|ь|й)?"

    /** «Моя копилка» узнаётся и как «мою копилку», и как «моякопилка». */
    private fun namePattern(name: String): Regex? {
        val words = name.lowercase().split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        if (words.isEmpty()) return null
        val body = words.joinToString("[\\s-]*") { word ->
            // Конечную гласную отрезаем только у длинных слов: короткие иначе совпадали бы с чем попало.
            var stem = word
            // В названии из нескольких слов склоняется и короткое («моя» → «мою»).
            val shortest = if (words.size > 1) 2 else 3
            while (stem.length > shortest && stem.last() in "аяыиуюоеьйэ") stem = stem.dropLast(1)
            Regex.escape(stem) + ENDINGS
        }
        return Regex("(?<![\\p{L}\\p{N}])$body(?![\\p{L}\\p{N}])")
    }

    /** Все упоминания счетов в тексте. При пересечении остаётся самое длинное. */
    fun findHits(text: String, accounts: List<AccountRef>): List<AccountHit> {
        val lower = text.lowercase()
        val raw = ArrayList<AccountHit>()
        for (acc in accounts) {
            for (alias in acc.aliases.map { it.trim().lowercase() }.filter { it.isNotEmpty() }) {
                var from = 0
                while (true) {
                    val i = lower.indexOf(alias, from)
                    if (i < 0) break
                    from = i + 1
                    // слово должно начинаться с алиаса
                    if (i > 0 && letterOrDigit.matches(lower[i - 1].toString())) continue
                    var end = i + alias.length
                    while (end < lower.length && letterOrDigit.matches(lower[end].toString())) end++
                    val token = lower.substring(i, end)
                    if (AccountAliases.isFalseFriend(token)) continue
                    raw += AccountHit(acc.id, i, end)
                }
            }
        }
        for (acc in accounts) {
            for (pattern in acc.names.mapNotNull(::namePattern)) {
                pattern.findAll(lower).forEach { raw += AccountHit(acc.id, it.range.first, it.range.last + 1) }
            }
        }
        val result = ArrayList<AccountHit>()
        for (h in raw.sortedByDescending { it.end - it.start }) {
            // Одно и то же слово подходит двум счетам — оставляем оба: это неоднозначность, а не выбор наугад.
            if (result.none { it.start < h.end && h.start < it.end && !(it.start == h.start && it.end == h.end && it.accountId != h.accountId) }) {
                result += h
            }
        }
        return result.sortedBy { it.start }
    }

    fun summarize(hits: List<AccountHit>): AccountMatch {
        val ids = hits.map { it.accountId }.distinct()
        return when (ids.size) {
            0 -> AccountMatch.NotMentioned
            1 -> AccountMatch.Found(ids.first())
            else -> AccountMatch.Ambiguous(ids)
        }
    }
}

enum class Period {
    TODAY, YESTERDAY, THIS_WEEK, THIS_MONTH, LAST_MONTH, THIS_YEAR, ALL;

    /** Границы периода в миллисекундах: [from, to). null — без ограничения. */
    fun range(today: LocalDate, zone: java.time.ZoneId): Pair<Long?, Long?> {
        fun start(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        return when (this) {
            TODAY -> start(today) to start(today.plusDays(1))
            YESTERDAY -> start(today.minusDays(1)) to start(today)
            THIS_YEAR -> start(today.withDayOfYear(1)) to start(today.withDayOfYear(1).plusYears(1))
            THIS_WEEK -> {
                val monday = today.with(java.time.temporal.TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))
                start(monday) to start(monday.plusDays(7))
            }
            THIS_MONTH -> start(today.withDayOfMonth(1)) to start(today.withDayOfMonth(1).plusMonths(1))
            LAST_MONTH -> start(today.withDayOfMonth(1).minusMonths(1)) to start(today.withDayOfMonth(1))
            ALL -> null to null
        }
    }
}

object IntentParser {

    /**
     * Локальный разбор «не уверен»: фраза не распознана или в денежной операции нет суммы
     * (ни цифрами, ни словами: «кофе»). Тогда стоит спросить ИИ, если он доступен.
     * Если ИИ недоступен, остаётся локальный результат: приложение попросит недостающее у пользователя.
     */
    fun needsHelp(intent: VoiceIntent): Boolean = when (intent) {
        VoiceIntent.Unknown -> true
        is VoiceIntent.AddTransaction -> intent.amountMinor == null
        is VoiceIntent.Transfer -> intent.amountMinor == null
        is VoiceIntent.AdjustBalance -> intent.newBalanceMinor == null
        is VoiceIntent.ChangeBalance -> intent.deltaMinor == null
        else -> false
    }

    private val addVerbs = Regex("(?<![\\p{L}])(добавь|добавить|запиши|записать|внеси|занеси|add|record|log|enter|кош|жаз)(?![\\p{L}])")
    private val fillerOn = Regex("(?<![\\p{L}])(на|for|on)(?![\\p{L}])")
    private val prepositionBeforeAccount = Regex("(?<![\\p{L}])(с|со|на|в|по|через|из|from|with|in|by|on|using|via|to)\\s*$")

    private val months = listOf(
        listOf("январ", "jan"), listOf("феврал", "feb"), listOf("март", "mar"), listOf("апрел", "apr"),
        listOf("ма", "may"), listOf("июн", "jun"), listOf("июл", "jul"), listOf("август", "aug"),
        listOf("сентябр", "sep"), listOf("октябр", "oct"), listOf("ноябр", "nov"), listOf("декабр", "dec"),
    )

    /** Дополняет ответ ИИ тем, что локальные правила разобрали из самой фразы: сумму и названные счета. */
    fun complete(ai: VoiceIntent, local: VoiceIntent): VoiceIntent {
        fun pick(a: AccountMatch, b: AccountMatch) = if (a == AccountMatch.NotMentioned) b else a
        return when {
            // Команду «плюс/минус на счёт» локальные правила распознают однозначно.
            local is VoiceIntent.ChangeBalance -> local
            ai is VoiceIntent.AddTransaction && local is VoiceIntent.AddTransaction ->
                ai.copy(
                    amountMinor = ai.amountMinor ?: local.amountMinor,
                    account = pick(ai.account, local.account),
                    // Явно названную дату локальный разбор считает точнее модели.
                    daysAgo = if (local.daysAgo != 0) local.daysAgo else ai.daysAgo,
                )
            ai is VoiceIntent.Transfer && local is VoiceIntent.Transfer ->
                VoiceIntent.Transfer(ai.amountMinor ?: local.amountMinor, pick(ai.from, local.from), pick(ai.to, local.to))
            else -> ai
        }
    }

    private val incomingMoney = Regex("(?<![\\p{L}])(получил|пришел|пришёл|пришла|пришли|received|келди|түшт|алдым)")
    private val kyrgyzTransfer = Regex("(?<![\\p{L}])(котор(?![\\p{L}])|которуп|которуу|которду|которгон|которчу|өткөр|жөнөт|жибер)")

    fun parse(
        raw: String,
        accounts: List<AccountRef>,
        today: LocalDate,
        recipients: List<RecipientRef> = emptyList(),
    ): VoiceIntent {
        val (main, comment) = PhraseGuard.splitComment(raw)
        val intent = parseCommand(main, accounts, today, recipients)
        return if (comment != null && intent is VoiceIntent.AddTransaction) {
            intent.copy(note = PhraseGuard.withComment(intent.note, comment))
        } else intent
    }

    private fun parseCommand(
        raw: String,
        accounts: List<AccountRef>,
        today: LocalDate,
        recipients: List<RecipientRef>,
    ): VoiceIntent {
        val text = raw.trim().lowercase()
        if (text.isEmpty()) return VoiceIntent.Unknown

        val hits = AccountMatcher.findHits(text, accounts)
        val words = tokens(text)
        fun has(vararg stems: String) = words.any { w -> stems.any { w.startsWith(it) } }
        val hasQuestion = has("сколько", "how", "какой", "каков", "what", "покажи", "show", "баланс", "balance", "остат", "канча", "көрсөт", "калд", "калг")

        // 1. Корректировка баланса: «измени баланс наличных на 10 тысяч»
        if (has("измен", "поменя", "установ", "исправ", "обнов", "set", "change", "update", "correct", "өзгөрт", "оңдо", "орнот") &&
            has("баланс", "balance")
        ) {
            val rest = removeSpans(text, hits)
            return VoiceIntent.AdjustBalance(AccountMatcher.summarize(hits), PhraseParser.parse(rest).amountMinor)
        }

        // 1б. «Перевел Апам с Оптимы», «перевод Нурбек 100 сом»: деньги ушли человеку, это расход.
        sentToPerson(text, hits, today, recipients)?.let { return it }

        // 2. Перевод между счетами
        val twoAccounts = hits.map { it.accountId }.distinct().size >= 2
        val transferWord = has("перевед", "перевод", "перевест", "перекин", "transfer", "өткөр") ||
            kyrgyzTransfer.containsMatchIn(text) || (has("move") && has("to")) ||
            // «скинь», «снял» значат перевод только между двумя названными счетами.
            (twoAccounts && has("перевел", "перевёл", "пополн", "скинь", "скинул", "кинь", "снял", "сними", "чечип"))
        // «Пришёл перевод 5000» — это доход, а не перевод между своими счетами.
        if (transferWord && (twoAccounts || !incomingMoney.containsMatchIn(text))) {
            val (from, to) = splitTransfer(text, hits)
            return VoiceIntent.Transfer(PhraseParser.parse(removeSpans(text, hits)).amountMinor, from, to)
        }

        // 2б. «Плюс 250 на мбанк», «пополни оптиму на 500», «убери 100 со счёта мбанк»
        balanceChange(text, hits, words)?.let { return it }

        // 3. Сравнение месяцев
        if (has("сравни", "compare", "салыштыр")) {
            val found = monthMentions(words, today)
            val (a, b) = when (found.size) {
                0 -> today.let { YearMonth.from(it).minusMonths(1) to YearMonth.from(it) }
                1 -> found[0] to found[0].plusMonths(1)
                else -> found[0] to found[1]
            }
            return VoiceIntent.CompareMonths(a, b)
        }

        // 4. Остаток бюджета
        if (has("бюджет", "budget") && (hasQuestion || has("осталось", "left", "remain", "калд", "калг"))) {
            return VoiceIntent.QueryBudgetLeft
        }

        // 5. Крупнейшие расходы
        if (has("больш", "крупн", "biggest", "largest", "top", "самые", "чоң") && has("расход", "трат", "expens", "spend", "purchas", "чыгым", "сарп")) {
            return VoiceIntent.QueryTopExpenses(period(text))
        }

        // Сколько получено
        val asksHowMuch = has("сколько", "how", "канча")
        val noAmount = PhraseParser.parse(removeSpans(text, hits)).amountMinor == null
        if ((asksHowMuch && has("получил", "заработал", "доход", "earned", "income", "received", "киреше", "таптым")) ||
            (noAmount && has("доходы"))
        ) {
            return VoiceIntent.QueryIncome(period(text))
        }
        // «покажи расходы за вчера», «статистика за месяц»
        if (!asksHowMuch && noAmount && monthMentions(words, today).isEmpty() &&
            (has("статистик", "расходы", "траты", "чыгымдар") || (has("покажи", "show", "көрсөт") && has("расход", "трат", "expens", "чыгым")))
        ) {
            return VoiceIntent.QuerySpent(period(text), categoryPhrase(words))
        }

        // 6. Сколько потрачено
        if (has("сколько", "how", "канча") && has("потрат", "трат", "расход", "заплат", "оплат", "ушло", "ушли", "spent", "spend", "paid", "чыгым", "сарп", "төлө", "харж", "корот", "жумша")) {
            return VoiceIntent.QuerySpent(period(text), categoryPhrase(words))
        }

        // 7. Баланс: общий или конкретного счёта
        if (hasQuestion && !has("потрат", "заплат", "оплат", "ушло", "ушли", "spent", "spend", "paid", "чыгым", "сарп", "төлө", "харж", "корот", "жумша")) {
            val account = AccountMatcher.summarize(hits)
            return if (account == AccountMatch.NotMentioned) VoiceIntent.QueryTotalBalance
            else VoiceIntent.QueryAccountBalance(account)
        }

        // 8. По умолчанию — новая операция
        val withoutAccount = removeSpans(text, hits, stripPreposition = true)
        val cleaned = withoutAccount.replace(addVerbs, " ").replace(fillerOn, " ")
        val parsed = PhraseParser.parse(cleaned, today)
        return VoiceIntent.AddTransaction(
            type = parsed.type,
            amountMinor = parsed.amountMinor,
            note = parsed.note,
            daysAgo = parsed.daysAgo,
            account = AccountMatcher.summarize(hits),
        )
    }

    private fun sentToPerson(
        text: String,
        hits: List<AccountHit>,
        today: LocalDate,
        recipients: List<RecipientRef>,
    ): VoiceIntent? {
        // Два названных счёта — перевод между своими, даже если в фразе есть имя.
        if (hits.map { it.accountId }.distinct().size >= 2) return null
        val rest = removeSpans(text, hits, stripPreposition = true)
        val recipient = Recipients.find(rest, recipients)
        val question = tokens(text).any { it == "сколько" || it == "канча" || it == "how" }
        val incoming = Recipients.isMoneyToMe(rest) ||
            (recipient != null && Recipients.saysSend(text) && Recipients.isIncoming(rest, recipient))
        if (incoming && !question) {
            val parsed = PhraseParser.parse(rest.replace(addVerbs, " "), today)
            return VoiceIntent.AddTransaction(
                type = TxType.INCOME,
                amountMinor = parsed.amountMinor,
                note = parsed.note,
                daysAgo = parsed.daysAgo,
                account = AccountMatcher.summarize(hits),
                categoryId = Category.OTHER_INCOME.key,
            )
        }
        if (incoming || recipient == null || !Recipients.saysSend(text)) return null
        if (tokens(text).any { it == "сколько" || it == "канча" || it == "how" }) {
            return VoiceIntent.QuerySpent(period(text), recipient.name.trim())
        }
        val parsed = PhraseParser.parse(rest.replace(addVerbs, " "), today)
        return VoiceIntent.AddTransaction(
            type = TxType.EXPENSE,
            amountMinor = parsed.amountMinor,
            note = Recipients.cleanNote(parsed.note, recipient),
            daysAgo = parsed.daysAgo,
            account = AccountMatcher.summarize(hits),
            categoryId = recipient.categoryId,
        )
    }

    private val increaseStems = listOf("плюс", "пополн", "увелич", "повыс", "прибав", "толтур", "көбөйт", "plus", "increase", "topup", "replenish")
    private val decreaseStems = listOf("минус", "сниз", "снижа", "уменьш", "убав", "убер", "убра", "отним", "вычт", "азайт", "кемит", "minus", "decrease", "reduce", "subtract", "deduct", "remove")
    /** Значат «добавить деньги на счёт», только если рядом сказано «счёт» или «баланс»: иначе это обычная операция. */
    private val weakIncreaseStems = listOf("добав", "закин", "кошумчала", "add")
    private val balanceNouns = listOf("баланс", "balance")
    private val accountNouns = listOf("счет", "счёт", "account", "эсеп", "эсебин")
    private val changeFillers = setOf(
        "на", "с", "со", "к", "ко", "в", "во", "по", "из", "у", "от", "мой", "моего", "моём", "моем", "мне", "мои",
        "пожалуйста", "сумму", "сумма", "деньги", "денег", "еще", "ещё", "банк", "банка", "банке", "карту", "карты", "карте",
        "сом", "сома", "сому", "сомов", "сомы", "р", "руб", "рублей", "kgs", "som",
        "to", "from", "the", "my", "by", "of", "on", "please", "top", "up",
        "usd", "eur", "доллар", "доллара", "долларов", "евро", "dollar", "dollars", "га", "ге", "дан", "ден",
    )

    /**
     * Изменение баланса на сумму. Если в фразе есть ещё описание («минус 300 наличными такси»)
     * и не сказано «баланс», это обычный расход или доход, и правило не срабатывает.
     */
    private fun balanceChange(text: String, hits: List<AccountHit>, words: List<String>): VoiceIntent.ChangeBalance? {
        fun any(stems: List<String>) = words.any { w -> stems.any { w.startsWith(it) } }
        if (any(listOf("сколько", "канча", "how", "покажи", "show", "көрсөт"))) return null
        val saysBalance = any(balanceNouns)
        val saysAccount = saysBalance || any(accountNouns)
        val topUp = Regex("(?<![\\p{L}])top\\s+up(?![\\p{L}])").containsMatchIn(text)
        val up = topUp || any(increaseStems) || (saysAccount && any(weakIncreaseStems))
        val down = any(decreaseStems)
        if (up == down) return null
        // Без названного счёта и слова «счёт» это не про счёт: «пополни телефон на 100».
        if (hits.isEmpty() && !saysAccount) return null

        val rest = PhraseParser.prepare(removeSpans(text, hits))
        val amount = PhraseParser.parse(removeSpans(text, hits)).amountMinor
        if (!saysBalance) {
            val triggers = increaseStems + decreaseStems + weakIncreaseStems + accountNouns
            val described = tokens(rest).any { w ->
                !w.any { it.isDigit() } && w !in changeFillers && triggers.none { w.startsWith(it) } &&
                    !w.startsWith("тысяч") && w != "тыс" && !w.startsWith("долл")
            }
            if (described) return null
        }
        return VoiceIntent.ChangeBalance(
            account = AccountMatcher.summarize(hits),
            deltaMinor = amount?.let { if (down) -it else it },
            decrease = down,
        )
    }

    private fun tokens(text: String) = text.split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }

    private fun removeSpans(text: String, hits: List<AccountHit>, stripPreposition: Boolean = false): String {
        val sb = StringBuilder(text)
        for (h in hits.distinctBy { it.start }.sortedByDescending { it.start }) {
            var start = h.start
            if (stripPreposition) {
                prepositionBeforeAccount.find(text.substring(0, h.start))?.let { start = it.range.first }
            }
            sb.replace(start, h.end, " ")
        }
        return sb.toString()
    }

    /** «с наличных на Optima» -> (наличные, оптима). Направление по предлогам; иначе по порядку слов. */
    private fun splitTransfer(text: String, hits: List<AccountHit>): Pair<AccountMatch, AccountMatch> {
        val distinct = ArrayList<AccountHit>()
        for (h in hits) if (distinct.none { it.accountId == h.accountId }) distinct += h
        if (distinct.isEmpty()) return AccountMatch.NotMentioned to AccountMatch.NotMentioned
        val fromWord = Regex("(?<![\\p{L}])(с|со|из|from)\\s*$")
        val toWord = Regex("(?<![\\p{L}])(на|в|to|в)\\s*$")
        val kyrgyz = kyrgyzTransfer.containsMatchIn(text) || text.contains("чечип")
        fun role(h: AccountHit): Int {
            val before = text.substring(0, h.start)
            // «накта акчадан»: падеж стоит на слове «акча» после названия счёта.
            val money = Regex("^\\s*акча\\p{L}*").find(text.substring(h.end))?.value
            val word = money ?: text.substring(h.start, h.end)
            return when {
                kyrgyz && listOf("дан", "ден", "тан", "тен", "дон", "дөн").any { word.endsWith(it) } -> -1
                kyrgyz && listOf("га", "ге", "ка", "ке", "го", "гө").any { word.endsWith(it) } -> 1
                fromWord.containsMatchIn(before) -> -1
                toWord.containsMatchIn(before) -> 1
                else -> 0
            }
        }
        if (distinct.size == 1) {
            val h = distinct[0]
            val m = AccountMatch.Found(h.accountId)
            return when (role(h)) {
                1 -> AccountMatch.NotMentioned to m
                else -> if (role(h) == -1) m to AccountMatch.NotMentioned else AccountMatch.NotMentioned to AccountMatch.NotMentioned
            }
        }
        if (distinct.size > 2) {
            return AccountMatch.Ambiguous(distinct.map { it.accountId }) to AccountMatch.Ambiguous(distinct.map { it.accountId })
        }
        val a = distinct[0]
        val b = distinct[1]
        val (from, to) = when {
            role(a) == 1 || role(b) == -1 -> b to a
            else -> a to b
        }
        return AccountMatch.Found(from.accountId) to AccountMatch.Found(to.accountId)
    }

    private val periodWords = listOf(
        "сегодня", "today", "недел", "week", "месяц", "month", "прошл", "last", "этот", "этом", "эту", "этой",
        "this", "все", "всё", "время", "all", "time", "за", "в", "на", "for", "on", "in", "of", "the",
        "вчера", "yesterday", "кечээ", "год", "году", "year", "жыл", "быйыл", "статистик", "бүгүн", "апта", "ай", "айда", "айдын", "өткөн", "ушул", "бул", "үчүн", "убак", "бардык",
    )
    private val fillerWords = listOf(
        "сколько", "я", "мы", "потратил", "потратила", "потрат", "трат", "расход", "заплатил", "заплатила", "заплат",
        "оплат", "ушло", "ушли", "денег", "деньги", "how", "much", "many", "did", "do", "i", "we", "spend", "spent", "paid", "money", "мои", "мой", "my", "у", "меня", "сейчас",
        "покажи", "show", "көрсөт", "расходы", "траты", "чыгымдар", "корот", "жумша", "канча", "мен", "менин", "акча", "чыгым", "сарп", "төлө", "харж",
    )

    fun period(text: String): Period = when {
        Regex("(?<![\\p{L}])(сегодня|today|бүгүн)(?![\\p{L}])").containsMatchIn(text) -> Period.TODAY
        Regex("(?<![\\p{L}])(вчера|yesterday|кечээ)(?![\\p{L}])").containsMatchIn(text) -> Period.YESTERDAY
        Regex("за\\s+год|эт\\p{L}+\\s+году?(?![\\p{L}])|this\\s+year|быйыл|бул\\s+жыл").containsMatchIn(text) -> Period.THIS_YEAR
        Regex("прошл\\p{L}*\\s+месяц|last\\s+month|өткөн\\s+ай").containsMatchIn(text) -> Period.LAST_MONTH
        Regex("недел|апта|(?<![\\p{L}])week").containsMatchIn(text) -> Period.THIS_WEEK
        Regex("все?\\s*врем|всё\\s*врем|all\\s+time|за\\s+вс[её](?![\\p{L}])|бардык\\s+убак").containsMatchIn(text) -> Period.ALL
        else -> Period.THIS_MONTH
    }

    /** Слова, оставшиеся после служебных и «периодных», — это название категории («продукты»). */
    private fun categoryPhrase(words: List<String>): String? {
        val left = words.filter { w ->
            w.length > 1 && periodWords.none { w == it || (it.length > 3 && w.startsWith(it)) } &&
                fillerWords.none { w == it || (it.length > 3 && w.startsWith(it)) } &&
                months.none { m -> m.any { w.startsWith(it) && it.length > 2 } } && !w.all { it.isDigit() }
        }
        return left.joinToString(" ").ifBlank { null }
    }

    /** Названия месяцев в порядке упоминания -> ближайший такой месяц, не позже текущего. */
    private fun monthMentions(words: List<String>, today: LocalDate): List<YearMonth> {
        val current = YearMonth.from(today)
        val result = ArrayList<YearMonth>()
        for (w in words) {
            val idx = months.indexOfFirst { m -> m.any { stem -> if (stem == "ма") w == "май" || w == "мая" || w == "мае" else w.startsWith(stem) } }
            if (idx < 0) continue
            var ym = YearMonth.of(current.year, idx + 1)
            if (ym.isAfter(current)) ym = ym.minusYears(1)
            if (ym !in result) result += ym
        }
        return result
    }
}
