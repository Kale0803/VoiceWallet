package com.example.voicewallet.data

import androidx.room.withTransaction
import com.example.voicewallet.domain.FinanceError
import com.example.voicewallet.domain.FinanceRules
import com.example.voicewallet.domain.Money
import com.example.voicewallet.domain.OpResult
import com.example.voicewallet.domain.Recurrence
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate
import java.time.ZoneId

/** Что пользователь ввёл в форме расписания. */
data class RecurringInput(
    val id: Long = 0,
    val type: TxType,
    val amountMinor: Long,
    val categoryKey: String,
    val title: String,
    val accountId: Long,
    val period: RepeatPeriod,
    val nextDate: LocalDate,
)

class RecurringRepository(private val db: AppDatabase) {
    private val dao = db.recurringDao()

    fun observeAll(): Flow<List<RecurringEntity>> = dao.observeAll()

    fun observeOccurrences(): Flow<List<OccurrenceEntity>> = dao.observeOccurrences()

    /** Создаёт или меняет расписание. Уже записанные операции не затрагиваются. */
    suspend fun save(input: RecurringInput): OpResult<Long> {
        if (input.amountMinor <= 0 || input.amountMinor > Money.MAX_MINOR) return OpResult.Err(FinanceError.INVALID_AMOUNT)
        val title = FinanceRules.normalizeName(input.title) ?: return OpResult.Err(FinanceError.BLANK_NAME)
        return db.withTransaction {
            val account = db.accountDao().getById(input.accountId)
                ?: return@withTransaction OpResult.Err(FinanceError.ACCOUNT_NOT_FOUND)
            if (account.isArchived) return@withTransaction OpResult.Err(FinanceError.ACCOUNT_ARCHIVED)
            val category = db.categoryDao().getById(input.categoryKey)
            if (category == null || category.type != input.type) {
                return@withTransaction OpResult.Err(FinanceError.CATEGORY_NOT_FOUND)
            }
            val old = if (input.id == 0L) null else
                dao.get(input.id) ?: return@withTransaction OpResult.Err(FinanceError.SCHEDULE_NOT_FOUND)

            val day = input.nextDate.toEpochDay()
            // Даты и ритм не менялись — отсчёт остаётся прежним (важно для 31-го числа и 29 февраля).
            val sameDates = old != null && old.period == input.period && old.nextDay == day
            if (!sameDates && old != null) {
                val last = dao.lastResolvedDay(old.id)
                // Назад можно только на дату, чью операцию удалили.
                if (last != null && day <= last && dao.deletedPaymentCount(old.id, day) == 0) {
                    return@withTransaction OpResult.Err(FinanceError.ALREADY_RECORDED)
                }
            }
            // Дата из прежнего ряда (например, 28 февраля у «31-го числа») не меняет точку отсчёта.
            val keepAnchor = old != null && old.period == input.period &&
                Recurrence.firstOnOrAfter(LocalDate.ofEpochDay(old.anchorDay), old.period, input.nextDate) == input.nextDate &&
                day >= old.anchorDay
            val item = RecurringEntity(
                id = input.id,
                type = input.type,
                amountMinor = input.amountMinor,
                categoryKey = input.categoryKey,
                title = title,
                accountId = input.accountId,
                period = input.period,
                anchorDay = if (keepAnchor) old!!.anchorDay else day,
                nextDay = day,
                // Выполненный разовый платёж с новой датой снова включается.
                isEnabled = old == null || old.isEnabled || (!sameDates && old.period == RepeatPeriod.ONCE),
                createdAt = old?.createdAt ?: System.currentTimeMillis(),
            )
            if (old == null) OpResult.Ok(dao.insert(item)) else {
                dao.update(item)
                OpResult.Ok(item.id)
            }
        }
    }

    /** Пауза и возобновление. Даты, выпавшие на паузу, не начисляются: расписание идёт с сегодняшнего дня. */
    suspend fun setEnabled(id: Long, enabled: Boolean, today: LocalDate = LocalDate.now()): OpResult<Unit> =
        db.withTransaction {
            val s = dao.get(id) ?: return@withTransaction OpResult.Err(FinanceError.SCHEDULE_NOT_FOUND)
            if (s.isEnabled == enabled) return@withTransaction OpResult.Ok(Unit)
            var next = s.nextDay
            if (enabled && s.period != RepeatPeriod.ONCE && next < today.toEpochDay()) {
                next = Recurrence.firstOnOrAfter(LocalDate.ofEpochDay(s.anchorDay), s.period, today)!!.toEpochDay()
            }
            dao.update(s.copy(isEnabled = enabled, nextDay = next))
            OpResult.Ok(Unit)
        }

