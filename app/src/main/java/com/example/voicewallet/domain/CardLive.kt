package com.example.voicewallet.domain

import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Как идёт месяц по доходам и расходам. */
enum class MonthPulse { NO_DATA, GOOD, BALANCED, OVERSPENT }

/** Данные, от которых меняются «живые» карточки. */
data class CardLive(
    /** Номер последней записанной операции: вырос — значит только что добавили новую. */
    val lastTxId: Long = 0,
    val lastTxIncome: Boolean = false,
    /** Сколько дней подряд есть записи (серия не прерывается, пока не пропущен целый день). */
    val streakDays: Int = 0,
    /** Расходы за последние 7 дней, новые первыми. */
    val weekExpenses: List<Long> = emptyList(),
    /** Самый заполненный бюджет в процентах; null — лимитов нет. */
    val budgetPercent: Int? = null,
    /** Хотя бы одна категория потратила больше своего лимита (даже на тыйын, когда процент ещё 100). */
    val budgetCategoryOver: Boolean = false,
    val budgetName: String = "",
    val goalsSaved: Long = 0,
    val goalsTarget: Long = 0,
    /** Все лимиты бюджета этого месяца и потраченное по ним: для авто-режима Noodle. */
    val budgetLimit: Long = 0,
    val budgetSpent: Long = 0,
) {
    val goalsPercent: Int get() = if (goalsTarget <= 0) 0 else (goalsSaved * 100 / goalsTarget).toInt()
}

/** Что говорит о бюджете маленький индикатор на карточке. */
enum class CardBudgetState { OK, CLOSE, CATEGORY_OVER, OVER }

/** [percent] — общий расход по лимитам этого месяца. */
data class CardBudget(val state: CardBudgetState, val percent: Int)

/** null — лимитов нет, и показывать нечего. */
fun CardLive.budget(): CardBudget? {
    if (budgetLimit <= 0) return null
    val total = BudgetRules.status(budgetSpent, budgetLimit)
    val state = when {
        budgetSpent > budgetLimit -> CardBudgetState.OVER
        // Общий лимит ещё держится, но одна из категорий уже вышла за свой.
        budgetCategoryOver || (budgetPercent ?: 0) > 100 -> CardBudgetState.CATEGORY_OVER
        total.level != BudgetLevel.OK -> CardBudgetState.CLOSE
        else -> CardBudgetState.OK
    }
    return CardBudget(state, total.percent)
}

object CardLiveRules {
    /** Насколько одна сумма должна превышать другую, чтобы месяц считался «в плюсе» или «перерасходом». */
    const val PULSE_THRESHOLD_PERCENT = 12

    /** Целочисленно, без деления: деньги хранятся в минорных единицах. */
    fun pulse(income: Long, expense: Long): MonthPulse = when {
        income == 0L && expense == 0L -> MonthPulse.NO_DATA
        income * 100 > expense * (100 + PULSE_THRESHOLD_PERCENT) -> MonthPulse.GOOD
        expense * 100 > income * (100 + PULSE_THRESHOLD_PERCENT) -> MonthPulse.OVERSPENT
        else -> MonthPulse.BALANCED
    }

    /** Какая доля дохода месяца ещё не потрачена, от 0 до 100. Без данных — половина. */
    fun leftPercent(income: Long, expense: Long): Int = when {
        income > 0 -> ((income - expense).coerceIn(0, income) * 100 / income).toInt()
        expense > 0 -> 0
        else -> 50
    }

    fun streak(days: Set<LocalDate>, today: LocalDate): Int {
        var day = if (today in days) today else today.minusDays(1)
        var count = 0
        while (day in days) {
            count++
            day = day.minusDays(1)
        }
        return count
    }

    fun build(
        txs: List<TransactionEntity>,
        goals: List<GoalProgress>,
        budgetPercent: Int?,
        budgetName: String,
        today: LocalDate,
        zone: ZoneId,
        budgetLimit: Long = 0,
        budgetSpent: Long = 0,
        budgetCategoryOver: Boolean = false,
    ): CardLive {
        fun day(tx: TransactionEntity) = Instant.ofEpochMilli(tx.timestamp).atZone(zone).toLocalDate()
        val last = txs.maxByOrNull { it.id }
        val weekStart = today.minusDays(6)
        val active = goals.filter { it.goal.deletedAt == null }
        return CardLive(
            lastTxId = last?.id ?: 0,
            lastTxIncome = last?.type == TxType.INCOME,
            streakDays = streak(txs.mapTo(HashSet(), ::day), today),
            weekExpenses = txs.filter { it.type == TxType.EXPENSE && day(it) in weekStart..today }
                .sortedByDescending { it.timestamp }
                .map { it.amountMinor },
            budgetPercent = budgetPercent,
            budgetName = budgetName,
            budgetCategoryOver = budgetCategoryOver,
            // Переполненная цель не должна «закрывать» собой остальные.
            goalsSaved = active.sumOf { it.savedMinor.coerceIn(0, it.goal.targetMinor) },
            goalsTarget = active.sumOf { it.goal.targetMinor },
            budgetLimit = budgetLimit,
            budgetSpent = budgetSpent,
        )
    }
}
