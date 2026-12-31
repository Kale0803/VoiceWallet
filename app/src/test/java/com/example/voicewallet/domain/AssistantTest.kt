package com.example.voicewallet.domain

import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class AssistantTest {
    private val today = LocalDate.of(2026, 12, 19) // суббота
    private val zone = ZoneId.of("Asia/Bishkek")

    private val cash = 1L
    private val sim = 2L
    private val opt = 3L
    private val mb = 4L
    private val accounts = listOf(
        AccountRef(cash, AccountAliases.forSystemKey("cash") + "наличные"),
        AccountRef(sim, AccountAliases.forSystemKey("simbank")),
        AccountRef(opt, AccountAliases.forSystemKey("optima")),
        AccountRef(mb, AccountAliases.forSystemKey("mbank")),
    )

    private fun parse(s: String) = IntentParser.parse(s, accounts, today)

    // ---- команды из ТЗ ----

    @Test fun addExpenseCash() {
        val i = parse("Добавь 500 сомов на продукты наличными") as VoiceIntent.AddTransaction
        assertEquals(TxType.EXPENSE, i.type)
        assertEquals(50_000L, i.amountMinor)
        assertEquals("Продукты", i.note)
        assertEquals(AccountMatch.Found(cash), i.account)
    }

    @Test fun addExpenseFromMbank() {
        val i = parse("Запиши 1 200 сомов на топливо с MBank") as VoiceIntent.AddTransaction
        assertEquals(120_000L, i.amountMinor)
        assertEquals("Топливо", i.note)
        assertEquals(AccountMatch.Found(mb), i.account)
    }

    @Test fun transferCashToOptima() {
        val i = parse("Переведи 5 тысяч сомов с наличных на Optima") as VoiceIntent.Transfer
        assertEquals(500_000L, i.amountMinor)
        assertEquals(AccountMatch.Found(cash), i.from)
        assertEquals(AccountMatch.Found(opt), i.to)
    }

    @Test fun transferDirectionFollowsPrepositionsNotOrder() {
        val i = parse("переведи 3000 на симбанк с оптимы") as VoiceIntent.Transfer
        assertEquals(AccountMatch.Found(opt), i.from)
        assertEquals(AccountMatch.Found(sim), i.to)
    }

    @Test fun totalBalanceQuestion() {
        assertEquals(VoiceIntent.QueryTotalBalance, parse("Сколько у меня сейчас денег всего?"))
        assertEquals(VoiceIntent.QueryTotalBalance, parse("how much money do I have"))
    }

    @Test fun accountBalanceQuestion() {
        assertEquals(VoiceIntent.QueryAccountBalance(AccountMatch.Found(mb)), parse("Сколько денег находится в MBank?"))
        assertEquals(VoiceIntent.QueryAccountBalance(AccountMatch.Found(cash)), parse("сколько у меня наличных"))
    }

    @Test fun spentThisWeek() {
        val i = parse("Сколько я потратил за эту неделю?") as VoiceIntent.QuerySpent
        assertEquals(Period.THIS_WEEK, i.period)
        assertEquals(null, i.categoryText)
    }

    @Test fun spentOnCategoryThisMonth() {
        val i = parse("Сколько я потратил на продукты в этом месяце?") as VoiceIntent.QuerySpent
        assertEquals(Period.THIS_MONTH, i.period)
        assertEquals("продукты", i.categoryText)
    }

    @Test fun biggestExpenses() {
        assertEquals(VoiceIntent.QueryTopExpenses(Period.THIS_MONTH), parse("Покажи мои самые большие расходы"))
    }

    @Test fun compareNovemberAndDecember() {
        assertEquals(
            VoiceIntent.CompareMonths(YearMonth.of(2026, 11), YearMonth.of(2026, 12)),
            parse("Сравни расходы за ноябрь и декабрь"),
        )
    }

    @Test fun compareUsesPreviousYearForFutureMonth() {
        val i = parse("сравни расходы за ноябрь и декабрь").let { IntentParser.parse("сравни декабрь", accounts, LocalDate.of(2026, 3, 1)) }
        assertEquals(VoiceIntent.CompareMonths(YearMonth.of(2025, 12), YearMonth.of(2026, 1)), i)
    }

    @Test fun adjustCashBalance() {
        val i = parse("Измени баланс наличных на 10 тысяч сомов") as VoiceIntent.AdjustBalance
        assertEquals(AccountMatch.Found(cash), i.account)
        assertEquals(1_000_000L, i.newBalanceMinor)
    }

    @Test fun budgetLeft() {
        assertEquals(VoiceIntent.QueryBudgetLeft, parse("Сколько у меня осталось до месячного бюджета?"))
    }

    // ---- неоднозначность и безопасность ----

    @Test fun accountNotMentionedIsNeverGuessed() {
        val i = parse("кофе 250") as VoiceIntent.AddTransaction
        assertEquals(AccountMatch.NotMentioned, i.account)
        assertEquals(25_000L, i.amountMinor)
    }

    @Test fun twoAccountsInOneExpenseIsAmbiguous() {
        val i = parse("кофе 250 наличными или с mbank") as VoiceIntent.AddTransaction
        assertTrue(i.account is AccountMatch.Ambiguous)
    }

    @Test fun transferWithoutAccountsLeavesBothUnresolved() {
        val i = parse("переведи 1000 сомов") as VoiceIntent.Transfer
        assertEquals(AccountMatch.NotMentioned, i.from)
        assertEquals(AccountMatch.NotMentioned, i.to)
    }

    @Test fun cashbackIsNotTheCashAccount() {
        val i = parse("получил кэшбэк 300") as VoiceIntent.AddTransaction
        assertEquals(TxType.INCOME, i.type)
        assertEquals(AccountMatch.NotMentioned, i.account)
    }

    @Test fun wordEndingWithPrepositionLetterIsNotCut() {
        val i = parse("автобус 30 наличными") as VoiceIntent.AddTransaction
        assertEquals("Автобус", i.note)
        assertEquals(AccountMatch.Found(cash), i.account)
    }

    @Test fun englishCommands() {
        val add = parse("add 300 for lunch cash") as VoiceIntent.AddTransaction
        assertEquals(30_000L, add.amountMinor)
        assertEquals(AccountMatch.Found(cash), add.account)
        val tr = parse("transfer 2000 from cash to mbank") as VoiceIntent.Transfer
        assertEquals(AccountMatch.Found(cash), tr.from)
        assertEquals(AccountMatch.Found(mb), tr.to)
        assertEquals(Period.THIS_WEEK, (parse("how much did I spend this week") as VoiceIntent.QuerySpent).period)
    }

    @Test fun blankIsUnknown() = assertEquals(VoiceIntent.Unknown, parse("   "))

    // ---- когда спрашивать ИИ ----

    @Test fun completeLocalIntentsDoNotNeedAi() {
        for (phrase in listOf("кофе 500", "сколько у меня денег", "переведи 1000 с мбанка на наличные", "сколько осталось по бюджету")) {
            assertTrue(phrase, !IntentParser.needsHelp(parse(phrase)))
        }
    }

    @Test fun blankOrAmountlessPhrasesNeedAi() {
        assertTrue(IntentParser.needsHelp(parse("   ")))
        assertTrue(IntentParser.needsHelp(parse("кофе"))) // суммы нет ни цифрами, ни словами
        assertTrue(IntentParser.needsHelp(parse("переведи с наличных на мбанк")))
        assertTrue(IntentParser.needsHelp(parse("измени баланс наличных")))
    }

    @Test fun amountlessPhraseStillFallsBackToLocalDraft() {
        // если ИИ недоступен, остаётся черновик, где сумму введёт пользователь
        val i = parse("кофе") as VoiceIntent.AddTransaction
        assertEquals(null, i.amountMinor)
        assertEquals("Кофе", i.note)
    }

    @Test fun howMuchPaidIsASpendingQuestionNotBalance() {
        val q = parse("сколько я заплатил за кофе") as VoiceIntent.QuerySpent
        assertEquals("кофе", q.categoryText)
        assertEquals(Period.THIS_MONTH, q.period)
        assertEquals(Period.THIS_WEEK, (parse("how much have I paid this week") as VoiceIntent.QuerySpent).period)
    }

    // ---- движок запросов ----

    private fun ms(d: LocalDate) = d.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
    private fun tx(type: TxType, amount: Long, cat: String, d: LocalDate, id: Long = 0) =
        TransactionEntity(id = id, type = type, amountMinor = amount, categoryKey = cat, note = "", timestamp = ms(d), accountId = 1)

    private val data = listOf(
        tx(TxType.EXPENSE, 10_000, "food", today, 1),
        tx(TxType.EXPENSE, 50_000, "transport", today.minusDays(2), 2),   // эта неделя (пн 14.12)
        tx(TxType.EXPENSE, 30_000, "food", today.minusDays(10), 3),      // этот месяц, не эта неделя
        tx(TxType.EXPENSE, 70_000, "food", today.minusMonths(1), 4),     // прошлый месяц
        tx(TxType.INCOME, 999_999, "salary", today, 5),
    )

    @Test fun spentByPeriod() {
        assertEquals(10_000L, QueryEngine.spent(data, Period.TODAY, today, zone))
        assertEquals(60_000L, QueryEngine.spent(data, Period.THIS_WEEK, today, zone))
        assertEquals(90_000L, QueryEngine.spent(data, Period.THIS_MONTH, today, zone))
        assertEquals(70_000L, QueryEngine.spent(data, Period.LAST_MONTH, today, zone))
        assertEquals(160_000L, QueryEngine.spent(data, Period.ALL, today, zone))
    }

    @Test fun spentByCategoryIgnoresIncome() {
        assertEquals(40_000L, QueryEngine.spent(data, Period.THIS_MONTH, today, zone, setOf("food")))
    }

    @Test fun topExpensesSortedAndLimited() {
        assertEquals(listOf(2L, 3L), QueryEngine.topExpenses(data, Period.THIS_MONTH, today, zone, 2).map { it.id })
    }

    @Test fun monthComparison() {
        assertEquals(90_000L, QueryEngine.monthExpense(data, YearMonth.of(2026, 12), zone))
        assertEquals(70_000L, QueryEngine.monthExpense(data, YearMonth.of(2026, 11), zone))
    }

    // ---- числа словами и кыргызский ----

    @Test fun spokenAmountIsUnderstoodLocallyWithoutAi() {
        val i = parse("кофе пятьсот") as VoiceIntent.AddTransaction
        assertEquals(50_000L, i.amountMinor)
        assertTrue(!IntentParser.needsHelp(i))
        val t = parse("переведи двести пятьдесят сом с наличных на мбанк") as VoiceIntent.Transfer
        assertEquals(25_000L, t.amountMinor)
    }

    @Test fun kyrgyzSpending() {
        val a = parse("кечээ такси эки жүз элүү сом сарптадым") as VoiceIntent.AddTransaction
        assertEquals(TxType.EXPENSE, a.type)
        assertEquals(25_000L, a.amountMinor)
        assertEquals(1, a.daysAgo)
        val inc = parse("маяна элүү миң сом түштү") as VoiceIntent.AddTransaction
        assertEquals(TxType.INCOME, inc.type)
        assertEquals(5_000_000L, inc.amountMinor)
    }

    @Test fun kyrgyzQuestions() {
        assertEquals(VoiceIntent.QuerySpent(Period.TODAY, null), parse("бүгүн канча сарптадым"))
        assertEquals(VoiceIntent.QuerySpent(Period.LAST_MONTH, null), parse("өткөн айда канча сарптадым"))
        assertEquals(VoiceIntent.QuerySpent(Period.THIS_WEEK, null), parse("бул апта канча чыгым"))
        assertEquals(VoiceIntent.QueryTotalBalance, parse("баланс канча"))
        assertEquals(VoiceIntent.QueryTotalBalance, parse("эсепте канча калды"))
        assertEquals(VoiceIntent.QueryBudgetLeft, parse("бюджет канча калды"))
    }

    @Test fun kyrgyzTransferKeepsOrderOfAccounts() {
        val t = parse("мбанктан накталайга бир миң сом которуп бер") as VoiceIntent.Transfer
        assertEquals(100_000L, t.amountMinor)
        assertEquals(AccountMatch.Found(mb), t.from)
        assertEquals(AccountMatch.Found(cash), t.to)
    }

    @Test fun russianWordsThatLookKyrgyzAreNotMisread() {
        // «который» не должен включать перевод, «он» не должно становиться числом
        val a = parse("кофе который он купил 200") as VoiceIntent.AddTransaction
        assertEquals(20_000L, a.amountMinor)
    }

    @Test fun moneyGoneIsASpendingQuestionNotBalance() {
        val r = IntentParser.parse("сколько у меня ушло на еду", emptyList(), java.time.LocalDate.of(2026, 12, 22))
        org.junit.Assert.assertTrue(r is VoiceIntent.QuerySpent)
    }
}
