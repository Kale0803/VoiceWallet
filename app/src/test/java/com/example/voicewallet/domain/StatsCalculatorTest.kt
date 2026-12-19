package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneOffset

class StatsCalculatorTest {
    private fun ts(y: Int, m: Int, d: Int) =
        LocalDate.of(y, m, d).atTime(12, 0).toInstant(ZoneOffset.UTC).toEpochMilli()

    private fun tx(type: TxType, amount: Long, cat: Category, ts: Long) =
        TransactionEntity(type = type, amountMinor = amount, categoryKey = cat.key, note = "", timestamp = ts, accountId = 1)

    private val dec = YearMonth.of(2026, 12)

    @Test
    fun `groups by category sorted desc with shares`() {
        val txs = listOf(
            tx(TxType.EXPENSE, 100, Category.FOOD, ts(2026, 12, 1)),
            tx(TxType.EXPENSE, 300, Category.TRANSPORT, ts(2026, 12, 2)),
            tx(TxType.EXPENSE, 100, Category.FOOD, ts(2026, 12, 3)),
        )
        val s = StatsCalculator.forMonth(txs, TxType.EXPENSE, dec, ZoneOffset.UTC)
        assertEquals(500L, s.total)
        assertEquals(listOf(Category.TRANSPORT.key, Category.FOOD.key), s.items.map { it.categoryKey })
        assertEquals(0.6f, s.items[0].share, 0.001f)
        assertEquals(1f, s.items.sumOf { it.share.toDouble() }.toFloat(), 0.001f)
    }

    @Test
    fun `ignores other month and other type`() {
        val txs = listOf(
            tx(TxType.EXPENSE, 100, Category.FOOD, ts(2026, 11, 30)),
            tx(TxType.INCOME, 999, Category.SALARY, ts(2026, 12, 5)),
            tx(TxType.EXPENSE, 50, Category.FOOD, ts(2026, 12, 5)),
        )
        val s = StatsCalculator.forMonth(txs, TxType.EXPENSE, dec, ZoneOffset.UTC)
        assertEquals(50L, s.total)
        assertEquals(1, s.items.size)
    }

    @Test
    fun `empty month`() {
        val s = StatsCalculator.forMonth(emptyList(), TxType.EXPENSE, dec, ZoneOffset.UTC)
        assertEquals(0L, s.total)
        assertTrue(s.items.isEmpty())
    }
}
