package com.example.voicewallet.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

/** Переводы, корректировки и суммы для проверки баланса внутри транзакции БД. */
@Dao
interface LedgerDao {
    @Insert
    suspend fun insertTransfer(transfer: TransferEntity): Long

    @Insert
    suspend fun insertAdjustment(adjustment: BalanceAdjustmentEntity): Long

    @Query("SELECT * FROM transfers ORDER BY timestamp DESC, id DESC")
    fun observeTransfers(): Flow<List<TransferEntity>>

    @Query("SELECT * FROM balance_adjustments ORDER BY timestamp DESC, id DESC")
    fun observeAdjustments(): Flow<List<BalanceAdjustmentEntity>>

    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM transactions WHERE accountId = :id AND type = 'INCOME'")
    suspend fun sumIncome(id: Long): Long

    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM transactions WHERE accountId = :id AND type = 'EXPENSE'")
    suspend fun sumExpense(id: Long): Long

    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM transfers WHERE toAccountId = :id")
    suspend fun sumTransfersIn(id: Long): Long

    @Query("SELECT COALESCE(SUM(amountMinor), 0) FROM transfers WHERE fromAccountId = :id")
    suspend fun sumTransfersOut(id: Long): Long

    @Query("SELECT COALESCE(SUM(deltaMinor), 0) FROM balance_adjustments WHERE accountId = :id")
    suspend fun sumAdjustments(id: Long): Long
}
