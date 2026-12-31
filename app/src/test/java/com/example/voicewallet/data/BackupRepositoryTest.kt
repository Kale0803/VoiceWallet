package com.example.voicewallet.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.domain.OpResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Настоящая Room/SQLite: снимок, полная замена данных, откат при ошибке. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BackupRepositoryTest {
    private lateinit var context: Context
    private var db: AppDatabase? = null

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
    }

    @After fun tearDown() {
        db?.close()
    }

    private fun open(): AppDatabase =
        Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(AppDatabase.SEED_ON_CREATE)
            .build().also { db = it }

    /** Заполняет базу всем, что умеет приложение: операции, перевод, корректировка, бюджет, цель со взносом. */
    private suspend fun fill(d: AppDatabase) {
        val accounts = AccountRepository(d)
        val tx = TransactionRepository(d.transactionDao())
        tx.save(TransactionEntity(0, TxType.INCOME, 5_000_000, "salary", "Зарплата, \"премия\"", 1_000, 1))
        tx.save(TransactionEntity(0, TxType.EXPENSE, 25_000, "food", "Кофе", 2_000, 1, TxSource.VOICE))
        assertTrue(accounts.transfer(1, 4, 100_000, "на карту") is OpResult.Ok)
        assertTrue(accounts.adjustBalance(4, 90_000, "сверка") is OpResult.Ok)
        BudgetRepository(d).setLimit("food", 3_000_000)
        val goals = GoalRepository(d, accounts)
        val goalId = (goals.create("Отпуск", 9_000_000) as OpResult.Ok).value
        assertTrue(goals.contribute(goalId, 1, 50_000) is OpResult.Ok)
    }

    private suspend fun balances(d: AppDatabase) =
        AccountRepository(d).observeBalances().first().associate { it.account.id to it.balanceMinor }

    @Test fun restoreReturnsExactlyTheSavedStateAndBalances() = runBlocking {
        val d = open()
        fill(d)
        val repo = BackupRepository(d)
        val saved = repo.snapshot()
        val savedBalances = balances(d)
        assertTrue(saved.transactions.size == 2 && saved.transfers.size == 1 && saved.contributions.size == 1)

        // файл «туда и обратно»: сначала кодек, потом база
        val decoded = BackupCodec.decode(BackupCodec.encode(saved, 1L, repo.dbVersion())) as BackupDecode.Ok
        assertEquals(saved, decoded.data)

        // портим данные после копии
        TransactionRepository(d.transactionDao()).save(TransactionEntity(0, TxType.EXPENSE, 999, "food", "лишнее", 3_000, 1))
        AccountRepository(d).createAccount("Лишний", AccountType.OTHER, 777)
        assertTrue(repo.snapshot() != saved)

        repo.restore(decoded.data)
        assertEquals(saved, repo.snapshot())
        assertEquals(savedBalances, balances(d))
    }

    @Test fun restoreIntoAnotherInstallKeepsIdsAndNewRowsContinueAfterThem() = runBlocking {
        val source = open()
        fill(source)
        val saved = BackupRepository(source).snapshot()
        source.close()

        val target = open() // чистая установка со стартовыми данными
        val repo = BackupRepository(target)
        repo.restore(saved)
        assertEquals(saved, repo.snapshot())

        TransactionRepository(target.transactionDao()).save(TransactionEntity(0, TxType.EXPENSE, 100, "food", "после", 9_000, 1))
        val newest = repo.snapshot().transactions.maxOf { it.id }
        assertTrue("new id must be after the restored ones", newest > saved.transactions.maxOf { it.id })
    }

    @Test fun failedRestoreRollsBackAndKeepsPreviousData() = runBlocking {
        val d = open()
        fill(d)
        val repo = BackupRepository(d)
        val before = repo.snapshot()
        val beforeBalances = balances(d)

        // два счёта с одним id: вставка падает уже после того, как всё старое удалено
        val broken = before.copy(accounts = before.accounts + before.accounts.first())
        try {
            repo.restore(broken)
            fail("restore of conflicting data must throw")
        } catch (e: Exception) {
            // ожидаемо
        }
        assertEquals(before, repo.snapshot())
        assertEquals(beforeBalances, balances(d))
    }
}
