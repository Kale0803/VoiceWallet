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
        CategoryEntity::class,
        BudgetEntity::class,
        GoalEntity::class,
        GoalContributionEntity::class,
        RecurringEntity::class,
        OccurrenceEntity::class,
    ],
    version = 6,
    exportSchema = true,
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun transactionDao(): TransactionDao
    abstract fun accountDao(): AccountDao
    abstract fun ledgerDao(): LedgerDao
    abstract fun categoryDao(): CategoryDao
    abstract fun budgetDao(): BudgetDao
    abstract fun goalDao(): GoalDao
    abstract fun recurringDao(): RecurringDao
    abstract fun backupDao(): BackupDao

    companion object {
        /** Версия 1 -> 2: счета, переводы, корректировки. Старые операции уходят на счёт «Наличные». */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MigrationSql.migrate1to2(System.currentTimeMillis()).forEach(db::execSQL)
            }
        }

        /** Версия 2 -> 3: редактируемые категории. Старые операции остаются как есть. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MigrationSql.migrate2to3().forEach(db::execSQL)
            }
        }

        /** Версия 3 -> 4: бюджеты и цели. */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MigrationSql.migrate3to4().forEach(db::execSQL)
            }
        }

        /** Версия 4 -> 5: удаление целей. */
        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MigrationSql.migrate4to5().forEach(db::execSQL)
            }
        }

        /** Версия 5 -> 6: регулярные платежи. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                MigrationSql.migrate5to6().forEach(db::execSQL)
            }
        }

        /** Для новой установки: стартовые счета (Наличные, Simbank, Optima Bank, MBank) и встроенные категории. */
        val SEED_ON_CREATE = object : Callback() {
            override fun onCreate(db: SupportSQLiteDatabase) {
                MigrationSql.seedForFreshInstall(System.currentTimeMillis()).forEach(db::execSQL)
            }
        }
    }
}
