package com.example.voicewallet.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query

/** Полная выгрузка и полная замена данных. Используется только внутри одной транзакции БД (см. [BackupRepository]). */
@Dao
interface BackupDao {
    @Query("SELECT * FROM accounts ORDER BY id") suspend fun accounts(): List<AccountEntity>
    @Query("SELECT * FROM categories ORDER BY id") suspend fun categories(): List<CategoryEntity>
    @Query("SELECT * FROM transactions ORDER BY id") suspend fun transactions(): List<TransactionEntity>
    @Query("SELECT * FROM transfers ORDER BY id") suspend fun transfers(): List<TransferEntity>
    @Query("SELECT * FROM balance_adjustments ORDER BY id") suspend fun adjustments(): List<BalanceAdjustmentEntity>
    @Query("SELECT * FROM budgets ORDER BY categoryId") suspend fun budgets(): List<BudgetEntity>
    @Query("SELECT * FROM goals ORDER BY id") suspend fun goals(): List<GoalEntity>
    @Query("SELECT * FROM goal_contributions ORDER BY id") suspend fun contributions(): List<GoalContributionEntity>

    @Query("SELECT * FROM recurring ORDER BY id") suspend fun recurring(): List<RecurringEntity>
    @Query("SELECT * FROM recurring_occurrences ORDER BY scheduleId, dueDay") suspend fun occurrences(): List<OccurrenceEntity>

    // Порядок удаления важен: у дочерних таблиц внешние ключи RESTRICT.
    @Query("DELETE FROM recurring_occurrences") suspend fun clearOccurrences()
    @Query("DELETE FROM recurring") suspend fun clearRecurring()
    @Query("DELETE FROM goal_contributions") suspend fun clearContributions()
    @Query("DELETE FROM transfers") suspend fun clearTransfers()
    @Query("DELETE FROM balance_adjustments") suspend fun clearAdjustments()
    @Query("DELETE FROM transactions") suspend fun clearTransactions()
    @Query("DELETE FROM budgets") suspend fun clearBudgets()
    @Query("DELETE FROM goals") suspend fun clearGoals()
    @Query("DELETE FROM categories") suspend fun clearCategories()
    @Query("DELETE FROM accounts") suspend fun clearAccounts()

    @Insert suspend fun insertAccounts(items: List<AccountEntity>)
    @Insert suspend fun insertCategories(items: List<CategoryEntity>)
    @Insert suspend fun insertTransactions(items: List<TransactionEntity>)
    @Insert suspend fun insertTransfers(items: List<TransferEntity>)
    @Insert suspend fun insertAdjustments(items: List<BalanceAdjustmentEntity>)
    @Insert suspend fun insertBudgets(items: List<BudgetEntity>)
    @Insert suspend fun insertGoals(items: List<GoalEntity>)
    @Insert suspend fun insertContributions(items: List<GoalContributionEntity>)
    @Insert suspend fun insertRecurring(items: List<RecurringEntity>)
    @Insert suspend fun insertOccurrences(items: List<OccurrenceEntity>)
}
