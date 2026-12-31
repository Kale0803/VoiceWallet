package com.example.voicewallet.domain

import com.example.voicewallet.data.GoalContributionEntity
import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Насколько израсходован лимит бюджета. Пороги предупреждений: 80%, 90%, 100%. */
enum class BudgetLevel { OK, WARN_80, WARN_90, OVER }

data class BudgetStatus(
    val limitMinor: Long,
    val spentMinor: Long,
    val level: BudgetLevel,
    /** Доля потраченного, в процентах, целая часть (может быть больше 100). */
    val percent: Int,
    /** Остаток; отрицательный при перерасходе. */
    val leftMinor: Long,
) {
    /** Потрачено больше лимита. Ровно в лимит — это ещё не превышение. */
    val isOver: Boolean get() = leftMinor < 0
    val isExhausted: Boolean get() = limitMinor > 0 && leftMinor == 0L
}

/** Итог по всем бюджетам. Перерасход одной категории не уменьшает остаток других. */
data class BudgetSummary(
    val spentMinor: Long,
    val limitMinor: Long,
    val remainingMinor: Long,
    val overMinor: Long,
    val overCount: Int,
    val exhaustedCount: Int,
    /** От 80% лимита, но ещё не весь. */
    val nearCount: Int,
)

object BudgetRules {
    fun level(spentMinor: Long, limitMinor: Long): BudgetLevel {
        if (limitMinor <= 0) return BudgetLevel.OK
        // Целочисленно, без ошибок округления: spent*100 >= limit*N.
        return when {
            spentMinor * 100 >= limitMinor * 100 -> BudgetLevel.OVER
            spentMinor * 100 >= limitMinor * 90 -> BudgetLevel.WARN_90
            spentMinor * 100 >= limitMinor * 80 -> BudgetLevel.WARN_80
            else -> BudgetLevel.OK
        }
    }

    fun status(spentMinor: Long, limitMinor: Long): BudgetStatus = BudgetStatus(
        limitMinor = limitMinor,
        spentMinor = spentMinor,
        level = level(spentMinor, limitMinor),
        percent = if (limitMinor > 0) (spentMinor * 100 / limitMinor).toInt() else 0,
        leftMinor = limitMinor - spentMinor,
    )

    fun summary(items: List<BudgetStatus>): BudgetSummary = BudgetSummary(
        spentMinor = items.sumOf { it.spentMinor },
        limitMinor = items.sumOf { it.limitMinor },
        remainingMinor = items.sumOf { it.leftMinor.coerceAtLeast(0) },
        overMinor = items.sumOf { (-it.leftMinor).coerceAtLeast(0) },
        overCount = items.count { it.isOver },
        exhaustedCount = items.count { it.isExhausted },
        nearCount = items.count { it.level == BudgetLevel.WARN_80 || it.level == BudgetLevel.WARN_90 },
    )

    /** Дней до конца месяца, считая сегодня. */
    fun daysLeft(today: LocalDate): Int = today.lengthOfMonth() - today.dayOfMonth + 1

    /** Сколько в день можно тратить, чтобы уложиться в остаток. null — остатка нет. */
    fun perDayMinor(leftMinor: Long, today: LocalDate): Long? =
        if (leftMinor <= 0) null else leftMinor / daysLeft(today)

    /** Лимит должен быть положительным. */
    fun validateLimit(limitMinor: Long): FinanceError? =
        if (limitMinor <= 0) FinanceError.INVALID_AMOUNT else null

    /** Новый уровень, если операция его повысила (иначе null) — тогда показываем предупреждение. */
    fun crossed(before: BudgetLevel, after: BudgetLevel): BudgetLevel? =
        if (after.ordinal > before.ordinal) after else null

    /** Расходы по категории за календарный месяц. Переводы и корректировки сюда не попадают. */
    fun spentInMonth(
        txs: List<TransactionEntity>,
        categoryKey: String,
        month: YearMonth,
        zone: ZoneId,
    ): Long = txs.filter {
        it.type == TxType.EXPENSE && it.categoryKey == categoryKey &&
            YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) == month
    }.sumOf { it.amountMinor }
}

/** Движение по цели: только записанные пополнения и возвраты. */
data class GoalActivity(
    /** Пополнения минус возвраты за месяц. */
    val monthNetMinor: Long = 0,
    val lastTopUpAt: Long? = null,
)

/** Итог по действующим целям. */
data class GoalSummary(
    val savedMinor: Long,
    val targetMinor: Long,
    /** Деньги сверх одной цели не закрывают другую. */
    val percent: Int,
    val reached: Int,
    val count: Int,
)

/** Правила финансовых целей. */
object GoalRules {
    fun percent(savedMinor: Long, targetMinor: Long): Int =
        if (targetMinor <= 0) 0 else (savedMinor * 100 / targetMinor).toInt().coerceAtLeast(0)

    fun isReached(savedMinor: Long, targetMinor: Long) = targetMinor > 0 && savedMinor >= targetMinor

    fun activity(contributions: List<GoalContributionEntity>, month: YearMonth, zone: ZoneId): Map<Long, GoalActivity> =
        contributions.groupBy { it.goalId }.mapValues { (_, list) ->
            GoalActivity(
                monthNetMinor = list.filter { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) == month }
                    .sumOf { it.amountMinor },
                lastTopUpAt = list.filter { it.amountMinor > 0 }.maxOfOrNull { it.timestamp },
            )
        }

    fun summary(goals: List<GoalProgress>): GoalSummary {
        val target = goals.sumOf { it.goal.targetMinor }
        val counted = goals.sumOf { it.savedMinor.coerceIn(0, it.goal.targetMinor.coerceAtLeast(0)) }
        return GoalSummary(
            savedMinor = goals.sumOf { it.savedMinor },
            targetMinor = target,
            percent = percent(counted, target),
            reached = goals.count { isReached(it.savedMinor, it.goal.targetMinor) },
            count = goals.size,
        )
    }

    /**
     * Проверка пополнения (amount > 0) или возврата из цели (amount < 0). null — допустимо.
     * Пополнить можно не больше, чем есть на счёте; вернуть не больше, чем накоплено.
     */
    fun validateContribution(
        amountMinor: Long,
        goalSavedMinor: Long,
        accountBalanceMinor: Long,
        accountArchived: Boolean,
    ): FinanceError? = when {
        amountMinor == 0L -> FinanceError.INVALID_AMOUNT
        accountArchived -> FinanceError.ACCOUNT_ARCHIVED
        amountMinor > 0 && amountMinor > accountBalanceMinor -> FinanceError.INSUFFICIENT_FUNDS
        amountMinor < 0 && -amountMinor > goalSavedMinor -> FinanceError.INSUFFICIENT_GOAL_FUNDS
        else -> null
    }
}
