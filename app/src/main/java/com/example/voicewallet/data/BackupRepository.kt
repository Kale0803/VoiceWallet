package com.example.voicewallet.data

import androidx.room.withTransaction

class BackupRepository(private val db: AppDatabase) {
    private val dao = db.backupDao()

    /** Версия схемы БД, для информации в файле копии. Вызывать не с главного потока. */
    fun dbVersion(): Int = db.openHelper.readableDatabase.version

    /** Все данные одним согласованным снимком (одна транзакция чтения). */
    suspend fun snapshot(): BackupData = db.withTransaction {
        BackupData(
            accounts = dao.accounts(),
            categories = dao.categories(),
            transactions = dao.transactions(),
            transfers = dao.transfers(),
            adjustments = dao.adjustments(),
            budgets = dao.budgets(),
            goals = dao.goals(),
            contributions = dao.contributions(),
            recurring = dao.recurring(),
            occurrences = dao.occurrences(),
        )
    }

    /**
     * Заменяет ВСЕ данные содержимым копии с теми же id. Всё в одной транзакции: если что-то не вставилось
     * (например, нарушен внешний ключ), откатывается целиком и прежние данные остаются как были.
     * Данные должны быть уже проверены [BackupCodec.decode].
     */
    suspend fun restore(data: BackupData) = db.withTransaction {
        dao.clearOccurrences()
        dao.clearRecurring()
        dao.clearContributions()
        dao.clearTransfers()
        dao.clearAdjustments()
        dao.clearTransactions()
        dao.clearBudgets()
        dao.clearGoals()
        dao.clearCategories()
        dao.clearAccounts()

        dao.insertAccounts(data.accounts)
        dao.insertCategories(data.categories)
        dao.insertGoals(data.goals)
        dao.insertBudgets(data.budgets)
        dao.insertTransactions(data.transactions)
        dao.insertTransfers(data.transfers)
        dao.insertAdjustments(data.adjustments)
        dao.insertContributions(data.contributions)
        dao.insertRecurring(data.recurring)
        dao.insertOccurrences(data.occurrences)
    }
}
