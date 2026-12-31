package com.example.voicewallet.domain

import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.LocalDate
import java.time.ZoneId

enum class TxSort { NEWEST, OLDEST, AMOUNT_DESC, AMOUNT_ASC }

enum class DatePreset {
    ALL, LAST_7_DAYS, THIS_MONTH, LAST_MONTH;

    /** Границы периода в миллисекундах: [from, to). null — без ограничения. */
    fun range(today: LocalDate, zone: ZoneId): Pair<Long?, Long?> {
        fun start(d: LocalDate) = d.atStartOfDay(zone).toInstant().toEpochMilli()
        return when (this) {
            ALL -> null to null
            LAST_7_DAYS -> start(today.minusDays(6)) to start(today.plusDays(1))
            THIS_MONTH -> start(today.withDayOfMonth(1)) to start(today.withDayOfMonth(1).plusMonths(1))
            LAST_MONTH -> {
                val first = today.withDayOfMonth(1)
                start(first.minusMonths(1)) to start(first)
            }
        }
    }
}

/** Поиск, фильтры и сортировка истории. Чистая функция над списком операций. */
data class TxFilter(
    val query: String = "",
    val type: TxType? = null,
    val accountId: Long? = null,
    val categoryKey: String? = null,
    val fromMillis: Long? = null,
    val toMillis: Long? = null,
    val sort: TxSort = TxSort.NEWEST,
) {
    val isActive: Boolean
        get() = query.isNotBlank() || type != null || accountId != null || categoryKey != null ||
            fromMillis != null || toMillis != null

    /**
     * @param categoryName как называется категория на языке интерфейса — чтобы поиск
     * находил «продукты» по названию категории, а не только по описанию.
     */
    fun apply(list: List<TransactionEntity>, categoryName: (String) -> String = { "" }): List<TransactionEntity> {
        val q = query.trim().lowercase()
        val filtered = list.filter { tx ->
            (type == null || tx.type == type) &&
                (accountId == null || tx.accountId == accountId) &&
                (categoryKey == null || tx.categoryKey == categoryKey) &&
                (fromMillis == null || tx.timestamp >= fromMillis) &&
                (toMillis == null || tx.timestamp < toMillis) &&
                (q.isEmpty() || matches(tx, q, categoryName))
        }
        return when (sort) {
            TxSort.NEWEST -> filtered.sortedWith(compareByDescending<TransactionEntity> { it.timestamp }.thenByDescending { it.id })
            TxSort.OLDEST -> filtered.sortedWith(compareBy<TransactionEntity> { it.timestamp }.thenBy { it.id })
            TxSort.AMOUNT_DESC -> filtered.sortedWith(compareByDescending<TransactionEntity> { it.amountMinor }.thenByDescending { it.id })
            TxSort.AMOUNT_ASC -> filtered.sortedWith(compareBy<TransactionEntity> { it.amountMinor }.thenBy { it.id })
        }
    }

    private fun matches(tx: TransactionEntity, q: String, categoryName: (String) -> String): Boolean =
        tx.note.lowercase().contains(q) ||
            categoryName(tx.categoryKey).lowercase().contains(q) ||
            Money.plain(tx.amountMinor).contains(q.replace(',', '.').replace(" ", ""))
}
