package com.example.voicewallet.data

import androidx.room.withTransaction
import com.example.voicewallet.domain.BudgetRules
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.FinanceRules
import com.example.voicewallet.domain.GoalRules
import com.example.voicewallet.domain.OpResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

class BudgetRepository(private val db: AppDatabase) {
    private val dao = db.budgetDao()

    fun observeAll(): Flow<List<BudgetEntity>> = dao.observeAll()

    suspend fun setLimit(categoryId: String, limitMinor: Long): OpResult<Unit> {
        BudgetRules.validateLimit(limitMinor)?.let { return OpResult.Err(it) }
        return db.withTransaction {
            if (db.categoryDao().getById(categoryId) == null) {
                OpResult.Err(FinanceError.CATEGORY_NOT_FOUND)
            } else {
                dao.upsert(BudgetEntity(categoryId, limitMinor, System.currentTimeMillis()))
                OpResult.Ok(Unit)
            }
        }
    }

    suspend fun remove(categoryId: String) = dao.delete(categoryId)
}

class GoalRepository(private val db: AppDatabase, private val accounts: AccountRepository) {
    private val dao = db.goalDao()

    fun observeProgress(): Flow<List<GoalProgress>> = combine(dao.observeGoals(), dao.observeContributions()) { goals, contributions ->
        val saved = contributions.groupBy { it.goalId }.mapValues { (_, l) -> l.sumOf { it.amountMinor } }
        goals.map { GoalProgress(it, saved[it.id] ?: 0L) }
    }

    fun observeContributions(): Flow<List<GoalContributionEntity>> = dao.observeContributions()

    suspend fun create(name: String, targetMinor: Long): OpResult<Long> {
        val clean = FinanceRules.normalizeName(name) ?: return OpResult.Err(FinanceError.BLANK_NAME)
        if (targetMinor <= 0) return OpResult.Err(FinanceError.INVALID_AMOUNT)
        return OpResult.Ok(dao.insertGoal(GoalEntity(name = clean, targetMinor = targetMinor, createdAt = System.currentTimeMillis())))
    }

    /** Новая сумма цели. [expectedOld] — та, что видел пользователь: если уже другая, не меняем. */
    suspend fun setTarget(goalId: Long, targetMinor: Long, expectedOld: Long): OpResult<Unit> {
        if (targetMinor <= 0) return OpResult.Err(FinanceError.INVALID_AMOUNT)
        return db.withTransaction {
            val goal = dao.getGoal(goalId)?.takeIf { it.deletedAt == null }
                ?: return@withTransaction OpResult.Err(FinanceError.GOAL_NOT_FOUND)
            if (goal.targetMinor != expectedOld) return@withTransaction OpResult.Err(FinanceError.STALE)
            dao.setTarget(goalId, targetMinor)
            OpResult.Ok(Unit)
        }
    }

    /**
     * Пополнение цели со счёта ([amountMinor] > 0) или возврат на счёт (< 0), одной транзакцией.
     * Баланс счёта и накопленная сумма читаются внутри неё, поэтому проверка точная.
     */
    suspend fun contribute(goalId: Long, accountId: Long, amountMinor: Long): OpResult<Long> =
        db.withTransaction {
            dao.getGoal(goalId)?.takeIf { it.deletedAt == null }
                ?: return@withTransaction OpResult.Err(FinanceError.GOAL_NOT_FOUND)
            val account = db.accountDao().getById(accountId)
                ?: return@withTransaction OpResult.Err(FinanceError.ACCOUNT_NOT_FOUND)
            val balance = accounts.balanceOf(accountId) ?: return@withTransaction OpResult.Err(FinanceError.ACCOUNT_NOT_FOUND)
            GoalRules.validateContribution(amountMinor, dao.sumSaved(goalId), balance, account.isArchived)
                ?.let { return@withTransaction OpResult.Err(it) }
            OpResult.Ok(
                dao.insertContribution(
                    GoalContributionEntity(
                        goalId = goalId, accountId = accountId, amountMinor = amountMinor,
                        timestamp = System.currentTimeMillis(),
                    )
                )
            )
        }

    /**
     * Удаление цели одной транзакцией. Если задан [returnToAccountId], вся накопленная сумма сначала
     * возвращается на этот счёт; иначе балансы не меняются. Взносы остаются в истории счетов.
     */
    suspend fun delete(goalId: Long, returnToAccountId: Long?): OpResult<Unit> = db.withTransaction {
        dao.getGoal(goalId)?.takeIf { it.deletedAt == null }
            ?: return@withTransaction OpResult.Err(FinanceError.GOAL_NOT_FOUND)
        val saved = dao.sumSaved(goalId)
        if (returnToAccountId != null && saved > 0) {
            val returned = contribute(goalId, returnToAccountId, -saved)
            if (returned is OpResult.Err) return@withTransaction OpResult.Err(returned.error)
        }
        dao.markDeleted(goalId, System.currentTimeMillis())
        OpResult.Ok(Unit)
    }
}
