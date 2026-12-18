package com.example.voicewallet.data

import androidx.room.Database
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        TransactionEntity::class,
        AccountEntity::class,
        TransferEntity::class,
        BalanceAdjustmentEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun accountDao(): AccountDao
    abstract fun ledgerDao(): LedgerDao

    companion object {
        /** Версия 1 -> 2: счета, переводы, корректировки. Старые операции уходят на счёт «Наличные». */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MigrationSql.migrate1to2(System.currentTimeMillis()).forEach(db::execSQL)
            }
        }

        /** Для новой установки: создаёт стартовые счета (Наличные, Simbank, Optima Bank, MBank). */
        val SEED_ON_CREATE = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                MigrationSql.seedForFreshInstall(System.currentTimeMillis()).forEach(db::execSQL)
            }
        }
    }
}
