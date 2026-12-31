package com.example.voicewallet.domain

import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class TxFilterTest {
    private val zone = ZoneId.of("Asia/Bishkek")
    private fun ms(d: LocalDate, hour: Int = 12) = d.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()

    private val today = LocalDate.of(2026, 12, 18)

    private fun tx(id: Long, type: TxType, amount: Long, cat: String, note: String, date: LocalDate, account: Long = 1) =
        TransactionEntity(id = id, type = type, amountMinor = amount, categoryKey = cat, note = note, timestamp = ms(date), accountId = account)

    private val data = listOf(
        tx(1, TxType.EXPENSE, 25_000, "food", "Кофе", today),
        tx(2, TxType.EXPENSE, 120_000, "transport", "Такси домой", today.minusDays(3), account = 4),
        tx(3, TxType.INCOME, 5_000_000, "salary", "Зарплата", today.minusDays(10)),
        tx(4, TxType.EXPENSE, 90_000, "food", "Продукты", today.minusMonths(1), account = 4),
    )
    private val names = mapOf("food" to "Еда", "transport" to "Транспорт", "salary" to "Зарплата")

    private fun ids(f: TxFilter) = f.apply(data) { names[it].orEmpty() }.map { it.id }

    @Test fun emptyFilterKeepsAllNewestFirst() {
        assertEquals(listOf(1L, 2L, 3L, 4L), ids(TxFilter()))
        assertFalse(TxFilter().isActive)
    }

    @Test fun searchByNoteIsCaseInsensitive() = assertEquals(listOf(1L), ids(TxFilter(query = "КОФЕ")))

    @Test fun searchByCategoryName() = assertEquals(listOf(1L, 4L), ids(TxFilter(query = "еда")))

    @Test fun searchByAmount() {
        assertEquals(listOf(1L), ids(TxFilter(query = "250")))
        assertEquals(listOf(2L), ids(TxFilter(query = "1200")))
    }

    @Test fun filterByTypeAccountCategory() {
        assertEquals(listOf(3L), ids(TxFilter(type = TxType.INCOME)))
        assertEquals(listOf(2L, 4L), ids(TxFilter(accountId = 4)))
        assertEquals(listOf(1L, 4L), ids(TxFilter(categoryKey = "food")))
        assertEquals(listOf(4L), ids(TxFilter(categoryKey = "food", accountId = 4)))
        assertTrue(TxFilter(accountId = 4).isActive)
    }

    @Test fun sorting() {
        assertEquals(listOf(4L, 3L, 2L, 1L), ids(TxFilter(sort = TxSort.OLDEST)))
        assertEquals(listOf(3L, 2L, 4L, 1L), ids(TxFilter(sort = TxSort.AMOUNT_DESC)))
        assertEquals(listOf(1L, 4L, 2L, 3L), ids(TxFilter(sort = TxSort.AMOUNT_ASC)))
    }

    @Test fun datePresets() {
        val (f7, t7) = DatePreset.LAST_7_DAYS.range(today, zone)
        assertEquals(listOf(1L, 2L), ids(TxFilter(fromMillis = f7, toMillis = t7)))
        val (fm, tm) = DatePreset.THIS_MONTH.range(today, zone)
        assertEquals(listOf(1L, 2L, 3L), ids(TxFilter(fromMillis = fm, toMillis = tm)))
        val (fl, tl) = DatePreset.LAST_MONTH.range(today, zone)
        assertEquals(listOf(4L), ids(TxFilter(fromMillis = fl, toMillis = tl)))
        assertEquals(null to null, DatePreset.ALL.range(today, zone))
    }

    @Test fun periodBoundaryIsHalfOpen() {
        val (from, to) = DatePreset.THIS_MONTH.range(today, zone)
        val last = TransactionEntity(id = 9, type = TxType.EXPENSE, amountMinor = 1, categoryKey = "food", note = "", timestamp = to!! - 1, accountId = 1)
        val next = last.copy(id = 10, timestamp = to)
        assertEquals(listOf(9L), TxFilter(fromMillis = from, toMillis = to).apply(listOf(last, next)).map { it.id })
    }
}