    /** Удаляет расписание и отметки о датах. Созданные по нему операции остаются в истории. */
    suspend fun delete(id: Long) = db.withTransaction {
        dao.deleteOccurrences(id)
        dao.delete(id)
    }

    /**
     * Записывает операцию за дату [dueDay] и сдвигает расписание, одной транзакцией.
     * [dueDay] — то, что пользователь видел на экране: повторное нажатие или устаревший экран ничего не создадут.
     */
    suspend fun record(
        id: Long,
        dueDay: Long,
        amountMinor: Long,
        accountId: Long,
        today: LocalDate = LocalDate.now(),
        now: Long = System.currentTimeMillis(),
        zone: ZoneId = ZoneId.systemDefault(),
    ): OpResult<Long> {
        if (amountMinor <= 0 || amountMinor > Money.MAX_MINOR) return OpResult.Err(FinanceError.INVALID_AMOUNT)
        return db.withTransaction {
            val s = dao.get(id) ?: return@withTransaction OpResult.Err(FinanceError.SCHEDULE_NOT_FOUND)
            check(s, dueDay, today)?.let { return@withTransaction OpResult.Err(it) }
            val account = db.accountDao().getById(accountId)
                ?: return@withTransaction OpResult.Err(FinanceError.ACCOUNT_NOT_FOUND)
            if (account.isArchived) return@withTransaction OpResult.Err(FinanceError.ACCOUNT_ARCHIVED)
            // Просроченный платёж записывается своей датой (в полдень), сегодняшний — текущим временем.
            val timestamp = if (dueDay == today.toEpochDay()) now
            else LocalDate.ofEpochDay(dueDay).atTime(12, 0).atZone(zone).toInstant().toEpochMilli()
            val txId = db.transactionDao().insert(
                TransactionEntity(
                    type = s.type,
                    amountMinor = amountMinor,
                    categoryKey = s.categoryKey,
                    note = s.title,
                    timestamp = timestamp,
                    accountId = accountId,
                )
            )
            dao.putOccurrence(OccurrenceEntity(id, dueDay, OccurrenceStatus.PAID, txId, now))
            advance(s)
            OpResult.Ok(txId)
        }
    }

    /** Пропустить дату без операции (не платили или уже внесли вручную). */
    suspend fun skip(
        id: Long,
        dueDay: Long,
        today: LocalDate = LocalDate.now(),
        now: Long = System.currentTimeMillis(),
    ): OpResult<Unit> = db.withTransaction {
        val s = dao.get(id) ?: return@withTransaction OpResult.Err(FinanceError.SCHEDULE_NOT_FOUND)
        check(s, dueDay, today)?.let { return@withTransaction OpResult.Err(it) }
        dao.putOccurrence(OccurrenceEntity(id, dueDay, OccurrenceStatus.SKIPPED, null, now))
        advance(s)
        OpResult.Ok(Unit)
    }

    private suspend fun check(s: RecurringEntity, dueDay: Long, today: LocalDate): FinanceError? = when {
        s.nextDay != dueDay -> FinanceError.ALREADY_RECORDED
        // Дата уже решена (например, удалённую операцию вернули через «Отменить»): идём дальше, ничего не создавая.
        dao.resolvedCount(s.id, dueDay) > 0 -> {
            advance(s)
            FinanceError.ALREADY_RECORDED
        }
        !s.isEnabled || dueDay > today.toEpochDay() -> FinanceError.NOT_DUE
        else -> null
    }

    /** Переходит к следующей дате без решения: уже записанные даты второй раз не предлагаются. */
    private suspend fun advance(s: RecurringEntity) {
        val anchor = LocalDate.ofEpochDay(s.anchorDay)
        var next = Recurrence.after(anchor, s.period, LocalDate.ofEpochDay(s.nextDay))
        while (next != null && dao.resolvedCount(s.id, next.toEpochDay()) > 0) {
            next = Recurrence.after(anchor, s.period, next)
        }
        dao.update(if (next == null) s.copy(isEnabled = false) else s.copy(nextDay = next.toEpochDay()))
    }
}
