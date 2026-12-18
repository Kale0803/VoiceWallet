package com.example.voicewallet.data

/**
 * SQL для создания и миграции схемы. Вынесен в чистый Kotlin без зависимостей от Android,
 * чтобы его можно было прогнать на обычном SQLite вне эмулятора.
 *
 * Строки таблиц и индексов должны совпадать с тем, что Room ожидает по аннотациям сущностей
 * (имена колонок, NOT NULL, внешние ключи, `index_<таблица>_<колонка>`), иначе при запуске
 * Room выбросит "Migration didn't properly handle".
 */
object MigrationSql {

    /** Идентификатор встроенного счёта «Наличные» — туда попадают все операции из версии 1. */
    const val CASH_ACCOUNT_ID = 1L

    private const val CREATE_ACCOUNTS =
        "CREATE TABLE IF NOT EXISTS `accounts` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`systemKey` TEXT, " +
            "`customName` TEXT, " +
            "`type` TEXT NOT NULL, " +
            "`currency` TEXT NOT NULL, " +
            "`initialBalanceMinor` INTEGER NOT NULL, " +
            "`isArchived` INTEGER NOT NULL, " +
            "`sortOrder` INTEGER NOT NULL, " +
            "`createdAt` INTEGER NOT NULL)"

    private fun createTransactions(name: String) =
        "CREATE TABLE IF NOT EXISTS `$name` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`type` TEXT NOT NULL, " +
            "`amountMinor` INTEGER NOT NULL, " +
            "`categoryKey` TEXT NOT NULL, " +
            "`note` TEXT NOT NULL, " +
            "`timestamp` INTEGER NOT NULL, " +
            "`accountId` INTEGER NOT NULL, " +
            "`source` TEXT NOT NULL, " +
            "FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)"

    private const val CREATE_TRANSFERS =
        "CREATE TABLE IF NOT EXISTS `transfers` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`fromAccountId` INTEGER NOT NULL, " +
            "`toAccountId` INTEGER NOT NULL, " +
            "`amountMinor` INTEGER NOT NULL, " +
            "`note` TEXT NOT NULL, " +
            "`timestamp` INTEGER NOT NULL, " +
            "FOREIGN KEY(`fromAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
            "FOREIGN KEY(`toAccountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)"

    private const val CREATE_ADJUSTMENTS =
        "CREATE TABLE IF NOT EXISTS `balance_adjustments` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`accountId` INTEGER NOT NULL, " +
            "`oldBalanceMinor` INTEGER NOT NULL, " +
            "`newBalanceMinor` INTEGER NOT NULL, " +
            "`deltaMinor` INTEGER NOT NULL, " +
            "`reason` TEXT, " +
            "`timestamp` INTEGER NOT NULL, " +
            "FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)"

    private val INDEXES = listOf(
        "CREATE INDEX IF NOT EXISTS `index_transactions_accountId` ON `transactions` (`accountId`)",
        "CREATE INDEX IF NOT EXISTS `index_transfers_fromAccountId` ON `transfers` (`fromAccountId`)",
        "CREATE INDEX IF NOT EXISTS `index_transfers_toAccountId` ON `transfers` (`toAccountId`)",
        "CREATE INDEX IF NOT EXISTS `index_balance_adjustments_accountId` ON `balance_adjustments` (`accountId`)",
    )

    /** Встроенные счета. Id фиксированы: «Наличные» всегда 1. */
    fun defaultAccounts(now: Long): List<String> = listOf(
        Triple(1, "cash", "CASH"),
        Triple(2, "simbank", "BANK"),
        Triple(3, "optima", "BANK"),
        Triple(4, "mbank", "BANK"),
    ).mapIndexed { index, (id, key, type) ->
        "INSERT INTO `accounts` (`id`, `systemKey`, `customName`, `type`, `currency`, " +
            "`initialBalanceMinor`, `isArchived`, `sortOrder`, `createdAt`) " +
            "VALUES ($id, '$key', NULL, '$type', 'KGS', 0, 0, $index, $now)"
    }

    /** Схема для новой установки (Room создаёт таблицы сам; здесь — только стартовые данные). */
    fun seedForFreshInstall(now: Long): List<String> = defaultAccounts(now)

    /**
     * Версия 1 -> 2. Ничего не удаляет и не теряет:
     *  1. создаёт счета и привязывает ВСЕ старые операции к «Наличным» (id = 1);
     *  2. пересоздаёт `transactions` с новыми колонками, копируя каждую строку с прежним id;
     *  3. создаёт таблицы переводов и корректировок.
     * Общий баланс после миграции равен прежнему «доходы − расходы».
     */
    fun migrate1to2(now: Long): List<String> = buildList {
        add(CREATE_ACCOUNTS)
        addAll(defaultAccounts(now))
        add(createTransactions("transactions_new"))
        add(
            "INSERT INTO `transactions_new` " +
                "(`id`, `type`, `amountMinor`, `categoryKey`, `note`, `timestamp`, `accountId`, `source`) " +
                "SELECT `id`, `type`, `amountMinor`, `categoryKey`, `note`, `timestamp`, $CASH_ACCOUNT_ID, 'MANUAL' " +
                "FROM `transactions`"
        )
        add("DROP TABLE `transactions`")
        add("ALTER TABLE `transactions_new` RENAME TO `transactions`")
        add(CREATE_TRANSFERS)
        add(CREATE_ADJUSTMENTS)
        addAll(INDEXES)
    }
}
