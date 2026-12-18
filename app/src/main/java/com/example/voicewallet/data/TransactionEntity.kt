package com.example.voicewallet.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "transactions",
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
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TxType,
    /** Сумма в минорных единицах (1/100), чтобы не терять точность на Double. */
    val amountMinor: Long,
    val categoryKey: String,
    val note: String,
    /** Unix time в миллисекундах. */
    val timestamp: Long,
    val accountId: Long,
    val source: TxSource = TxSource.MANUAL,
) {
    val category: Category get() = Category.fromKey(categoryKey)
}
