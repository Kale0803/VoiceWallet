package com.example.voicewallet.domain

import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class RecurrenceForecastTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun dates(anchor: String, p: RepeatPeriod, from: String, to: String) =
        Recurrence.between(d(anchor), p, d(from), d(to)).map { it.toString() }

    @Test fun monthEndIsNotLostAfterShortMonths() {
        assertEquals(
            listOf("2027-01-31", "2027-02-28", "2027-03-31", "2027-04-30", "2027-05-31"),
            dates("2027-01-31", RepeatPeriod.MONTHLY, "2027-01-01", "2027-05-31"),
        )
        assertEquals("2028-02-29", Recurrence.after(d("2028-01-30"), RepeatPeriod.MONTHLY, d("2028-01-30")).toString())
        assertEquals("2028-03-30", Recurrence.after(d("2028-01-30"), RepeatPeriod.MONTHLY, d("2028-02-29")).toString())
    }

    @Test fun leapDayYearly() {
        assertEquals(
            listOf("2028-02-29", "2029-02-28", "2030-02-28", "2031-02-28", "2032-02-29"),
            dates("2028-02-29", RepeatPeriod.YEARLY, "2028-01-01", "2032-12-31"),
        )
    }

    @Test fun dailyWeeklyAndYearBoundary() {
        assertEquals(listOf("2028-02-28", "2028-02-29", "2028-03-01"), dates("2028-02-28", RepeatPeriod.DAILY, "2028-02-28", "2028-03-01"))
        assertEquals(listOf("2026-12-28", "2027-01-04"), dates("2026-12-21", RepeatPeriod.WEEKLY, "2026-12-22", "2027-01-04"))
    }

    @Test fun onceHasSingleDate() {
        assertEquals(listOf("2027-01-05"), dates("2027-01-05", RepeatPeriod.ONCE, "2027-01-01", "2027-12-31"))
        assertNull(Recurrence.after(d("2027-01-05"), RepeatPeriod.ONCE, d("2027-01-05")))
    }

    private fun s(id: Long, type: TxType, amount: Long, next: String, p: RepeatPeriod = RepeatPeriod.MONTHLY, on: Boolean = true, account: Long = 1) =
        RecurringEntity(id, type, amount, "c", "t$id", account, p, d(next).toEpochDay(), d(next).toEpochDay(), on, 0)

    private fun tx(id: Long, amount: Long, date: String) = TransactionEntity(
        id, TxType.EXPENSE, amount, "food", "", d(date).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli(), 1,
    )

    private fun forecast(
        schedules: List<RecurringEntity>,
        balance: Long = 1_000,
        horizon: ForecastHorizon = ForecastHorizon.DAYS_30,
        txs: List<TransactionEntity> = emptyList(),
        linked: Set<Long> = emptySet(),
    ) = Forecasting.build(d("2026-12-26"), horizon, balance, schedules, setOf(1L), txs, linked, ZoneOffset.UTC)

    @Test fun balanceIsActualPlusScheduledOnly() {
        val f = forecast(listOf(s(1, TxType.EXPENSE, 1_500, "2027-01-01"), s(2, TxType.INCOME, 5_000, "2027-01-10")))
        assertEquals(5_000L, f.incomeMinor)
        assertEquals(1_500L, f.expenseMinor)
        assertEquals(4_500L, f.endMinor)
        assertEquals(d("2027-01-01"), f.negativeFrom)
        assertEquals(-500L, f.lowestMinor)
    }

    @Test fun emptySchedulesGiveNoForecast() {
        assertFalse(forecast(emptyList()).hasData)
        assertFalse(forecast(listOf(s(1, TxType.EXPENSE, 1, "2027-01-01", on = false))).hasData)
        assertFalse(forecast(listOf(s(1, TxType.EXPENSE, 1, "2027-06-01"))).hasData)
    }

    @Test fun pausedAndArchivedAreExcludedAndCounted() {
        val f = forecast(listOf(s(1, TxType.EXPENSE, 10, "2027-01-01", on = false), s(2, TxType.EXPENSE, 10, "2027-01-01", account = 9)))
        assertEquals(0L, f.expenseMinor)
        assertEquals(1, f.pausedCount)
        assertEquals(1, f.archivedCount)
    }

    @Test fun pausedOnceIsReportedFinishedOnceIsNot() {
        val off = s(1, TxType.EXPENSE, 10, "2027-01-01", RepeatPeriod.ONCE, on = false)
        assertEquals(1, forecast(listOf(off)).pausedCount)
        val done = Forecasting.build(
            d("2026-12-26"), ForecastHorizon.DAYS_30, 0, listOf(off), setOf(1L), emptyList(), emptySet(), ZoneOffset.UTC, setOf(1L),
        )
        assertEquals(0, done.pausedCount)
    }

    @Test fun handEnteredScheduledPaymentIsNotOtherSpending() {
        val rent = tx(1, 3_000, "2026-11-27").copy(categoryKey = "c")
        val f = forecast(listOf(s(1, TxType.EXPENSE, 3_000, "2027-01-01")), txs = listOf(rent))
        assertEquals(0L, f.otherPerDayMinor)
    }

    @Test fun overdueIsCountedOnceAndMarked() {
        val f = forecast(listOf(s(1, TxType.EXPENSE, 100, "2026-12-20", RepeatPeriod.ONCE)))
        assertEquals(1, f.overdueCount)
        assertEquals(100L, f.expenseMinor)
        assertEquals(d("2026-12-26"), f.events.single().date)
    }

    @Test fun monthEndIncludesLastDay() {
        val f = forecast(listOf(s(1, TxType.EXPENSE, 7, "2026-12-31", RepeatPeriod.DAILY)), horizon = ForecastHorizon.MONTH_END)
        assertEquals(7L, f.expenseMinor)
    }

    @Test fun otherSpendingNeedsHistoryAndSkipsScheduled() {
        assertNull(forecast(emptyList(), txs = listOf(tx(1, 500, "2026-12-20"))).otherPerDayMinor)
        val txs = listOf(tx(1, 3_000, "2026-11-27"), tx(2, 9_000, "2026-12-01"))
        val f = forecast(emptyList(), txs = txs, linked = setOf(2L))
        assertEquals(30, f.historyDays)
        assertEquals(100L, f.otherPerDayMinor)
        assertTrue(!f.noOperations)
    }
}
