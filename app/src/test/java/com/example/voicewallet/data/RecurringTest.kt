package com.example.voicewallet.data

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.OpResult
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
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
import java.time.LocalDate
import java.time.ZoneOffset

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RecurringTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: RecurringRepository
    private val today = LocalDate.parse("2027-01-31")
    private val day = today.toEpochDay()

    @Before fun setUp() {
        db = Room.inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext<Context>(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .addCallback(AppDatabase.SEED_ON_CREATE)
            .build()
        repo = RecurringRepository(db)
    }

    @After fun tearDown() = db.close()

    private fun input(id: Long = 0, date: LocalDate = today, period: RepeatPeriod = RepeatPeriod.MONTHLY, amount: Long = 500) =
        RecurringInput(id, TxType.EXPENSE, amount, "bills", "Аренда", 1, period, date)

    private suspend fun create(i: RecurringInput = input()) = (repo.save(i) as OpResult.Ok).value
    private suspend fun schedule(id: Long) = db.recurringDao().get(id)!!
    private suspend fun txs() = db.transactionDao().observeAll().first()
    private suspend fun record(id: Long, due: Long = day, at: LocalDate = today) =
        repo.record(id, due, 500, 1, today = at, now = 5_000, zone = ZoneOffset.UTC)

    @Test fun savingCreatesNoOperations() = runBlocking {
        create()
        assertTrue(txs().isEmpty())
    }

    @Test fun repeatedConfirmCreatesOneOperation() = runBlocking {
        val id = create()
        val results = (1..5).map { async { record(id) } }.awaitAll()
        assertEquals(1, results.count { it is OpResult.Ok })
        assertEquals(1, txs().size)
        assertEquals(LocalDate.parse("2027-02-28").toEpochDay(), schedule(id).nextDay)
        assertEquals(OpResult.Err(FinanceError.NOT_DUE), record(id, schedule(id).nextDay))
        // После февраля снова 31-е.
        assertTrue(record(id, schedule(id).nextDay, LocalDate.parse("2027-02-28")) is OpResult.Ok)
        assertEquals(LocalDate.parse("2027-03-31").toEpochDay(), schedule(id).nextDay)
    }

    @Test fun editAndDeleteKeepHistoryAndCannotRepeatADate() = runBlocking {
        val id = create()
        record(id)
        val next = LocalDate.ofEpochDay(schedule(id).nextDay)
        assertTrue(repo.save(input(id, next, amount = 900)) is OpResult.Ok)
        assertEquals(today.toEpochDay(), schedule(id).anchorDay)
        assertEquals(500L, txs().single().amountMinor)
        assertEquals(OpResult.Err(FinanceError.ALREADY_RECORDED), repo.save(input(id, today)))
        repo.delete(id)
        assertEquals(1, txs().size)
        assertTrue(db.recurringDao().observeAll().first().isEmpty())
    }

    @Test fun deletedOperationCanBeRecordedAgain() = runBlocking {
        val id = create()
        record(id)
        db.transactionDao().delete(txs().single())
        assertTrue(repo.save(input(id, today)) is OpResult.Ok)
        assertTrue(record(id) is OpResult.Ok)
        assertEquals(1, txs().size)
    }

    @Test fun olderDeletedPaymentCanBeRestoredWithoutRepeatingLaterOnes() = runBlocking {
        val id = create()
        val later = LocalDate.parse("2027-03-31")
        repeat(3) { record(id, schedule(id).nextDay, later) }
        val january = txs().minByOrNull { it.timestamp }!!
        db.transactionDao().delete(january)
        assertTrue(repo.save(input(id, today)) is OpResult.Ok)
        assertTrue(record(id, day, later) is OpResult.Ok)
        assertEquals(3, txs().size)
        assertEquals(LocalDate.parse("2027-04-30").toEpochDay(), schedule(id).nextDay)
        assertEquals(day, schedule(id).anchorDay)
    }

    @Test fun backupDropsLinksToDeletedOperations() = runBlocking {
        val id = create()
        record(id)
        db.transactionDao().delete(txs().single())
        val decoded = BackupCodec.decode(BackupCodec.encode(BackupRepository(db).snapshot(), 1, 6)) as BackupDecode.Ok
        assertEquals(null, decoded.data.occurrences.single().transactionId)
    }

    @Test fun skipPauseAndResume() = runBlocking {
        val id = create(input(date = LocalDate.parse("2027-01-01"), period = RepeatPeriod.DAILY))
        assertTrue(repo.skip(id, schedule(id).nextDay, today = today) is OpResult.Ok)
        assertTrue(txs().isEmpty())
        repo.setEnabled(id, false, today)
        assertEquals(OpResult.Err(FinanceError.NOT_DUE), record(id, schedule(id).nextDay))
        repo.setEnabled(id, true, today)
        assertEquals(day, schedule(id).nextDay)
    }

    @Test fun onceFinishesAfterRecording() = runBlocking {
        val id = create(input(period = RepeatPeriod.ONCE))
        record(id)
        assertEquals(false, schedule(id).isEnabled)
        repo.setEnabled(id, true, today)
        assertEquals(OpResult.Err(FinanceError.ALREADY_RECORDED), record(id))
        assertEquals(1, txs().size)
    }

    @Test fun backupKeepsSchedulesAndOldBackupStillOpens() = runBlocking {
        val id = create()
        record(id)
        val backup = BackupRepository(db)
        val text = BackupCodec.encode(backup.snapshot(), 1, 6)
        repo.delete(id)
        backup.restore((BackupCodec.decode(text) as BackupDecode.Ok).data)
        assertEquals(OpResult.Err(FinanceError.ALREADY_RECORDED), record(id))
        assertEquals(1, txs().size)

        val old = org.json.JSONObject(text).apply { remove("recurring"); remove("recurringOccurrences") }.toString()
        assertTrue((BackupCodec.decode(old) as BackupDecode.Ok).data.recurring.isEmpty())
    }
}
