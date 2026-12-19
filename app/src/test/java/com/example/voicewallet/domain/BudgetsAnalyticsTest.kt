package com.example.voicewallet.domain

import com.example.voicewallet.data.BalanceAdjustmentEntity
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxSource
import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

class BudgetsAnalyticsTest {
    private val zone = ZoneId.of("UTC")
    private fun ms(y: Int, m: Int, d: Int) = LocalDate.of(y, m, d).atStartOfDay(zone).toInstant().toEpochMilli()

    private var nextId = 1L
    private fun tx(type: TxType, amount: Long, cat: String, account: Long, at: Long) =
        TransactionEntity(nextId++, type, amount, cat, "", at, account, TxSource.MANUAL)

    // ---- бюджеты ----

    @Test fun levelsAtThresholds() {
        assertEquals(BudgetLevel.OK, BudgetRules.level(7_999, 10_000))
        assertEquals(BudgetLevel.WARN_80, BudgetRules.level(8_000, 10_000))
        assertEquals(BudgetLevel.WARN_80, BudgetRules.level(8_999, 10_000))
        assertEquals(BudgetLevel.WARN_90, BudgetRules.level(9_000, 10_000))
        assertEquals(BudgetLevel.WARN_90, BudgetRules.level(9_999, 10_000))
        assertEquals(BudgetLevel.OVER, BudgetRules.level(10_000, 10_000))
        assertEquals(BudgetLevel.OVER, BudgetRules.level(15_000, 10_000))
    }

    @Test fun statusShowsLeftAndOverspend() {
        val s = BudgetRules.status(12_500, 10_000)
        assertEquals(125, s.percent)
        assertEquals(-2_500, s.leftMinor)
        assertEquals(BudgetLevel.OVER, s.level)
    }

    @Test fun warningOnlyWhenLevelRises() {
        assertEquals(BudgetLevel.WARN_90, BudgetRules.crossed(BudgetLevel.WARN_80, BudgetLevel.WARN_90))
        assertNull(BudgetRules.crossed(BudgetLevel.WARN_90, BudgetLevel.WARN_90))
        assertNull(BudgetRules.crossed(BudgetLevel.OVER, BudgetLevel.OK))
    }

    @Test fun limitMustBePositive() {
        assertEquals(FinanceError.INVALID_AMOUNT, BudgetRules.validateLimit(0))
        assertNull(BudgetRules.validateLimit(1))
    }

    @Test fun spentInMonthCountsOnlyExpensesOfCategoryAndMonth() {
        val txs = listOf(
            tx(TxType.EXPENSE, 100, "food", 1, ms(2026, 12, 5)),
            tx(TxType.EXPENSE, 50, "food", 2, ms(2026, 12, 31)),
            tx(TxType.EXPENSE, 70, "food", 1, ms(2026, 11, 30)),
            tx(TxType.EXPENSE, 10, "fun", 1, ms(2026, 12, 6)),
            tx(TxType.INCOME, 999, "food", 1, ms(2026, 12, 6)),
        )
        assertEquals(150, BudgetRules.spentInMonth(txs, "food", YearMonth.of(2026, 12), zone))
    }

    // ---- цели ----

    @Test fun goalContributionRules() {
        assertEquals(FinanceError.INVALID_AMOUNT, GoalRules.validateContribution(0, 0, 100, false))
        assertEquals(FinanceError.INSUFFICIENT_FUNDS, GoalRules.validateContribution(101, 0, 100, false))
        assertNull(GoalRules.validateContribution(100, 0, 100, false))
        assertEquals(FinanceError.ACCOUNT_ARCHIVED, GoalRules.validateContribution(10, 0, 100, true))
        assertEquals(FinanceError.INSUFFICIENT_GOAL_FUNDS, GoalRules.validateContribution(-60, 50, 0, false))
        assertNull(GoalRules.validateContribution(-50, 50, 0, false))
    }

    @Test fun goalProgress() {
        assertEquals(25, GoalRules.percent(250, 1000))
        assertEquals(150, GoalRules.percent(1500, 1000))
        assertEquals(0, GoalRules.percent(10, 0))
        assertEquals(true, GoalRules.isReached(1000, 1000))
        assertEquals(false, GoalRules.isReached(999, 1000))
    }

    @Test fun goalContributionReducesAccountBalance() {
        val before = BalanceCalculator.fromSums(1000, 0, 0, 0, 0, 0)
        val after = BalanceCalculator.fromSums(1000, 0, 0, 0, 0, 0, goalContributions = 300)
        assertEquals(700, after)
        assertEquals(300, before - after)
        // возврат из цели (отрицательный взнос) возвращает деньги на счёт
        assertEquals(900, BalanceCalculator.fromSums(1000, 0, 0, 0, 0, 0, goalContributions = 100))
    }

    // ---- аналитика ----

    private val txs = listOf(
        tx(TxType.INCOME, 100_000, "salary", 1, ms(2026, 11, 1)),
        tx(TxType.EXPENSE, 30_000, "food", 1, ms(2026, 11, 10)),
        tx(TxType.EXPENSE, 20_000, "fun", 2, ms(2026, 12, 3)),
        tx(TxType.EXPENSE, 50_000, "food", 2, ms(2026, 12, 15)),
        tx(TxType.INCOME, 10_000, "gift", 2, ms(2026, 12, 20)),
    )
    private val adjustments = listOf(
        BalanceAdjustmentEntity(1, 1, 0, 500, 500, null, ms(2026, 12, 10)),
        BalanceAdjustmentEntity(2, 2, 500, 200, -300, "x", ms(2026, 11, 10)),
    )

    @Test fun totalsForPeriodAndAdjustmentsSeparate() {
        val (from, to) = AnalyticsPeriod.THIS_MONTH.range(LocalDate.of(2026, 12, 19), zone)
        val r = Analytics.compute(txs, adjustments, null, from, to, zone)
        assertEquals(10_000, r.incomeMinor)
        assertEquals(70_000, r.expenseMinor)
        assertEquals(-60_000, r.differenceMinor)
        assertEquals(500, r.adjustmentsMinor) // корректировка ноября сюда не попала
        assertEquals("food", r.expenseByCategory.first().categoryKey)
        assertEquals(50_000, r.largest.first().amountMinor)
    }

    @Test fun accountFilter() {
        val r = Analytics.compute(txs, adjustments, 2, null, null, zone)
        assertEquals(70_000, r.expenseMinor)
        assertEquals(10_000, r.incomeMinor)
        assertEquals(-300, r.adjustmentsMinor)
        assertEquals(listOf(2L), r.byAccount.map { it.accountId })
    }

    @Test fun monthlySeriesIsContinuous() {
        val series = Analytics.monthly(
            listOf(tx(TxType.EXPENSE, 1, "food", 1, ms(2026, 9, 1)), tx(TxType.EXPENSE, 2, "food", 1, ms(2026, 12, 1))), zone,
        )
        assertEquals(listOf(9, 10, 11, 12), series.map { it.month.monthValue })
        assertEquals(0, series[1].expenseMinor)
    }

    @Test fun previousRangeAndChange() {
        val today = LocalDate.of(2026, 12, 19)
        assertEquals(AnalyticsPeriod.LAST_MONTH.range(today, zone), AnalyticsPeriod.THIS_MONTH.previousRange(today, zone)!!.let { it.first to it.second })
        assertNull(AnalyticsPeriod.ALL.previousRange(today, zone))
        assertEquals(40, Analytics.changePercent(140, 100))
        assertEquals(-50, Analytics.changePercent(50, 100))
        assertNull(Analytics.changePercent(5, 0))
    }
}
