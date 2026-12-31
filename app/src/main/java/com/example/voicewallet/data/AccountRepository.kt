package com.example.voicewallet.data

import androidx.room.withTransaction
import com.example.voicewallet.domain.BalanceCalculator
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.FinanceRules
import com.example.voicewallet.domain.LedgerEntry
import com.example.voicewallet.domain.OpResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn

/** Что привязано к счёту. */
data class AccountUsage(
    val transactions: Int,
    val transfers: Int,
    val adjustments: Int,
    val goalContributions: Int,
    val recurring: Int,
    /** false — это последний рабочий счёт, удалять его нельзя. */
    val canDelete: Boolean,
) {
    val isEmpty: Boolean get() = transactions + transfers + adjustments + goalContributions + recurring == 0
}

/**
 * Все операции со счетами. Любое изменение денег выполняется в одной транзакции Room:
 * либо записано целиком, либо не записано совсем.
 */
class AccountRepository(private val db: AppDatabase) {
    private val accounts = db.accountDao()
    private val ledger = db.ledgerDao()
    private val transactions = db.transactionDao()
    private val goals = db.goalDao()

    fun observeAccounts(): Flow<List<AccountEntity>> = accounts.observeAll()

    /** Счета с актуальными балансами; пересчитывается при любом изменении операций. */
    fun observeBalances(): Flow<List<AccountBalance>> = combine(
        accounts.observeAll(),
        transactions.observeAll(),
        ledger.observeTransfers(),
        ledger.observeAdjustments(),
        goals.observeContributions(),
    ) { accs, txs, transfers, adjustments, contributions ->
        val entries = txs.map { it.toLedgerEntry() } +
            transfers.flatMap { it.toLedgerEntries() } +
            adjustments.map { it.toLedgerEntry() } +
            contributions.map { it.toLedgerEntry() }
        val balances = BalanceCalculator.balances(accs.associate { it.id to it.initialBalanceMinor }, entries)
        accs.map { AccountBalance(it, balances[it.id] ?: it.initialBalanceMinor) }
    }.flowOn(Dispatchers.Default)

    /** Журнал изменения баланса одного счёта, новые записи первыми. */
    fun observeHistory(accountId: Long): Flow<List<LedgerEntry>> = combine(
        transactions.observeAll(),
        ledger.observeTransfers(),
        ledger.observeAdjustments(),
        goals.observeContributions(),
    ) { txs, transfers, adjustments, contributions ->
        (txs.map { it.toLedgerEntry() } +
            transfers.flatMap { it.toLedgerEntries() } +
            adjustments.map { it.toLedgerEntry() } +
            contributions.map { it.toLedgerEntry() })
            .filter { it.accountId == accountId }
            .sortedWith(compareByDescending<LedgerEntry> { it.timestamp }.thenByDescending { it.refId })
    }.flowOn(Dispatchers.Default)

    fun observeAdjustments(): Flow<List<BalanceAdjustmentEntity>> = ledger.observeAdjustments()

    /** Текущий баланс счёта по данным БД; null, если счёта нет. Вызывать внутри транзакции для точности. */
    suspend fun balanceOf(accountId: Long): Long? = accounts.getById(accountId)?.let { currentBalance(it) }

    suspend fun defaultAccountId(): Long? = accounts.firstActiveId()

    suspend fun createAccount(name: String, type: AccountType, initialBalanceMinor: Long): OpResult<Long> {
        val clean = FinanceRules.normalizeName(name) ?: return OpResult.Err(FinanceError.BLANK_NAME)
        return db.withTransaction {
            val id = accounts.insert(
                AccountEntity(
                    customName = clean,
                    type = type,
                    initialBalanceMinor = initialBalanceMinor,
                    sortOrder = accounts.maxSortOrder() + 1,
                    createdAt = System.currentTimeMillis(),
                )
            )
            OpResult.Ok(id)
        }
    }

    suspend fun renameAccount(id: Long, name: String): OpResult<Unit> {
        val clean = FinanceRules.normalizeName(name) ?: return OpResult.Err(FinanceError.BLANK_NAME)
        return db.withTransaction {
            val acc = accounts.getById(id) ?: return@withTransaction OpResult.Err(FinanceError.ACCOUNT_NOT_FOUND)
            accounts.update(acc.copy(customName = clean))
            OpResult.Ok(Unit)
        }
    }

    /** Новый порядок счетов: сначала [ids], остальные (например, архивные) следом в прежнем порядке. */
    suspend fun reorder(ids: List<Long>) = db.withTransaction {
        val current = accounts.getAll()
        val known = current.map { it.id }.toSet()
        val first = ids.distinct().filter { it in known }
        (first + current.map { it.id }.filter { it !in first }).forEachIndexed { index, id ->
            accounts.setSortOrder(id, index)
        }
    }

    /** Архивация вместо удаления: история остаётся, счёт исчезает из общего баланса и из выбора. */
    suspend fun setArchived(id: Long, archived: Boolean): OpResult<Unit> = db.withTransaction {
        val acc = accounts.getById(id) ?: return@withTransaction OpResult.Err(FinanceError.ACCOUNT_NOT_FOUND)
        accounts.update(acc.copy(isArchived = archived))
        OpResult.Ok(Unit)
    }

    suspend fun usage(id: Long): AccountUsage = db.withTransaction {
        AccountUsage(
            transactions = accounts.countTransactions(id),
            transfers = accounts.transfersOf(id).size,
            adjustments = accounts.countAdjustments(id),
            goalContributions = accounts.countContributions(id),
            recurring = accounts.countRecurring(id),
            canDelete = canDelete(id),
        )
    }

