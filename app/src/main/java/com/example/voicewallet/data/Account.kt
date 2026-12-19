package com.example.voicewallet.data

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index
import androidx.room.PrimaryKey

enum class AccountType { CASH, BANK, WALLET, OTHER }

/** Как была добавлена операция. */
enum class TxSource { MANUAL, VOICE }

/**
 * Счёт: наличные, банк, электронный кошелёк и т. п.
 *
 * Название: если задан [customName] — показываем его, иначе берём локализованное
 * название по [systemKey] (встроенные счета). Так «Наличные» переводятся на язык
 * интерфейса, а переименованный пользователем счёт остаётся как есть.
 *
 * Баланс в таблице НЕ хранится: он считается из [initialBalanceMinor] и журнала операций.
 */
@Entity(tableName = "accounts")
data class AccountEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val systemKey: String? = null,
    val customName: String? = null,
    val type: AccountType,
    val currency: String = DEFAULT_CURRENCY,
    val initialBalanceMinor: Long = 0,
    val isArchived: Boolean = false,
    val sortOrder: Int = 0,
    val createdAt: Long,
) {
    companion object {
        const val DEFAULT_CURRENCY = "KGS"
    }
}

/** Перевод между собственными счетами. Одна строка = атомарная операция, доходом/расходом не считается. */
@Entity(
    tableName = "transfers",
    foreignKeys = [
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["fromAccountId"],
            onDelete = ForeignKey.RESTRICT,
        ),
        ForeignKey(
            entity = AccountEntity::class,
            parentColumns = ["id"],
            childColumns = ["toAccountId"],
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [Index("fromAccountId"), Index("toAccountId")],
)
data class TransferEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val fromAccountId: Long,
    val toAccountId: Long,
    val amountMinor: Long,
    val note: String,
    val timestamp: Long,
)

/** Ручная корректировка баланса. История операций при этом не меняется. */
@Entity(
    tableName = "balance_adjustments",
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
data class BalanceAdjustmentEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val oldBalanceMinor: Long,
    val newBalanceMinor: Long,
    val deltaMinor: Long,
    val reason: String?,
    val timestamp: Long,
)

/** Счёт вместе с вычисленным балансом. */
data class AccountBalance(val account: AccountEntity, val balanceMinor: Long)
