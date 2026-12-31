package com.example.voicewallet.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT * FROM accounts WHERE id = :id")
    suspend fun getById(id: Long): AccountEntity?

    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    suspend fun getAll(): List<AccountEntity>

    @Query("UPDATE accounts SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: Long, sortOrder: Int)

    // Счёт по умолчанию не зависит от порядка карточек: перетаскивание не должно менять, откуда списываются деньги.
    @Query("SELECT id FROM accounts WHERE isArchived = 0 ORDER BY CASE WHEN systemKey = 'cash' THEN 0 ELSE 1 END, id LIMIT 1")
    suspend fun firstActiveId(): Long?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM accounts")
    suspend fun maxSortOrder(): Int

    @Insert
    suspend fun insert(account: AccountEntity): Long

    @Update
    suspend fun update(account: AccountEntity)

    // ---- полное удаление счёта; вызывать только внутри одной транзакции (AccountRepository.deleteAccount) ----

    @Query("SELECT COUNT(*) FROM transactions WHERE accountId = :id")
    suspend fun countTransactions(id: Long): Int

    @Query("SELECT * FROM transfers WHERE fromAccountId = :id OR toAccountId = :id")
    suspend fun transfersOf(id: Long): List<TransferEntity>

    @Query("SELECT COUNT(*) FROM balance_adjustments WHERE accountId = :id")
    suspend fun countAdjustments(id: Long): Int

    @Query("SELECT COUNT(*) FROM goal_contributions WHERE accountId = :id")
    suspend fun countContributions(id: Long): Int

    @Query("SELECT COUNT(*) FROM recurring WHERE accountId = :id")
    suspend fun countRecurring(id: Long): Int

    @Query("DELETE FROM recurring_occurrences WHERE scheduleId IN (SELECT id FROM recurring WHERE accountId = :id)")
    suspend fun deleteOccurrences(id: Long)

    @Query("DELETE FROM recurring WHERE accountId = :id")
    suspend fun deleteRecurring(id: Long)

    @Query("UPDATE goal_contributions SET accountId = :toId WHERE accountId = :id")
    suspend fun moveContributions(id: Long, toId: Long)

    @Query("DELETE FROM transfers WHERE fromAccountId = :id OR toAccountId = :id")
    suspend fun deleteTransfers(id: Long)

    @Query("DELETE FROM balance_adjustments WHERE accountId = :id")
    suspend fun deleteAdjustments(id: Long)

    @Query("DELETE FROM transactions WHERE accountId = :id")
    suspend fun deleteTransactions(id: Long)

    @Query("DELETE FROM accounts WHERE id = :id")
    suspend fun delete(id: Long)
}
