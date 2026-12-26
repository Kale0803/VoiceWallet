package com.example.voicewallet.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

/** Месячный лимит расходов по категории. Действует каждый месяц; потраченное считается по операциям. */
@Entity(tableName = "budgets")
data class BudgetEntity(
    @PrimaryKey val categoryId: String,
    val limitMinor: Long,
    val createdAt: Long,
)

@Entity(tableName = "goals")
data class GoalEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetMinor: Long,
    val createdAt: Long,
    /** Когда цель удалена; null — цель действует. Строка остаётся, чтобы не потерять историю движения денег. */
    val deletedAt: Long? = null,
)

/**
 * Перевод денег со счёта в цель (amountMinor > 0) или обратно (< 0).
 * Баланс счёта уменьшается на эту сумму, но это не расход и не доход.
 */
@Entity(
    tableName = "goal_contributions",
    foreignKeys = [
        ForeignKey(
            entity = GoalEntity::class,
            parentColumns = ["id"],
            childColumns = ["goalId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("goalId"), Index("accountId")],
)
data class GoalContributionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val goalId: Long,
    val accountId: Long,
    val amountMinor: Long,
    val timestamp: Long,
)

/** Цель вместе с накопленной суммой. */
data class GoalProgress(val goal: GoalEntity, val savedMinor: Long)
