package com.example.voicewallet.domain

import com.example.voicewallet.data.BudgetEntity
import com.example.voicewallet.data.GoalEntity
import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxSource
import com.example.voicewallet.data.TxType
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoodleRulesTest {
    private val zone: ZoneId = ZoneOffset.UTC
    private fun millis(date: String) = LocalDate.parse(date).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun tx(id: Long, source: TxSource = TxSource.MANUAL, amount: Long = 100, date: String = "2026-11-10") =
        TransactionEntity(id, TxType.EXPENSE, amount, "food", "", millis(date), 1, source)

    private fun reactions(before: Int?, now: List<TransactionEntity>) =
        NoodleRules.fromTransactions(before?.let { n -> (1L..n).toSet() }, now).map { it.reaction }

    @Test
    fun firstOperationAndVoice() {
        assertEquals(listOf(NoodleReaction.FIRST_TRANSACTION), reactions(0, listOf(tx(1))))
        assertEquals(listOf(NoodleReaction.VOICE), reactions(1, listOf(tx(1), tx(2, TxSource.VOICE))))
    }

    @Test
    fun loadingAndRestoreAreSilent() {
        assertEquals(emptyList<NoodleReaction>(), reactions(null, listOf(tx(1))))
        assertEquals(emptyList<NoodleReaction>(), reactions(0, (1L..10L).map { tx(it) }))
        assertEquals(emptyList<NoodleReaction>(), reactions(2, listOf(tx(1))))
    }

    @Test
    fun milestone() {
        assertEquals(listOf(NoodleReaction.MILESTONE), reactions(9, (1L..10L).map { tx(it) }))
        assertEquals(listOf("first", "milestone:10", "milestone:50"), NoodleRules.alreadyPassed(60))
    }

    @Test
    fun goalOnlyWhenItBecomesReached() {
        val goal = GoalEntity(1, "Отпуск", 1_000, 0)
        val done = listOf(GoalProgress(goal, 1_000))
        assertEquals(1, NoodleRules.fromGoals(mapOf(1L to false), done).size)
        assertEquals(0, NoodleRules.fromGoals(mapOf(1L to true), done).size)
        assertEquals(0, NoodleRules.fromGoals(null, done).size)
        assertEquals(0, NoodleRules.fromGoals(emptyMap(), done).size)
    }

    @Test
    fun budgetOfThePreviousMonth() {
        val budget = BudgetEntity("food", 500, millis("2026-11-01"))
        val today = LocalDate.parse("2026-12-03")
        assertEquals("budget:2026-11", NoodleRules.budgetKept(listOf(budget), listOf(tx(1, amount = 500)), today, zone)?.key)
        // Перерасход, отсутствие расходов и бюджет, заведённый в конце месяца, не считаются.
        assertNull(NoodleRules.budgetKept(listOf(budget), listOf(tx(1, amount = 501)), today, zone))
        assertNull(NoodleRules.budgetKept(listOf(budget), emptyList(), today, zone))
        val late = budget.copy(createdAt = millis("2026-11-28"))
        assertNull(NoodleRules.budgetKept(listOf(late), listOf(tx(1)), today, zone))
    }
}
