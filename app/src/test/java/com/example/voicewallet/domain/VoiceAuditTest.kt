package com.example.voicewallet.domain

import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Сценарии аудита голосового помощника: суммы, даты, заметки, неоднозначности, повторы. */
class VoiceAuditTest {
    private val today = LocalDate.of(2026, 12, 25) // пятница
    private fun parse(s: String) = PhraseParser.parse(s, today)
    private fun amount(s: String) = parse(s).amountMinor
    private fun issue(s: String) = PhraseGuard.check(s).amount

    @Test fun colloquialAmounts() {
        mapOf(
            "пару сотен на кофе" to 200L, "полторы сотни на кофе" to 150L, "пятихатка на продукты" to 500L,
            "1.5к на такси" to 1500L, "3 тысячи и 500 на продукты" to 3500L, "эки жарым миң сомго азык" to 2500L,
            "бир жарым миң айлык" to 1500L, "уч жуз сомго такси" to 300L, "spent a hundred on groceries" to 100L,
            "spent a couple hundred on food" to 200L, "twelve hundred rent" to 1200L, "half a million salary" to 500_000L,
            "got paid 2 grand" to 2000L, "такси 200 в 18:30" to 200L,
        ).forEach { (phrase, som) -> assertEquals(phrase, som * 100, amount(phrase)) }
        assertEquals(TxType.INCOME, parse("got paid 2 grand").type)
        assertEquals(1250L, ForeignCurrency.detect("lunch for 12 dollars and 50 cents")?.amountMinor)
    }

    @Test fun spokenDates() {
        mapOf(
            "кофе 250 3 декабря" to 22, "3 декабря такси 250" to 22, "такси 250 в пятницу" to 0,
            "в прошлый понедельник аптека 700" to 4, "одиннадцать дней назад такси 200" to 11,
            "paid 500 for rent last friday" to 7, "такси 200 позавчера" to 2, "coffee 100 on December 24th" to 1,
            "эртең менен нан 50 сом" to 0, "завтрак 300" to 0,
        ).forEach { (phrase, days) ->
            val p = parse(phrase)
            assertEquals(phrase, days, p.daysAgo)
            assertNull(phrase, p.dateIssue)
        }
        assertEquals(25_000L, amount("кофе 250 3 декабря"))
        assertEquals("Кофе", parse("кофе 250 3 декабря").note)
    }

    @Test fun unclearDatesAreAsked() {
        assertEquals(DateIssue.FUTURE, parse("завтра оплачу интернет 900").dateIssue)
        assertEquals(DateIssue.FUTURE, parse("такси 300 сом эртең").dateIssue)
        assertEquals(DateIssue.VAGUE, parse("на прошлой неделе такси 300").dateIssue)
        assertEquals(DateIssue.VAGUE, parse("5 января получил зарплату 40000").dateIssue)
        assertEquals(DateIssue.VAGUE, parse("пару дней назад такси 300").dateIssue)
    }

    @Test fun ambiguousAmountsAreAsked() {
        listOf(
            "потратил 300 на такси и 200 на обед", "кофе 150, такси 250", "потратил двести на кофе и триста на такси",
        ).forEach { assertEquals(it, AmountIssue.SEVERAL, issue(it)) }
        assertEquals(AmountIssue.EITHER, issue("300 или 400 на такси"))
        assertEquals(AmountIssue.EITHER, issue("триста или четыреста на такси"))
        listOf("такси три пятьдесят", "два пятьсот на продукты", "two fifty for taxi", "двести с половиной")
            .forEach { assertEquals(it, AmountIssue.UNCLEAR, issue(it)) }
    }

    @Test fun ordinaryPhrasesAreNotQuestioned() {
        listOf(
            "такси триста пятьдесят", "кофе 250", "купил 2 кофе за 300", "iphone 15 50000", "два кофе пятьсот сом",
            "3 тысячи и 500 на продукты", "2 тысячи 500 такси", "хлеб 300 сом 50 тыйын", "3 декабря такси 250",
            "обед на 450 в кафе навои 25", "lunch for 12 dollars and 50 cents", "такси 200, заметка: 2 чемодана и 30 минут",
            "полторы тысячи на такси", "эки жүз элүү сом такси", "не дорогой кофе 100",
        ).forEach {
            val check = PhraseGuard.check(it)
            assertFalse(it, check.negated)
            assertNull(it, check.amount)
        }
    }

    @Test fun negationAndCancelAreNotOperations() {
        listOf("не покупал кофе за 200", "отмени такси 200", "удали 500", "не надо записывать 300", "don't record 40 for taxi")
            .forEach { assertTrue(it, PhraseGuard.check(it).negated) }
    }

    @Test fun wordsThatOnlyLookLikeNegationAreRecorded() {
        listOf(
            "удалил зуб 3000 наличными", "cancel netflix fee 200", "получил зарплату 50 тысяч, не надо тратить",
            "отменил подписку, вернули 500", "жарым кило эт 300", "iphone 15 pro 90000",
        ).forEach {
            val check = PhraseGuard.check(it)
            assertFalse(it, check.negated)
            assertNull(it, check.amount)
        }
        assertEquals(AmountIssue.SEVERAL, issue("такси двести обед триста"))
    }

    @Test fun commentGoesToNoteAndItsNumbersAreNotTheAmount() {
        val cash = AccountRef(1, AccountAliases.forSystemKey("cash"))
        val intent = IntentParser.parse("такси 200 наличными, комментарий поездка на 5 этаж", listOf(cash), today)
            as VoiceIntent.AddTransaction
        assertEquals(20_000L, intent.amountMinor)
        assertEquals("Такси. Поездка на 5 этаж", intent.note)
        assertEquals(AccountMatch.Found(1), intent.account)
    }

    @Test fun repeatIsNoticedOnlyForTheSameRecentEntry() {
        val saved = listOf(TransactionEntity(1, TxType.EXPENSE, 20_000, "transport", "Такси", 1_000_000, 1))
        fun repeat(amount: Long = 20_000, account: Long = 1, at: Long = 1_030_000) =
            DuplicateCheck.isRepeat(saved, TxType.EXPENSE, amount, account, at)
        assertTrue(repeat())
        assertFalse(repeat(amount = 25_000))
        assertFalse(repeat(account = 2))
        assertFalse(repeat(at = 1_000_000 + DuplicateCheck.WINDOW_MS + 1))
    }
}
