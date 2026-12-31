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

    private const val CREATE_CATEGORIES =
        "CREATE TABLE IF NOT EXISTS `categories` (" +
            "`id` TEXT NOT NULL, " +
            "`type` TEXT NOT NULL, " +
            "`customName` TEXT, " +
            "`iconKey` TEXT NOT NULL, " +
            "`colorArgb` INTEGER NOT NULL, " +
            "`isBuiltIn` INTEGER NOT NULL, " +
            "`isHidden` INTEGER NOT NULL, " +
            "`sortOrder` INTEGER NOT NULL, " +
            "PRIMARY KEY(`id`))"

    /** id, тип, иконка, цвет (ARGB). Порядок = порядок показа. Id равны ключам enum Category. */
    private val BUILT_IN_CATEGORIES = listOf(
        listOf("food", "EXPENSE", "restaurant", 0xFFF59E0BL),
        listOf("transport", "EXPENSE", "bus", 0xFF3B82F6L),
        listOf("home", "EXPENSE", "home", 0xFF8B5CF6L),
        listOf("health", "EXPENSE", "medical", 0xFFEF4444L),
        listOf("fun", "EXPENSE", "movie", 0xFFEC4899L),
        listOf("shopping", "EXPENSE", "shopping", 0xFF14B8A6L),
        listOf("bills", "EXPENSE", "receipt", 0xFF64748BL),
        listOf("education", "EXPENSE", "school", 0xFF6366F1L),
        listOf("other_expense", "EXPENSE", "more", 0xFF94A3B8L),
        listOf("salary", "INCOME", "payments", 0xFF10B981L),
        listOf("gift", "INCOME", "gift", 0xFFF472B6L),
        listOf("freelance", "INCOME", "laptop", 0xFF06B6D4L),
        listOf("other_income", "INCOME", "savings", 0xFF84CC16L),
    )

    fun defaultCategories(): List<String> {
        val perTypeOrder = HashMap<String, Int>()
        return BUILT_IN_CATEGORIES.map { c ->
            val type = c[1] as String
            val order = perTypeOrder.getOrDefault(type, 0)
            perTypeOrder[type] = order + 1
            "INSERT INTO `categories` (`id`, `type`, `customName`, `iconKey`, `colorArgb`, " +
                "`isBuiltIn`, `isHidden`, `sortOrder`) " +
                "VALUES ('${c[0]}', '$type', NULL, '${c[2]}', ${c[3]}, 1, 0, $order)"
        }
    }

    /** Версия 2 -> 3: таблица категорий со встроенными. Операции не затрагиваются (ссылаются по тому же ключу). */
    fun migrate2to3(): List<String> = listOf(CREATE_CATEGORIES) + defaultCategories()

    /** Версия 3 -> 4: бюджеты по категориям, цели и взносы в цели. Существующие данные не затрагиваются. */
    fun migrate3to4(): List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `budgets` (" +
            "`categoryId` TEXT NOT NULL, `limitMinor` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL, " +
            "PRIMARY KEY(`categoryId`))",
        "CREATE TABLE IF NOT EXISTS `goals` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `name` TEXT NOT NULL, " +
            "`targetMinor` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `goal_contributions` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `goalId` INTEGER NOT NULL, " +
            "`accountId` INTEGER NOT NULL, `amountMinor` INTEGER NOT NULL, `timestamp` INTEGER NOT NULL, " +
            "FOREIGN KEY(`goalId`) REFERENCES `goals`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT, " +
            "FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)",
        "CREATE INDEX IF NOT EXISTS `index_goal_contributions_goalId` ON `goal_contributions` (`goalId`)",
        "CREATE INDEX IF NOT EXISTS `index_goal_contributions_accountId` ON `goal_contributions` (`accountId`)",
    )

    /** 4 -> 5: пометка удалённой цели. */
    fun migrate4to5(): List<String> = listOf("ALTER TABLE `goals` ADD COLUMN `deletedAt` INTEGER")

    /** 5 -> 6: расписания регулярных платежей и решения по датам. Старые таблицы не меняются. */
    fun migrate5to6(): List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `recurring` (" +
            "`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `type` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, " +
            "`categoryKey` TEXT NOT NULL, `title` TEXT NOT NULL, `accountId` INTEGER NOT NULL, `period` TEXT NOT NULL, " +
            "`anchorDay` INTEGER NOT NULL, `nextDay` INTEGER NOT NULL, `isEnabled` INTEGER NOT NULL, " +
            "`createdAt` INTEGER NOT NULL, " +
            "FOREIGN KEY(`accountId`) REFERENCES `accounts`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)",
        "CREATE INDEX IF NOT EXISTS `index_recurring_accountId` ON `recurring` (`accountId`)",
        "CREATE TABLE IF NOT EXISTS `recurring_occurrences` (" +
            "`scheduleId` INTEGER NOT NULL, `dueDay` INTEGER NOT NULL, `status` TEXT NOT NULL, " +
            "`transactionId` INTEGER, `resolvedAt` INTEGER NOT NULL, " +
            "PRIMARY KEY(`scheduleId`, `dueDay`), " +
            "FOREIGN KEY(`scheduleId`) REFERENCES `recurring`(`id`) ON UPDATE NO ACTION ON DELETE RESTRICT)",
    )

    /** Для новой установки: таблицы создаёт Room, здесь только стартовые данные. */
    fun seedForFreshInstall(now: Long): List<String> = defaultAccounts(now) + defaultCategories()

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
