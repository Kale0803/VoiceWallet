package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneId

data class CategoryTotal(val category: Category, val amountMinor: Long, val share: Float)

data class MonthStats(val total: Long = 0, val items: List<CategoryTotal> = emptyList())

object StatsCalculator {
    /** Суммы по категориям за месяц, по убыванию. */
    fun forMonth(
        txs: List<TransactionEntity>,
        type: TxType,
        month: YearMonth,
        zone: ZoneId = ZoneId.systemDefault(),
    ): MonthStats {
        val filtered = txs.filter {
            it.type == type &&
                YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) == month
        }
        val total = filtered.sumOf { it.amountMinor }
        val items = filtered
            .groupBy { it.category }
            .map { (category, list) ->
                val sum = list.sumOf { it.amountMinor }
                CategoryTotal(category, sum, if (total > 0) sum.toFloat() / total else 0f)
            }
            .sortedByDescending { it.amountMinor }
        return MonthStats(total, items)
    }
}
