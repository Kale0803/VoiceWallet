package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Команды «плюс/минус на счёт» и то, что они не перехватывают обычные доходы и расходы. */
class BalanceChangeTest {
    private val today = LocalDate.of(2026, 12, 27)
    private val cash = 1L
    private val sim = 2L
    private val opt = 3L
    private val mb = 4L
    private val piggy = 5L
    private val accounts = listOf(
        AccountRef(cash, AccountAliases.forSystemKey("cash")),
        AccountRef(sim, AccountAliases.forSystemKey("simbank")),
        AccountRef(opt, AccountAliases.forSystemKey("optima")),
        AccountRef(mb, AccountAliases.forSystemKey("mbank")),
        AccountRef(piggy, emptyList(), listOf("Моя Копилка")),
    )

    private fun parse(s: String, refs: List<AccountRef> = accounts) = IntentParser.parse(s, refs, today)

    private fun assertChange(phrase: String, account: Long, delta: Long) {
        val i = parse(phrase)
        assertTrue("$phrase -> $i", i is VoiceIntent.ChangeBalance)
        i as VoiceIntent.ChangeBalance
        assertEquals(phrase, AccountMatch.Found(account), i.account)
        assertEquals(phrase, delta, i.deltaMinor)
    }

    @Test fun decrease() {
        assertChange("снизь баланс Оптимабанк на 100 сом", opt, -10_000)
        assertChange("Снизь баланс ОПТИМА БАНК на 100 сомов", opt, -10_000)
        assertChange("убери 100 со счёта мбанк", mb, -10_000)
        assertChange("минус 250 мбанк", mb, -25_000)
        assertChange("уменьши наличные на двести", cash, -20_000)
        assertChange("reduce mbank balance by 100", mb, -10_000)
        assertChange("симбанктан минус 50", sim, -5_000)
    }

    @Test fun increase() {
        assertChange("плюс 250 на счёт мбанк", mb, 25_000)
        assertChange("пополни оптиму на 1 000", opt, 100_000)
        assertChange("пополни м банк на 500 сом", mb, 50_000)
        assertChange("добавь 300 на счет симбанк", sim, 30_000)
        assertChange("увеличь баланс наличных на 2 тысячи", cash, 200_000)
        assertChange("top up optima 100", opt, 10_000)
    }

    @Test fun customNameInAnyCaseAndSpacing() {
        assertChange("пополни мою копилку на 100", piggy, 10_000)
        assertChange("минус 100 моякопилка", piggy, -10_000)
        assertChange("плюс 100 на МОЯ КОПИЛКА", piggy, 10_000)
    }

    @Test fun setBalanceStillSets() {
        assertEquals(
            VoiceIntent.AdjustBalance(AccountMatch.Found(mb), 500_000),
            parse("установи баланс мбанк 5000"),
        )
    }

    @Test fun unknownOrSeveralAccountsAreNotGuessed() {
        val none = parse("снизь баланс на 100") as VoiceIntent.ChangeBalance
        assertEquals(AccountMatch.NotMentioned, none.account)
        // Незнакомое название: ничего не меняется, открывается черновик без счёта.
        val unknown = parse("убери 100 со счета демир") as VoiceIntent.AddTransaction
        assertEquals(AccountMatch.NotMentioned, unknown.account)
        val two = parse("плюс 100 оптима мбанк") as VoiceIntent.ChangeBalance
        assertTrue(two.account is AccountMatch.Ambiguous)
    }

    @Test fun sameNameOnTwoAccountsIsAmbiguous() {
        val twins = accounts + AccountRef(9, emptyList(), listOf("Мбанк"))
        val i = parse("плюс 100 на мбанк", twins) as VoiceIntent.ChangeBalance
        assertEquals(AccountMatch.Ambiguous(listOf(mb, 9)), i.account)
    }

    @Test fun missingAmountIsReported() {
        val i = parse("пополни мбанк") as VoiceIntent.ChangeBalance
        assertEquals(null, i.deltaMinor)
    }

    @Test fun ordinaryOperationsAreNotTakenOver() {
        listOf(
            "минус 300 наличными такси",
            "пополни телефон на 100",
            "пополнил телефон на 100 с мбанка",
            "добавь 500 наличными",
            "кофе 250 с мбанка",
            "убрал квартиру 500 наличными",
        ).forEach { assertTrue("$it -> ${parse(it)}", parse(it) is VoiceIntent.AddTransaction) }
        assertEquals(TxType.INCOME, (parse("зарплата 500 на счет мбанк") as VoiceIntent.AddTransaction).type)
    }

    @Test fun topUpFromAnotherAccountIsTransfer() {
        val i = parse("пополни мбанк с наличных на 500") as VoiceIntent.Transfer
        assertEquals(AccountMatch.Found(cash), i.from)
        assertEquals(AccountMatch.Found(mb), i.to)
    }
}
