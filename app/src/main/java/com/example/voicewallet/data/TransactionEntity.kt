package com.example.voicewallet.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transactions")
data class TransactionEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val type: TxType,
    /** Сумма в минорных единицах (1/100), чтобы не терять точность на Double. */
    val amountMinor: Long,
    val categoryKey: String,
    val note: String,
    /** Unix time в миллисекундах. */
    val timestamp: Long,
) {
    val category: Category get() = Category.fromKey(categoryKey)
}
