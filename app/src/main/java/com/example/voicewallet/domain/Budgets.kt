package com.example.voicewallet.domain

import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.Instant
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

/** Правила финансовых целей. */
object GoalRules {
    fun percent(savedMinor: Long, targetMinor: Long): Int =
        if (targetMinor <= 0) 0 else (savedMinor * 100 / targetMinor).toInt().coerceAtLeast(0)

    fun isReached(savedMinor: Long, targetMinor: Long) = targetMinor > 0 && savedMinor >= targetMinor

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
