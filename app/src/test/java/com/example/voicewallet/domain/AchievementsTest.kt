package com.example.voicewallet.domain

import com.example.voicewallet.data.BudgetEntity
import com.example.voicewallet.data.Category
import com.example.voicewallet.data.GoalEntity
import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.SecretRoomStore
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxSource
import com.example.voicewallet.data.TxType
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AchievementsTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 27)

    private fun ts(date: LocalDate): Long = date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli()

    private fun tx(
        id: Long,
        date: LocalDate,
        type: TxType = TxType.EXPENSE,
        amount: Long = 100_00,
        category: String = Category.FOOD.key,
        source: TxSource = TxSource.MANUAL,
    ) = TransactionEntity(id, type, amount, category, "", ts(date), 1L, source)

    private fun input(txs: List<TransactionEntity> = emptyList()) = AchievementInput(txs, today = today, zone = zone)

    private fun unlocked(input: AchievementInput): Set<String> =
        AchievementRules.evaluate(input, emptyMap()).filter { it.isUnlocked }.map { it.def.id }.toSet()

    private fun recurring(id: Long, enabled: Boolean = true) = RecurringEntity(
        id, TxType.EXPENSE, 50_00, Category.BILLS.key, "Bill $id", 1L, RepeatPeriod.MONTHLY,
        today.toEpochDay(), today.toEpochDay(), enabled, ts(today),
    )

    @Test
    fun catalogHas24UniqueAchievements() {
        assertEquals(24, AchievementCatalog.ALL.map { it.id }.toSet().size)
        assertEquals(24, AchievementCatalog.ALL.size)
        assertEquals(AchievementCategory.entries.toSet(), AchievementCatalog.ALL.map { it.category }.toSet())
        assertEquals(SecretRoomStore.ACHIEVEMENT_ID, AchievementCatalog.SECRET_ROOM)
    }

    @Test
    fun emptyInputUnlocksNothing() = assertEquals(emptySet<String>(), unlocked(input()))

    /** Каждый из 24 триггеров достижим. */
    @Test
    fun everyAchievementIsReachable() {
        // Три прошлых месяца с доходом больше расходов, год записей подряд и 1000 операций.
        val daily = (0L..364L).map { tx(it + 1, today.minusDays(it)) }
        val incomes = (1L..3L).map { tx(1000 + it, today.minusMonths(it).withDayOfMonth(1), TxType.INCOME, 10_000_000) }
        val voice = (1L..650L).map { tx(2000 + it, today, source = TxSource.VOICE, amount = 1) }
        val all = unlocked(
            AchievementInput(
                transactions = daily + incomes + voice,
                adjustmentsCount = 1,
                goals = (1L..3L).map { GoalProgress(GoalEntity(it, "g$it", 100, 0), 100) },
                budgets = listOf(BudgetEntity(Category.FOOD.key, 1_000_000, ts(today.minusYears(1)))),
                recurring = (1L..5L).map { recurring(it) },
                weeklyReviewStreak = 4,
                reportDays = 5,
                csvExported = true,
                backupCreated = true,
                securityEnabled = true,
                secretRoomOpened = true,
                today = today,
                zone = zone,
            ),
        )
        assertEquals(AchievementCatalog.ALL.map { it.id }.toSet(), all)
    }

    @Test
    fun streakIgnoresDuplicatesGapsAndFutureDates() {
        val six = (0L..5L).flatMap { listOf(tx(it * 2 + 1, today.minusDays(it)), tx(it * 2 + 2, today.minusDays(it))) }
        assertTrue(AchievementCatalog.STREAK_7 !in unlocked(input(six + tx(50, today.minusDays(7)) + tx(51, today.plusDays(1)))))
        assertTrue(AchievementCatalog.STREAK_7 in unlocked(input(six + tx(52, today.minusDays(6)))))
    }

    @Test
    fun mindfulNeedsDaysWithExpensesAndNoOther() {
        val start = today.withDayOfMonth(1)
        val good = (0L..5L).map { tx(it + 1, start.plusDays(it)) }
        // Доход без расходов и день с «Другим» седьмым не считаются.
        val bad = good + tx(20, start.plusDays(6), TxType.INCOME) +
            tx(21, start.plusDays(7)) + tx(22, start.plusDays(7), category = Category.OTHER_EXPENSE.key)
        assertTrue(AchievementCatalog.MINDFUL_7 !in unlocked(input(bad)))
        assertTrue(AchievementCatalog.MINDFUL_7 in unlocked(input(bad + tx(23, start.plusDays(8)))))
    }

    @Test
    fun cushionAndBudgetCountConsecutiveFinishedMonths() {
        val months = (1L..3L).map { today.minusMonths(it).withDayOfMonth(5) }
        val txs = months.flatMapIndexed { i, day ->
            listOf(tx(i * 2L + 1, day, TxType.INCOME, 500_00), tx(i * 2L + 2, day, amount = 200_00))
        }
        val budget = BudgetEntity(Category.FOOD.key, 400_00, ts(months.last().withDayOfMonth(1)))
        assertEquals(3, AchievementRules.positiveNetStreakMonths(txs, today, zone))
        assertEquals(3, AchievementRules.budgetKeptStreakMonths(listOf(budget), txs, today, zone))
        // Перерасход в прошлом месяце обрывает серию.
        assertEquals(0, AchievementRules.budgetKeptStreakMonths(listOf(budget), txs + tx(90, months[0], amount = 300_00), today, zone))
        // Только доходы без расходов подушкой не считаются.
        assertEquals(0, AchievementRules.positiveNetStreakMonths(txs.filter { it.type == TxType.INCOME }, today, zone))
    }

    @Test
    fun deletedGoalsAndDisabledRecurringDoNotCount() {
        val result = unlocked(
            input().copy(
                goals = listOf(GoalProgress(GoalEntity(1, "g", 100, 0, deletedAt = 1), 100)),
                recurring = (1L..5L).map { recurring(it, enabled = it != 5L) },
            ),
        )
        assertEquals(setOf(AchievementCatalog.RECURRING_1), result)
    }

    @Test
    fun persistedUnlockStays() {
        val badge = AchievementRules.evaluate(input(), mapOf(AchievementCatalog.BACKUP_1 to 5L))
            .first { it.def.id == AchievementCatalog.BACKUP_1 }
        assertTrue(badge.isUnlocked)
        assertEquals(1, badge.shown)
    }

    @Test
    fun weeklyStreakAcrossYearBoundary() {
        val first = LocalDate.of(2026, 12, 28)
        val week = AchievementRules.weekStart(first)
        assertEquals(2, AchievementRules.nextWeeklyStreak(1, week, first.plusWeeks(1)))
        assertEquals(1, AchievementRules.nextWeeklyStreak(1, week, first.plusDays(6)))
        assertEquals(1, AchievementRules.nextWeeklyStreak(3, week, first.plusWeeks(2)))
        assertEquals(3, AchievementRules.currentWeeklyStreak(3, week, first.plusWeeks(1)))
        assertEquals(0, AchievementRules.currentWeeklyStreak(3, week, first.plusWeeks(2)))
    }
}
