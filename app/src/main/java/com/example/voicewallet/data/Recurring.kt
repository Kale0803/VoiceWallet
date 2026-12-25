package com.example.voicewallet.data

import androidx.room.Dao
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** Как часто повторяется платёж. ONCE — разовый ожидаемый доход или расход. */
enum class RepeatPeriod { ONCE, DAILY, WEEKLY, MONTHLY, YEARLY }

enum class OccurrenceStatus { PAID, SKIPPED }

/**
 * Расписание регулярной операции. Само по себе денег не меняет: операция появляется только
 * после подтверждения пользователем. Даты хранятся номером дня (LocalDate.toEpochDay).
 */
@Entity(
    tableName = "recurring",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["accountId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("accountId")],
)
data class RecurringEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TxType,
    val amountMinor: Long,
    val categoryKey: String,
    val title: String,
    val accountId: Long,
    val period: RepeatPeriod,
    /** От этой даты отсчитываются все следующие, поэтому «31-е число» не превращается в «28-е» после февраля. */
    val anchorDay: Long,
    /** Ближайшая дата, по которой ещё нет решения пользователя. */
    val nextDay: Long,
    val isEnabled: Boolean = true,
    val createdAt: Long,
)

/** Решение по одной дате расписания. Ключ (расписание, дата) не даёт записать платёж дважды. */
@Entity(
    tableName = "recurring_occurrences",
    primaryKeys = ["scheduleId", "dueDay"],
    foreignKeys = [
        ForeignKey(
            entity = RecurringEntity::class,
            parentColumns = ["id"],
            childColumns = ["scheduleId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
)
data class OccurrenceEntity(
    val scheduleId: Long,
    val dueDay: Long,
    val status: OccurrenceStatus,
    /** Созданная операция; null у пропущенной даты. */
    val transactionId: Long?,
    val resolvedAt: Long,
)

@Dao
interface RecurringDao {
    @Query("SELECT * FROM recurring ORDER BY isEnabled DESC, nextDay, id")
    fun observeAll(): Flow<List<RecurringEntity>>

    @Query("SELECT * FROM recurring_occurrences")
    fun observeOccurrences(): Flow<List<OccurrenceEntity>>

    @Query("SELECT * FROM recurring WHERE id = :id")
    suspend fun get(id: Long): RecurringEntity?

    @Insert
    suspend fun insert(item: RecurringEntity): Long

    @Update
    suspend fun update(item: RecurringEntity)

    @Query("DELETE FROM recurring WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("DELETE FROM recurring_occurrences WHERE scheduleId = :scheduleId")
    suspend fun deleteOccurrences(scheduleId: Long)

    /** REPLACE нужен только для даты, чью операцию пользователь удалил и записывает заново. */
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun putOccurrence(item: OccurrenceEntity)

    /**
     * Последняя дата с действующим решением: пропущенная или записанная, чья операция ещё есть.
     * Если операцию удалили, дату можно вернуть в расписание.
     */
    @Query(
        "SELECT MAX(dueDay) FROM recurring_occurrences WHERE scheduleId = :scheduleId AND " +
            "(status = 'SKIPPED' OR transactionId IN (SELECT id FROM transactions))"
    )
    suspend fun lastResolvedDay(scheduleId: Long): Long?

    @Query(
        "SELECT COUNT(*) FROM recurring_occurrences WHERE scheduleId = :scheduleId AND dueDay = :dueDay AND " +
            "(status = 'SKIPPED' OR transactionId IN (SELECT id FROM transactions))"
    )
    suspend fun resolvedCount(scheduleId: Long, dueDay: Long): Int

    /** Больше нуля, если за эту дату платёж записывали, а операцию потом удалили. */
    @Query(
        "SELECT COUNT(*) FROM recurring_occurrences WHERE scheduleId = :scheduleId AND dueDay = :dueDay AND " +
            "status = 'PAID' AND (transactionId IS NULL OR transactionId NOT IN (SELECT id FROM transactions))"
    )
    suspend fun deletedPaymentCount(scheduleId: Long, dueDay: Long): Int
}
