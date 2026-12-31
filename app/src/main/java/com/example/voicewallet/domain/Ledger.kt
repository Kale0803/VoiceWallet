package com.example.voicewallet.domain

/** Что изменило баланс счёта. Нужно для истории баланса и аналитики. */
enum class LedgerKind { INCOME, EXPENSE, TRANSFER_IN, TRANSFER_OUT, ADJUSTMENT, GOAL_CONTRIBUTION }

/**
 * Одна строка «журнала» конкретного счёта: насколько и почему изменился его баланс.
 * [deltaMinor] — со знаком: расход и исходящий перевод отрицательные.
 */
data class LedgerEntry(
    val accountId: Long,
    val deltaMinor: Long,
    val kind: LedgerKind,
    val timestamp: Long,
    /** Id исходной записи (операции, перевода или корректировки) в своей таблице. */
    val refId: Long,
    /** Для переводов — второй счёт. */
    val counterAccountId: Long? = null,
    val note: String = "",
)

/**
 * Единственное место, где считается баланс.
 * Баланс счёта = начальный остаток + сумма всех его записей журнала.
 * Ничего не хранится «готовым», поэтому правка или удаление операции
 * пересчитывает баланс автоматически и расхождений быть не может.
 */
object BalanceCalculator {

    fun balances(initial: Map<Long, Long>, entries: Iterable<LedgerEntry>): Map<Long, Long> {
        val result = HashMap<Long, Long>(initial)
        for (e in entries) {
            // Запись по неизвестному счёту игнорируем: FK в БД этого и так не допускает.
            val current = result[e.accountId] ?: continue
            result[e.accountId] = current + e.deltaMinor
        }
        return result
    }

    /** Общий баланс = сумма балансов только активных (не архивных) счетов. */
    fun total(balances: Map<Long, Long>, activeIds: Set<Long>): Long =
        balances.entries.filter { it.key in activeIds }.sumOf { it.value }

    /** Баланс из готовых сумм (для проверки внутри транзакции БД). */
    fun fromSums(
        initial: Long,
        income: Long,
        expense: Long,
        transfersIn: Long,
        transfersOut: Long,
        adjustments: Long,
        /** Сумма, переведённая в цели (со знаком: пополнение +, возврат −). */
        goalContributions: Long = 0,
    ): Long = initial + income - expense + transfersIn - transfersOut + adjustments - goalContributions

    /** Разница корректировки: на сколько нужно изменить текущий баланс, чтобы получить [newBalance]. */
    fun adjustmentDelta(currentBalance: Long, newBalance: Long): Long = newBalance - currentBalance
}
