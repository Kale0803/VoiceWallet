package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/** Разговорные команды помощника: суммы, переводы, запросы, русский и кыргызский. */
class VoiceCommandTest {
    private val today = LocalDate.of(2026, 12, 23)
    private val accounts = listOf("cash", "simbank", "optima", "mbank").mapIndexed { i, key ->
        AccountRef(i + 1L, AccountAliases.forSystemKey(key))
    }
    private val cash = AccountMatch.Found(1)
    private val sim = AccountMatch.Found(2)
    private val mb = AccountMatch.Found(4)

    private fun parse(s: String) = IntentParser.parse(s, accounts, today)
    private fun add(s: String) = parse(s) as VoiceIntent.AddTransaction
    private fun amount(s: String) = PhraseParser.parse(s).amountMinor

    @Test fun examplesFromTheRequest() {
        val food = add("Потратил 300 сом на продукты")
        assertEquals(TxType.EXPENSE, food.type)
        assertEquals(30_000L, food.amountMinor)
        assertEquals("Продукты", food.note)

        val salary = add("Получил зарплату 25 тысяч сом")
        assertEquals(TxType.INCOME, salary.type)
        assertEquals(2_500_000L, salary.amountMinor)
        assertEquals("Зарплату", salary.note)

        assertEquals(VoiceIntent.QuerySpent(Period.TODAY, null), parse("Сколько я потратил сегодня?"))
        assertEquals(VoiceIntent.Transfer(50_000, cash, sim), parse("Переведи 500 сом с наличных на Simbank"))
    }

    @Test fun colloquialAmounts() {
        assertEquals(250_000L, amount("такси 2 тысячи 500"))
        assertEquals(150_000L, amount("полторы тысячи на такси"))
        assertEquals(50_000L, amount("пол тысячи за обед"))
        assertEquals(200_000L, amount("отдал 2 косаря"))
        assertEquals(100_000L, amount("косарь за бензин"))
        assertEquals(20_000L, amount("две сотки на кофе"))
        assertEquals(5_000L, amount("полтинник на проезд"))
        assertEquals(2_500_000L, amount("получил 25 тыщ"))
        assertEquals(30_050L, amount("хлеб 300 сом 50 тыйын"))
        assertEquals(30_000L, amount("купил 2 кофе за 300"))
        assertEquals(5_000_000L, amount("iphone 15 50000"))
        assertEquals(null, amount("купил 3 кг"))
    }

    @Test fun datesAreNotAmounts() {
        val p = PhraseParser.parse("3 дня назад такси 200")
        assertEquals(3, p.daysAgo)
        assertEquals(20_000L, p.amountMinor)
        assertEquals("Такси", p.note)
        assertEquals(7, PhraseParser.parse("неделю назад кино 400").daysAgo)
    }

    @Test fun incomingTransferIsIncomeButBetweenOwnAccountsIsTransfer() {
        assertEquals(TxType.INCOME, add("пришел перевод 5000 на мбанк").type)
        assertEquals(TxType.INCOME, add("получил перевод от мамы 500").type)
        assertEquals(VoiceIntent.Transfer(100_000, mb, cash), parse("снял с мбанка 1000 наличными"))
        assertEquals(VoiceIntent.Transfer(70_000, mb, sim), parse("скинь 700 с мбанка на симбанк"))
        assertEquals(TxType.EXPENSE, add("снял квартиру за 20000 с мбанка").type)
    }

    @Test fun statisticsQuestions() {
        assertEquals(VoiceIntent.QuerySpent(Period.YESTERDAY, null), parse("сколько я потратил вчера"))
        assertEquals(VoiceIntent.QuerySpent(Period.THIS_YEAR, null), parse("сколько я потратил в этом году"))
        assertEquals(VoiceIntent.QueryIncome(Period.THIS_MONTH), parse("сколько я заработал за месяц"))
        assertEquals(VoiceIntent.QuerySpent(Period.TODAY, null), parse("покажи расходы за сегодня"))
        assertEquals(VoiceIntent.QuerySpent(Period.THIS_WEEK, null), parse("статистика за неделю"))
    }

    @Test fun kyrgyz() {
        assertEquals(2_500_000L, add("айлык алдым 25 миң сом").amountMinor)
        assertEquals(TxType.INCOME, add("айлык алдым 25 миң сом").type)
        val food = add("азыкка 300 сом короттум")
        assertEquals(TxType.EXPENSE, food.type)
        assertEquals(30_000L, food.amountMinor)
        assertEquals(VoiceIntent.Transfer(50_000, cash, sim), parse("симбанкка наличкадан 500 сом котор"))
        assertEquals(VoiceIntent.Transfer(50_000, mb, cash), parse("накта акчага мбанктан 500 сом которуп бер"))
        assertEquals(VoiceIntent.QuerySpent(Period.YESTERDAY, null), parse("кечээ канча короттум"))
        assertEquals(VoiceIntent.QueryIncome(Period.THIS_MONTH), parse("бул айда канча киреше"))
    }

    @Test fun localResultFillsGapsInAiAnswer() {
        val local = add("кофе 250 наличными")
        val ai = VoiceIntent.AddTransaction(TxType.EXPENSE, null, "кофе", 0, AccountMatch.NotMentioned)
        val merged = IntentParser.complete(ai, local) as VoiceIntent.AddTransaction
        assertEquals(25_000L, merged.amountMinor)
        assertEquals(cash, merged.account)
    }
}
