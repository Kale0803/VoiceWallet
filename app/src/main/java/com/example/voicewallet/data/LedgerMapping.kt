package com.example.voicewallet.data

import com.example.voicewallet.domain.LedgerEntry
import com.example.voicewallet.domain.LedgerKind

/** Превращает записи БД в строки журнала счёта (со знаком). */
fun TransactionEntity.toLedgerEntry() = LedgerEntry(
    accountId = accountId,
    deltaMinor = if (type == TxType.INCOME) amountMinor else -amountMinor,
    kind = if (type == TxType.INCOME) LedgerKind.INCOME else LedgerKind.EXPENSE,
    timestamp = timestamp,
    refId = id,
    note = note,
)

fun TransferEntity.toLedgerEntries(): List<LedgerEntry> = listOf(
    LedgerEntry(fromAccountId, -amountMinor, LedgerKind.TRANSFER_OUT, timestamp, id, toAccountId, note),
    LedgerEntry(toAccountId, amountMinor, LedgerKind.TRANSFER_IN, timestamp, id, fromAccountId, note),
)

fun BalanceAdjustmentEntity.toLedgerEntry() = LedgerEntry(
    accountId = accountId,
    deltaMinor = deltaMinor,
    kind = LedgerKind.ADJUSTMENT,
    timestamp = timestamp,
    refId = id,
    note = reason.orEmpty(),
)

fun GoalContributionEntity.toLedgerEntry() = LedgerEntry(
    accountId = accountId,
    deltaMinor = -amountMinor,
    kind = LedgerKind.GOAL_CONTRIBUTION,
    timestamp = timestamp,
    refId = id,
)
