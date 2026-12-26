package com.example.voicewallet.data

import java.time.LocalDateTime
import java.time.ZoneOffset

/** Общий набор данных для проверок копии и CSV. Включает «трудный» текст: кавычки, запятые, переносы, эмодзи, формулы. */
object BackupFixtures {
    fun ts(y: Int, mo: Int, d: Int, h: Int, mi: Int): Long =
        LocalDateTime.of(y, mo, d, h, mi).toInstant(ZoneOffset.UTC).toEpochMilli()

    fun sample() = BackupData(
        accounts = listOf(
            AccountEntity(1, "cash", null, AccountType.CASH, "KGS", 10_000, false, 0, 1_000),
            AccountEntity(2, null, "Elsom", AccountType.WALLET, "KGS", -500, true, 1, 2_000),
        ),
        categories = listOf(
            CategoryEntity("food", TxType.EXPENSE, null, "restaurant", 0xFFF59E0BL, true, false, 0),
            CategoryEntity("salary", TxType.INCOME, "Зарплата \"основная\"", "work", 0xFF10B981L, true, true, 1),
        ),
        transactions = listOf(
            TransactionEntity(1, TxType.EXPENSE, 25_000, "food", "Кофе, с собой", ts(2026, 12, 20, 10, 30), 1, TxSource.VOICE),
            TransactionEntity(2, TxType.INCOME, 5_000_000, "salary", "=SUM(A1)", ts(2026, 12, 19, 9, 0), 1, TxSource.MANUAL),
            TransactionEntity(3, TxType.EXPENSE, 1, "food", "строка\nвторая \\ \"кавычки\" {\"a\":1} 😀", ts(2026, 12, 21, 1, 0), 2, TxSource.MANUAL),
        ),
        transfers = listOf(TransferEntity(1, 1, 2, 100_000, "", ts(2026, 12, 20, 11, 0))),
        adjustments = listOf(BalanceAdjustmentEntity(1, 2, 0, -1_250, -1_250, null, ts(2026, 12, 20, 12, 0))),
        budgets = listOf(BudgetEntity("food", 3_000_000, 5_000)),
        goals = listOf(GoalEntity(1, "Отпуск", 9_000_000, 6_000)),
        contributions = listOf(GoalContributionEntity(1, 1, 1, -30_000, ts(2026, 12, 20, 13, 0))),
        recurring = listOf(
            RecurringEntity(1, TxType.EXPENSE, 25_000, "food", "Аренда, \"дом\"", 1, RepeatPeriod.MONTHLY, 20_800, 20_831, false, 7_000),
        ),
        occurrences = listOf(
            OccurrenceEntity(1, 20_800, OccurrenceStatus.PAID, 1, 7_100),
            OccurrenceEntity(1, 20_801, OccurrenceStatus.SKIPPED, null, 7_200),
        ),
    )
}
