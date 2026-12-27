package com.example.voicewallet.domain

import com.example.voicewallet.data.BudgetEntity
import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxSource
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Состояния маскота Noodle. Новое состояние: добавить значение сюда, картинку в res/drawable-nodpi
 * и ветку в NoodleMood.art (без неё проект не соберётся).
 */
enum class NoodleMood { NEUTRAL, CALM, JOY, SUCCESS, THINKING, SURPRISE, SLEEP }

/** Поводы для реакции. Чем выше [priority], тем важнее: более важная реакция заменяет менее важную. */
enum class NoodleReaction(val mood: NoodleMood, val priority: Int) {
    VOICE(NoodleMood.CALM, 0),
    MILESTONE(NoodleMood.SURPRISE, 1),
    BUDGET_KEPT(NoodleMood.SUCCESS, 2),
    ACHIEVEMENT_UNLOCKED(NoodleMood.SUCCESS, 2),
    GOAL_REACHED(NoodleMood.SUCCESS, 3),
    FIRST_TRANSACTION(NoodleMood.JOY, 4),
}

/** [key] не даёт разовой реакции повториться; [name] — название цели, [count] — число операций. */
data class NoodleTrigger(
    val reaction: NoodleReaction,
    val key: String,
    val name: String = "",
    val count: Int = 0,
)

object NoodleRules {
    const val FIRST_KEY = "first"

    /** Достижения: круглое число записанных операций. */
    val MILESTONES = listOf(10, 50, 100, 500)

    fun milestoneKey(count: Int) = "milestone:$count"

    /** Ключи того, что у пользователя уже было до появления Noodle: задним числом не поздравляем. */
    fun alreadyPassed(count: Int): List<String> =
        if (count == 0) emptyList() else listOf(FIRST_KEY) + MILESTONES.filter { it <= count }.map(::milestoneKey)

    /**
     * Реагируем только на добавление ровно одной операции. Загрузка базы ([before] == null),
     * восстановление из копии и удаление ничего не вызывают.
     */
    fun fromTransactions(before: Set<Long>?, now: List<TransactionEntity>): List<NoodleTrigger> {
        if (before == null || now.size != before.size + 1) return emptyList()
        val added = now.filter { it.id !in before }.singleOrNull() ?: return emptyList()
        val count = now.size
        return buildList {
            if (count == 1) add(NoodleTrigger(NoodleReaction.FIRST_TRANSACTION, FIRST_KEY))
            if (count in MILESTONES) add(NoodleTrigger(NoodleReaction.MILESTONE, milestoneKey(count), count = count))
            if (added.source == TxSource.VOICE) add(NoodleTrigger(NoodleReaction.VOICE, "voice"))
        }
    }

    fun reached(goals: List<GoalProgress>): Map<Long, Boolean> =
        goals.associate { it.goal.id to GoalRules.isReached(it.savedMinor, it.goal.targetMinor) }

    /** Только переход «не достигнута» -> «достигнута», увиденный в этом запуске. */
    fun fromGoals(before: Map<Long, Boolean>?, now: List<GoalProgress>): List<NoodleTrigger> {
        if (before == null) return emptyList()
        return now.filter {
            it.goal.deletedAt == null && before[it.goal.id] == false &&
                GoalRules.isReached(it.savedMinor, it.goal.targetMinor)
        }.map { NoodleTrigger(NoodleReaction.GOAL_REACHED, "goal:${it.goal.id}", name = it.goal.name) }
    }

    /**
     * Прошлый месяц уложен во все бюджеты. Учитываются бюджеты, заведённые не позже 15-го числа того месяца,
     * и только если по ним были расходы. Истории лимитов нет, поэтому сравнение идёт с нынешними.
     */
    fun budgetKept(
        budgets: List<BudgetEntity>,
        txs: List<TransactionEntity>,
        today: LocalDate,
        zone: ZoneId,
    ): NoodleTrigger? {
        val month = YearMonth.from(today).minusMonths(1)
        val eligible = budgets.filter {
            Instant.ofEpochMilli(it.createdAt).atZone(zone).toLocalDate() <= month.atDay(15)
        }
        val spent = eligible.map { it to BudgetRules.spentInMonth(txs, it.categoryId, month, zone) }
        if (spent.sumOf { it.second } <= 0 || spent.any { (budget, sum) -> sum > budget.limitMinor }) return null
        return NoodleTrigger(NoodleReaction.BUDGET_KEPT, "budget:$month")
    }
}
