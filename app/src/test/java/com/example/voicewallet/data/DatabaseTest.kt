package com.example.voicewallet.data

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.OpResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Проверки на настоящей Room/SQLite (Robolectric, без эмулятора): баланс, переводы, цели,
 * сохранность данных после перезапуска и миграции со старой версии БД.
 * Room сам сверяет итоговую схему с сущностями, поэтому это проверка миграционного SQL.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DatabaseTest {
    private lateinit var context: Context
    private var db: AppDatabase? = null

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(FILE)
    }

    @After fun tearDown() {
        db?.close()
        context.deleteDatabase(FILE)
    }

    private fun openMemory(): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(AppDatabase.SEED_ON_CREATE)
            .build().also { db = it }

    private fun openFile(): AppDatabase =
        Room.databaseBuilder(context, AppDatabase::class.java, FILE)
            .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6)
            .addCallback(AppDatabase.SEED_ON_CREATE)
            .allowMainThreadQueries()
            .build().also { db = it }

    private fun tx(type: TxType, amount: Long, account: Long, id: Long = 0, cat: String = "food") =
        TransactionEntity(id, type, amount, cat, "n", 1_000L + id, account)

    private suspend fun balances(d: AppDatabase) =
        AccountRepository(d).observeBalances().first().associate { it.account.id to it.balanceMinor }

    private suspend fun total(d: AppDatabase) = balances(d).values.sum()

    @Test fun freshInstallHasFourAccountsAndCategories() = runBlocking {
        val d = openMemory()
        assertEquals(listOf(1L, 2L, 3L, 4L), balances(d).keys.sorted())
        assertEquals(13, d.categoryDao().observeAll().first().size)
    }

    @Test fun newAccountHasInitialBalanceAndCountsInTotal() = runBlocking {
        val d = openMemory()
        val accounts = AccountRepository(d)
        val before = total(d)
        val id = (accounts.createAccount("  Элсом  ", AccountType.WALLET, 12_300) as OpResult.Ok).value
        assertEquals(12_300L, balances(d)[id])
        assertEquals(before + 12_300, total(d))
        assertEquals("Элсом", d.accountDao().getById(id)!!.customName) // пробелы по краям убраны
        assertEquals(OpResult.Err(FinanceError.BLANK_NAME), accounts.createAccount("   ", AccountType.OTHER, 0))
        accounts.setArchived(id, true) // архив: история остаётся, счёт не доступен для операций
        assertEquals(OpResult.Err(FinanceError.ACCOUNT_ARCHIVED), accounts.transfer(id, 1, 100))
    }

    @Test fun incomeExpenseEditDeleteRecalculate() = runBlocking {
        val d = openMemory()
        val repo = TransactionRepository(d.transactionDao())
        repo.save(tx(TxType.INCOME, 10_000, 1))
        repo.save(tx(TxType.EXPENSE, 2_500, 1))
        assertEquals(7_500L, balances(d)[1])
        val expense = d.transactionDao().observeAll().first().first { it.type == TxType.EXPENSE }
        repo.save(expense.copy(amountMinor = 4_000)) // правка пересчитывает баланс
        assertEquals(6_000L, balances(d)[1])
        repo.delete(expense)
        assertEquals(10_000L, balances(d)[1])
    }

    @Test fun transferKeepsTotalAndAdjustmentChangesItByDelta() = runBlocking {
        val d = openMemory()
        val accounts = AccountRepository(d)
        TransactionRepository(d.transactionDao()).save(tx(TxType.INCOME, 50_000, 1))
        val before = total(d)

        assertTrue(accounts.transfer(1, 4, 20_000) is OpResult.Ok)
        assertEquals(30_000L, balances(d)[1])
        assertEquals(20_000L, balances(d)[4])
        assertEquals(before, total(d)) // перевод не меняет общий баланс

        accounts.adjustBalance(4, 18_500, "сверка с банком")
        assertEquals(18_500L, balances(d)[4])
        assertEquals(before - 1_500, total(d)) // корректировка меняет общий баланс на разницу
        val adj = d.ledgerDao().observeAdjustments().first().single()
        assertEquals(20_000L, adj.oldBalanceMinor)
        assertEquals(-1_500L, adj.deltaMinor)
    }

    @Test fun invalidTransfersAreRejectedAndNothingChanges() = runBlocking {
        val d = openMemory()
        val accounts = AccountRepository(d)
        TransactionRepository(d.transactionDao()).save(tx(TxType.INCOME, 1_000, 1))
        assertEquals(OpResult.Err(FinanceError.SAME_ACCOUNT), accounts.transfer(1, 1, 100))
        assertEquals(OpResult.Err(FinanceError.INVALID_AMOUNT), accounts.transfer(1, 2, 0))
        accounts.setArchived(2, true)
        assertEquals(OpResult.Err(FinanceError.ACCOUNT_ARCHIVED), accounts.transfer(1, 2, 100))
        assertEquals(0, d.ledgerDao().observeTransfers().first().size)
        assertEquals(1_000L, total(d))
    }

    @Test fun goalContributionMovesMoneyOutOfAccountAndBack() = runBlocking {
        val d = openMemory()
        val accounts = AccountRepository(d)
        val goals = GoalRepository(d, accounts)
        TransactionRepository(d.transactionDao()).save(tx(TxType.INCOME, 10_000, 1))
        val goalId = (goals.create("Телефон", 50_000) as OpResult.Ok).value

        assertEquals(OpResult.Err(FinanceError.INSUFFICIENT_FUNDS), goals.contribute(goalId, 1, 10_001))
        assertTrue(goals.contribute(goalId, 1, 4_000) is OpResult.Ok)
        assertEquals(6_000L, balances(d)[1])
        assertEquals(4_000L, goals.observeProgress().first().single().savedMinor)

        assertEquals(OpResult.Err(FinanceError.INSUFFICIENT_GOAL_FUNDS), goals.contribute(goalId, 1, -4_001))
        assertTrue(goals.contribute(goalId, 1, -1_000) is OpResult.Ok)
        assertEquals(7_000L, balances(d)[1])
    }

    @Test fun deletingGoalEitherReturnsMoneyOrKeepsBalances() = runBlocking {
        val d = openMemory()
        val accounts = AccountRepository(d)
        val goals = GoalRepository(d, accounts)
        TransactionRepository(d.transactionDao()).save(tx(TxType.INCOME, 10_000, 1))
        val returned = (goals.create("Вернуть", 50_000) as OpResult.Ok).value
        val kept = (goals.create("Оставить", 50_000) as OpResult.Ok).value
        val empty = (goals.create("Пустая", 50_000) as OpResult.Ok).value
        goals.contribute(returned, 1, 3_000)
        goals.contribute(kept, 1, 2_000)

        accounts.setArchived(3, true)
        assertEquals(OpResult.Err(FinanceError.ACCOUNT_ARCHIVED), goals.delete(returned, 3))
        assertEquals("при отказе цель на месте", 3, goals.observeProgress().first().size)

        assertEquals(OpResult.Ok(Unit), goals.delete(returned, 2)) // вернуть на другой счёт
        assertEquals(5_000L, balances(d)[1])
        assertEquals(3_000L, balances(d)[2])
        assertEquals(OpResult.Ok(Unit), goals.delete(kept, null))
        assertEquals(5_000L, balances(d)[1]) // балансы не менялись
        assertEquals(OpResult.Ok(Unit), goals.delete(empty, 1))
        assertEquals(5_000L, balances(d)[1])

        assertTrue(goals.observeProgress().first().isEmpty())
        assertEquals(OpResult.Err(FinanceError.GOAL_NOT_FOUND), goals.delete(returned, 2)) // повтор не удваивает возврат
        assertEquals(OpResult.Err(FinanceError.GOAL_NOT_FOUND), goals.contribute(kept, 1, 100))
        assertEquals(3_000L, balances(d)[2])
        assertEquals("история взносов сохранена", 3, d.goalDao().observeContributions().first().size)
    }

    @Test fun reorderingAccountsPersistsAndKeepsTheDefaultAccount() = runBlocking {
        var d = openFile()
        var accounts = AccountRepository(d)
        accounts.setArchived(4, true)
        accounts.reorder(listOf(3, 1, 2, 999))
        d.close()
        d = openFile()
        accounts = AccountRepository(d)
        assertEquals(listOf(3L, 1L, 2L, 4L), accounts.observeAccounts().first().map { it.id })
        assertEquals(1L, accounts.defaultAccountId()) // наличные, где бы ни стояла карточка
    }

    @Test fun migrationFromVersion4KeepsGoals() = runBlocking {
        createVersion1Database()
        // Доводим файл до формата 4 теми же шагами, что и прошлые релизы, и добавляем цель с деньгами.
        val helper = object : SQLiteOpenHelper(context, FILE, null, 4) {
            override fun onCreate(db: SQLiteDatabase) = Unit
            override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) {
                (MigrationSql.migrate1to2(1L) + MigrationSql.migrate2to3() + MigrationSql.migrate3to4()).forEach(db::execSQL)
                db.execSQL("INSERT INTO goals(id,name,targetMinor,createdAt) VALUES (1,'Отпуск',9000,5)")
                db.execSQL("INSERT INTO goal_contributions(goalId,accountId,amountMinor,timestamp) VALUES (1,1,500,6)")
            }
        }
        helper.writableDatabase.close()
        helper.close()

        val d = openFile()
        val goal = GoalRepository(d, AccountRepository(d)).observeProgress().first().single()
        assertEquals("Отпуск", goal.goal.name)
        assertEquals(500L, goal.savedMinor)
        assertEquals(null, goal.goal.deletedAt)
    }

    @Test fun dataSurvivesRestart() = runBlocking {
        var d = openFile()
        TransactionRepository(d.transactionDao()).save(tx(TxType.INCOME, 7_700, 3))
        AccountRepository(d).transfer(3, 2, 700)
        d.close()

        d = openFile()
        assertEquals(7_000L, balances(d)[3])
        assertEquals(700L, balances(d)[2])
    }

    @Test fun migrationFromVersion1KeepsEveryTransaction() = runBlocking {
        createVersion1Database()
        val d = openFile() // Room проверяет итоговую схему после всех миграций
        val rows = d.transactionDao().observeAll().first()
        assertEquals(3, rows.size)
        assertTrue(rows.all { it.accountId == 1L && it.source == TxSource.MANUAL })
        assertEquals(setOf(1L, 2L, 3L), rows.map { it.id }.toSet())
        assertEquals(10_000L - 2_500 - 700, balances(d)[1]) // как раньше: доходы − расходы
        assertEquals(13, d.categoryDao().observeAll().first().size)
        // новые таблицы работают после миграции
        assertTrue(AccountRepository(d).transfer(1, 2, 100) is OpResult.Ok)
        assertTrue(d.goalDao().observeGoals().first().isEmpty())
    }

    /** Создаёт файл БД в формате версии 1 (одна таблица transactions) с тремя операциями. */
    private fun createVersion1Database() {
        val helper = object : SQLiteOpenHelper(context, FILE, null, 1) {
            override fun onCreate(db: SQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `transactions` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
                        "`type` TEXT NOT NULL, `amountMinor` INTEGER NOT NULL, `categoryKey` TEXT NOT NULL, " +
                        "`note` TEXT NOT NULL, `timestamp` INTEGER NOT NULL)"
                )
                db.execSQL("INSERT INTO transactions VALUES (1,'INCOME',10000,'salary','зарплата',1000)")
                db.execSQL("INSERT INTO transactions VALUES (2,'EXPENSE',2500,'food','продукты',2000)")
                db.execSQL("INSERT INTO transactions VALUES (3,'EXPENSE',700,'transport','такси',3000)")
            }
            override fun onUpgrade(db: SQLiteDatabase, o: Int, n: Int) = Unit
        }
        helper.writableDatabase.close()
        helper.close()
    }

    @Test fun deletingAccountRemovesItsDataAndKeepsOtherBalances() = runBlocking {
        val d = openMemory()
        val accounts = AccountRepository(d)
        val goals = GoalRepository(d, accounts)
        d.transactionDao().insert(tx(TxType.INCOME, 100_000, 1))
        d.transactionDao().insert(tx(TxType.EXPENSE, 3_000, 4))
        d.transactionDao().insert(tx(TxType.INCOME, 50_000, 4))
        accounts.transfer(1, 4, 20_000)
        accounts.transfer(4, 2, 5_000)
        accounts.adjustBalance(4, 90_000, null)
        val goal = (goals.create("g", 100_000) as OpResult.Ok).value
        goals.contribute(goal, 4, 10_000)
        val before = balances(d)

        val usage = accounts.usage(4)
        assertEquals(2, usage.transactions)
        assertEquals(2, usage.transfers)
        assertEquals(1, usage.goalContributions)
        assertTrue(usage.canDelete)

        assertEquals(OpResult.Ok(Unit), accounts.deleteAccount(4, "deleted"))

        assertEquals(before - 4L, balances(d))
        assertEquals(null, d.accountDao().getById(4))
        assertEquals(10_000L, d.goalDao().sumSaved(goal))
        assertEquals(1, d.transactionDao().observeAll().first().size)
        assertTrue(d.ledgerDao().observeTransfers().first().isEmpty())
        // Копия после удаления проходит проверку: «битых» ссылок не осталось.
        val data = BackupRepository(d).snapshot()
        assertTrue(BackupCodec.decode(BackupCodec.encode(data, 1, 6)) is BackupDecode.Ok)
    }

    @Test fun lastActiveAccountCannotBeDeleted() = runBlocking {
        val d = openMemory()
        val accounts = AccountRepository(d)
        assertEquals(OpResult.Ok(Unit), accounts.deleteAccount(1, "x")) // счёт по умолчанию
        assertEquals(2L, accounts.defaultAccountId())
        accounts.setArchived(2, true)
        accounts.setArchived(3, true)
        assertEquals(OpResult.Err(FinanceError.LAST_ACCOUNT), accounts.deleteAccount(4, "x"))
        assertEquals(OpResult.Ok(Unit), accounts.deleteAccount(2, "x")) // архивный удалить можно
        assertEquals(4L, accounts.defaultAccountId())
    }

    private companion object {
        const val FILE = "voicewallet-test.db"
    }
}
