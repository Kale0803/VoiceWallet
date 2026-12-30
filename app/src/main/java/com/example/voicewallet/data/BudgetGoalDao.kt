package com.example.voicewallet.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface BudgetDao {
    @Query("SELECT * FROM budgets")
    fun observeAll(): Flow<List<BudgetEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(budget: BudgetEntity)

    @Query("DELETE FROM budgets WHERE categoryId = :categoryId")
    suspend fun delete(categoryId: String)
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals WHERE deletedAt IS NULL ORDER BY createdAt, id")
    fun observeGoals(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goal_contributions ORDER BY timestamp DESC, id DESC")
    fun observeContributions(): Flow<List<GoalContributionEntity>>

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun getGoal(id: Long): GoalEntity?

    @Query("UPDATE goals SET targetMinor = :targetMinor WHERE id = :id AND deletedAt IS NULL")
    suspend fun setTarget(id: Long, targetMinor: Long)

    @Query("UPDATE goals SET deletedAt = :deletedAt WHERE id = :id")
    suspend fun markDeleted(id: Long, deletedAt: Long)

    @Insert
    suspend fun insertGoal(goal: GoalEntity): Long

    @Insert
    suspend fun insertContribution(c: GoalContributionEntity): Long

    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM goal_contributions WHERE goalId = :goalId")
    suspend fun sumSaved(goalId: Long): Long

    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM goal_contributions WHERE accountId = :accountId")
    suspend fun sumForAccount(accountId: Long): Long
}