    /** Должен остаться хотя бы один счёт, а рабочий счёт нельзя удалить, если других рабочих нет. */
    private suspend fun canDelete(id: Long): Boolean {
        val all = accounts.getAll()
        val target = all.firstOrNull { it.id == id } ?: return false
        val others = all.filter { it.id != id }
        return others.isNotEmpty() && (target.isArchived || others.any { !it.isArchived })
    }

    /**
     * Полное удаление счёта одной транзакцией. Его операции, корректировки и расписания удаляются.
     * Балансы остальных счетов и накопления в целях не меняются:
     * переводы с удаляемым счётом заменяются корректировкой на втором счёте,
     * а взносы в цели переходят на другой счёт с компенсирующей корректировкой.
     * [note] — причина таких корректировок.
     */
    suspend fun deleteAccount(id: Long, note: String): OpResult<Unit> = db.withTransaction {
        if (accounts.getById(id) == null) return@withTransaction OpResult.Err(FinanceError.ACCOUNT_NOT_FOUND)
        if (!canDelete(id)) return@withTransaction OpResult.Err(FinanceError.LAST_ACCOUNT)

        suspend fun keepBalance(accountId: Long, delta: Long, timestamp: Long) {
            if (delta == 0L) return
            val balance = balanceOf(accountId) ?: return
            ledger.insertAdjustment(
                BalanceAdjustmentEntity(
                    accountId = accountId,
                    oldBalanceMinor = balance,
                    newBalanceMinor = balance + delta,
                    deltaMinor = delta,
                    reason = FinanceRules.normalizeNote(note),
                    timestamp = timestamp,
                )
            )
        }

        // Сначала убираем записи, затем возвращаем вторым счетам их прежний баланс.
        val transfers = accounts.transfersOf(id)
        accounts.deleteTransfers(id)
        for (t in transfers) {
            if (t.fromAccountId == id) keepBalance(t.toAccountId, t.amountMinor, t.timestamp)
            else keepBalance(t.fromAccountId, -t.amountMinor, t.timestamp)
        }

        val contributed = goals.sumForAccount(id)
        if (accounts.countContributions(id) > 0) {
            val others = accounts.getAll().filter { it.id != id }
            val heir = others.filter { !it.isArchived }.minByOrNull { it.id } ?: others.first()
            accounts.moveContributions(id, heir.id)
            // Взнос уменьшает баланс, поэтому перенесённую сумму прибавляем обратно.
            keepBalance(heir.id, contributed, System.currentTimeMillis())
        }

        accounts.deleteOccurrences(id)
        accounts.deleteRecurring(id)
        accounts.deleteAdjustments(id)
        accounts.deleteTransactions(id)
        accounts.delete(id)
        OpResult.Ok(Unit)
    }

    /**
     * Ручная корректировка: задаёт фактический баланс. Текущий баланс читается в той же
     * транзакции, поэтому разница считается точно. Старые операции не затрагиваются.
     * Если баланс уже равен новому, ничего не записывается.
     */
    suspend fun adjustBalance(accountId: Long, newBalanceMinor: Long, reason: String?): OpResult<BalanceAdjustmentEntity?> =
        db.withTransaction {
            val acc = accounts.getById(accountId)
                ?: return@withTransaction OpResult.Err(FinanceError.ACCOUNT_NOT_FOUND)
            val current = currentBalance(acc)
            val delta = BalanceCalculator.adjustmentDelta(current, newBalanceMinor)
            if (delta == 0L) return@withTransaction OpResult.Ok(null)
            val adj = BalanceAdjustmentEntity(
                accountId = accountId,
                oldBalanceMinor = current,
                newBalanceMinor = newBalanceMinor,
                deltaMinor = delta,
                reason = reason?.let(FinanceRules::normalizeNote)?.takeIf { it.isNotEmpty() },
                timestamp = System.currentTimeMillis(),
            )
            OpResult.Ok(adj.copy(id = ledger.insertAdjustment(adj)))
        }

    /** Перевод между своими счетами — одна строка в одной транзакции БД. */
    suspend fun transfer(fromId: Long, toId: Long, amountMinor: Long, note: String = ""): OpResult<Long> =
        db.withTransaction {
            val from = accounts.getById(fromId)
            val to = accounts.getById(toId)
            if (from == null || to == null) return@withTransaction OpResult.Err(FinanceError.ACCOUNT_NOT_FOUND)
            FinanceRules.validateTransfer(fromId, toId, amountMinor, from.isArchived, to.isArchived)
                ?.let { return@withTransaction OpResult.Err(it) }
            OpResult.Ok(
                ledger.insertTransfer(
                    TransferEntity(
                        fromAccountId = fromId,
                        toAccountId = toId,
                        amountMinor = amountMinor,
                        note = FinanceRules.normalizeNote(note),
                        timestamp = System.currentTimeMillis(),
                    )
                )
            )
        }

    private suspend fun currentBalance(acc: AccountEntity): Long = BalanceCalculator.fromSums(
        initial = acc.initialBalanceMinor,
        income = ledger.sumIncome(acc.id),
        expense = ledger.sumExpense(acc.id),
        transfersIn = ledger.sumTransfersIn(acc.id),
        transfersOut = ledger.sumTransfersOut(acc.id),
        adjustments = ledger.sumAdjustments(acc.id),
        goalContributions = goals.sumForAccount(acc.id),
    )
}
