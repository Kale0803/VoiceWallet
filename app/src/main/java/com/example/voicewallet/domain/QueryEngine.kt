package com.example.voicewallet.domain

import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Ответы на вопросы о тратах. Считает только по переданным операциям:
 * переводы между своими счетами и корректировки сюда не попадают по построению,
 * поэтому не искажают доходы и расходы.
 */
object QueryEngine {

    fun expenses(
        txs: List<TransactionEntity>,
        period: Period,
        today: LocalDate,
        zone: ZoneId,
        categoryKeys: Set<String>? = null,
    ): List<TransactionEntity> {
        val (from, to) = period.range(today, zone)
        return txs.filter {
            it.type == TxType.EXPENSE &&
                (from == null || it.timestamp >= from) &&
                (to == null || it.timestamp < to) &&
                (categoryKeys == null || it.categoryKey in categoryKeys)
        }
    }

    fun spent(
        txs: List<TransactionEntity>,
        period: Period,
        today: LocalDate,
        zone: ZoneId,
        categoryKeys: Set<String>? = null,
    ): Long = expenses(txs, period, today, zone, categoryKeys).sumOf { it.amountMinor }

    fun topExpenses(
        txs: List<TransactionEntity>,
        period: Period,
        today: LocalDate,
        zone: ZoneId,
        limit: Int = 3,
    ): List<TransactionEntity> =
        expenses(txs, period, today, zone).sortedByDescending { it.amountMinor }.take(limit)

    fun monthExpense(txs: List<TransactionEntity>, month: YearMonth, zone: ZoneId): Long {
        val from = month.atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val to = month.plusMonths(1).atDay(1).atStartOfDay(zone).toInstant().toEpochMilli()
        return txs.filter { it.type == TxType.EXPENSE && it.timestamp in from until to }.sumOf { it.amountMinor }
    }
}
