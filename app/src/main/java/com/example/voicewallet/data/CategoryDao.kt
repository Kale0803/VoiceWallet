package com.example.voicewallet.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface CategoryDao {
    @Query("SELECT * FROM categories ORDER BY type, sortOrder, id")
    fun observeAll(): Flow<List<CategoryEntity>>

    @Query("SELECT * FROM categories WHERE id = :id")
    suspend fun getById(id: String): CategoryEntity?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM categories WHERE type = :type")
    suspend fun maxSortOrder(type: TxType): Int

    @Insert
    suspend fun insert(category: CategoryEntity)

    @Update
    suspend fun update(category: CategoryEntity)

    @Query("SELECT * FROM categories ORDER BY type, sortOrder, id")
    suspend fun all(): List<CategoryEntity>

    @Query("SELECT COUNT(*) FROM transactions WHERE categoryKey = :id")
    suspend fun operationCount(id: String): Int

    @Query("UPDATE transactions SET categoryKey = :toId WHERE categoryKey = :fromId")
    suspend fun moveOperations(fromId: String, toId: String)

    @Query("UPDATE recurring SET categoryKey = :toId WHERE categoryKey = :fromId")
    suspend fun moveSchedules(fromId: String, toId: String)

    @Query("DELETE FROM budgets WHERE categoryId = :id")
    suspend fun deleteBudget(id: String)

    @Query("DELETE FROM categories WHERE id = :id")
    suspend fun delete(id: String)
}
