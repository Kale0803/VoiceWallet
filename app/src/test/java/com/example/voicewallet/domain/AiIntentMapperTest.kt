package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class AiIntentMapperTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val ids = setOf(1L, 2L, 3L)
    private fun map(dto: AiIntentDto) = AiIntentMapper.map(dto, ids, today)

    @Test fun addTransactionIsMappedWithMinorUnits() {
        val i = map(AiIntentDto("add_transaction", type = "EXPENSE", amount = 250.5, note = " кофе ", daysAgo = 1, accountId = 2)) as VoiceIntent.AddTransaction
        assertEquals(TxType.EXPENSE, i.type)
        assertEquals(25_050L, i.amountMinor)
        assertEquals("кофе", i.note)
        assertEquals(1, i.daysAgo)
        assertEquals(AccountMatch.Found(2), i.account)
    }

    @Test fun unknownAccountIdsAreNeverTrusted() {
        val i = map(AiIntentDto("add_transaction", type = "INCOME", amount = 10.0, accountId = 99)) as VoiceIntent.AddTransaction
        assertEquals(AccountMatch.NotMentioned, i.account)
    }

    @Test fun badAmountsBecomeNullSoTheAppAsks() {
        for (bad in listOf(-5.0, 0.0, Double.NaN, Double.POSITIVE_INFINITY, 1e12)) {
            val i = map(AiIntentDto("add_transaction", type = "EXPENSE", amount = bad)) as VoiceIntent.AddTransaction
            assertEquals("amount $bad", null, i.amountMinor)
        }
    }

    @Test fun daysAgoIsClamped() {
        val a = map(AiIntentDto("add_transaction", type = "EXPENSE", amount = 1.0, daysAgo = 9999)) as VoiceIntent.AddTransaction
        val b = map(AiIntentDto("add_transaction", type = "EXPENSE", amount = 1.0, daysAgo = -4)) as VoiceIntent.AddTransaction
        assertEquals(365, a.daysAgo)
        assertEquals(0, b.daysAgo)
    }

    @Test fun unknownTypeOrActionIsUnknown() {
        assertEquals(VoiceIntent.Unknown, map(AiIntentDto("add_transaction", type = "LOAN", amount = 1.0)))
        assertEquals(VoiceIntent.Unknown, map(AiIntentDto("drop_table")))
        assertEquals(VoiceIntent.Unknown, map(AiIntentDto("unknown")))
    }

    @Test fun transferToSameAccountDropsBothSides() {
        val i = map(AiIntentDto("transfer", amount = 100.0, fromAccountId = 2, toAccountId = 2)) as VoiceIntent.Transfer
        assertEquals(AccountMatch.NotMentioned, i.from)
        assertEquals(AccountMatch.NotMentioned, i.to)
        assertEquals(10_000L, i.amountMinor)
    }

    @Test fun adjustBalanceAllowsZeroButNotNegative() {
        assertEquals(0L, (map(AiIntentDto("adjust_balance", accountId = 1, amount = 0.0)) as VoiceIntent.AdjustBalance).newBalanceMinor)
        assertEquals(null, (map(AiIntentDto("adjust_balance", accountId = 1, amount = -1.0)) as VoiceIntent.AdjustBalance).newBalanceMinor)
    }

    @Test fun queriesMapAndPeriodsFallBackToThisMonth() {
        assertEquals(VoiceIntent.QueryTotalBalance, map(AiIntentDto("query_total_balance")))
        assertEquals(VoiceIntent.QueryBudgetLeft, map(AiIntentDto("query_budget_left")))
        assertEquals(VoiceIntent.QuerySpent(Period.TODAY, "еда"), map(AiIntentDto("query_spent", period = "TODAY", categoryText = " еда ")))
        assertEquals(VoiceIntent.QuerySpent(Period.THIS_MONTH, null), map(AiIntentDto("query_spent", period = "FOREVER", categoryText = " ")))
        assertEquals(VoiceIntent.QueryTopExpenses(Period.LAST_MONTH), map(AiIntentDto("query_top_expenses", period = "LAST_MONTH")))
    }

    @Test fun compareMonthsParsesOrDefaultsToLastVsThis() {
        assertEquals(VoiceIntent.CompareMonths(YearMonth.of(2026, 10), YearMonth.of(2026, 11)), map(AiIntentDto("compare_months", monthA = "2026-10", monthB = "2026-11")))
        val d = map(AiIntentDto("compare_months", monthA = "bad", monthB = null)) as VoiceIntent.CompareMonths
        assertEquals(YearMonth.of(2026, 11), d.first)
        assertEquals(YearMonth.of(2026, 12), d.second)
    }

    @Test fun proxyAssistantRequiresHttpsAndToken() {
        assertTrue(ProxyAssistant.createOrNull("", "t") == null)
        assertTrue(ProxyAssistant.createOrNull("http://x.example", "t") == null)
        assertTrue(ProxyAssistant.createOrNull("https://x.example", "") == null)
        assertTrue(ProxyAssistant.createOrNull("https://x.example/", "t") != null)
    }
}
