package com.example.voicewallet.domain

import com.example.voicewallet.data.BudgetEntity
import com.example.voicewallet.data.Category
import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.SecretRoomStore
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxSource
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.AchievementCategory.AI_SECRETS
import com.example.voicewallet.domain.AchievementCategory.BUDGET_GOALS
import com.example.voicewallet.domain.AchievementCategory.HABIT
import com.example.voicewallet.domain.AchievementCategory.OPERATIONS
import com.example.voicewallet.domain.AchievementCategory.SECURITY
import com.example.voicewallet.domain.AchievementCategory.VOICE_AUTO
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.temporal.TemporalAdjusters

enum class AchievementCategory { HABIT, OPERATIONS, BUDGET_GOALS, VOICE_AUTO, SECURITY, AI_SECRETS }

/** [id] совпадает с именем значка в res/drawable-nodpi. */
data class AchievementDef(val id: String, val category: AchievementCategory, val target: Int)

/** [unlockedAt] != null — получено навсегда, даже если данные потом удалили. */
data class AchievementProgress(val def: AchievementDef, val current: Int, val unlockedAt: Long?) {
    val isUnlocked: Boolean get() = unlockedAt != null || current >= def.target
    val shown: Int get() = if (isUnlocked) def.target else current.coerceIn(0, def.target)
    val fraction: Float get() = shown.toFloat() / def.target
}

data class AchievementInput(
    val transactions: List<TransactionEntity> = emptyList(),
    val adjustmentsCount: Int = 0,
    val goals: List<GoalProgress> = emptyList(),
    val budgets: List<BudgetEntity> = emptyList(),
    val recurring: List<RecurringEntity> = emptyList(),
    val weeklyReviewStreak: Int = 0,
    val reportDays: Int = 0,
    val csvExported: Boolean = false,
    val backupCreated: Boolean = false,
    val securityEnabled: Boolean = false,
    val secretRoomOpened: Boolean = false,
    val today: LocalDate = LocalDate.now(),
    val zone: ZoneId = ZoneId.systemDefault(),
)

object AchievementCatalog {
    const val STREAK_7 = "ach_streak_7"
    const val STREAK_30 = "ach_streak_30"
    const val YEAR_TRACKING = "ach_year_tracking"
    const val WEEKLY_REVIEW_4 = "ach_weekly_review_4"
    const val FIRST_TX = "ach_first_tx"
    const val TX_100 = "ach_tx_100"
    const val TX_500 = "ach_tx_500"
    const val TX_1000 = "ach_tx_1000"
    const val FIRST_RECONCILE = "ach_first_reconcile"
    const val GOAL_1 = "ach_goal_1"
    const val GOAL_3 = "ach_goal_3"
    const val BUDGET_1 = "ach_budget_1"
    const val BUDGET_3 = "ach_budget_3"
    const val CUSHION_3 = "ach_cushion_3"
    const val MINDFUL_7 = "ach_mindful_7"
    const val RECURRING_1 = "ach_recurring_1"
    const val RECURRING_5 = "ach_recurring_5"
    const val VOICE_10 = "ach_voice_10"
    const val VOICE_50 = "ach_voice_50"

    /** Имя значка осталось из пакета; выдаётся за выгрузку CSV: импорта в приложении нет. */
    const val CSV_EXPORT = "ach_csv_import"
    const val BACKUP_1 = "ach_backup_1"
    const val SECURITY_ON = "ach_security_on"
    const val AI_ANALYST_5 = "ach_ai_analyst_5"
    const val SECRET_ROOM = SecretRoomStore.ACHIEVEMENT_ID

    private fun def(id: String, category: AchievementCategory, target: Int) = AchievementDef(id, category, target)

    val ALL: List<AchievementDef> = listOf(
        def(STREAK_7, HABIT, 7), def(STREAK_30, HABIT, 30), def(YEAR_TRACKING, HABIT, 365), def(WEEKLY_REVIEW_4, HABIT, 4),
        def(FIRST_TX, OPERATIONS, 1), def(TX_100, OPERATIONS, 100), def(TX_500, OPERATIONS, 500),
        def(TX_1000, OPERATIONS, 1000), def(FIRST_RECONCILE, OPERATIONS, 1),
        def(GOAL_1, BUDGET_GOALS, 1), def(GOAL_3, BUDGET_GOALS, 3), def(BUDGET_1, BUDGET_GOALS, 1),
        def(BUDGET_3, BUDGET_GOALS, 3), def(CUSHION_3, BUDGET_GOALS, 3), def(MINDFUL_7, BUDGET_GOALS, 7),
        def(RECURRING_1, VOICE_AUTO, 1), def(RECURRING_5, VOICE_AUTO, 5), def(VOICE_10, VOICE_AUTO, 10),
        def(VOICE_50, VOICE_AUTO, 50), def(CSV_EXPORT, VOICE_AUTO, 1),
        def(BACKUP_1, SECURITY, 1), def(SECURITY_ON, SECURITY, 1),
        def(AI_ANALYST_5, AI_SECRETS, 5), def(SECRET_ROOM, AI_SECRETS, 1),
    )
}

object AchievementRules {
    fun evaluate(input: AchievementInput, unlocked: Map<String, Long>): List<AchievementProgress> {
        val zone = input.zone
        val dated = input.transactions.map { it to Instant.ofEpochMilli(it.timestamp).atZone(zone).toLocalDate() }
            .filter { it.second <= input.today }
        val days = dated.mapTo(HashSet()) { it.second }
        val streak = maxConsecutiveDays(days)
        val count = input.transactions.size
        val voice = input.transactions.count { it.source == TxSource.VOICE }
        val goals = input.goals.count { it.goal.deletedAt == null && GoalRules.isReached(it.savedMinor, it.goal.targetMinor) }
        val budgetMonths = budgetKeptStreakMonths(input.budgets, input.transactions, input.today, zone)
        val cushion = positiveNetStreakMonths(input.transactions, input.today, zone)

        fun current(id: String): Int = when (id) {
            AchievementCatalog.STREAK_7, AchievementCatalog.STREAK_30 -> streak
            AchievementCatalog.YEAR_TRACKING -> days.size
            AchievementCatalog.WEEKLY_REVIEW_4 -> input.weeklyReviewStreak
            AchievementCatalog.FIRST_TX, AchievementCatalog.TX_100, AchievementCatalog.TX_500, AchievementCatalog.TX_1000 -> count
            AchievementCatalog.FIRST_RECONCILE -> input.adjustmentsCount
            AchievementCatalog.GOAL_1, AchievementCatalog.GOAL_3 -> goals
            AchievementCatalog.BUDGET_1, AchievementCatalog.BUDGET_3 -> budgetMonths
            AchievementCatalog.CUSHION_3 -> cushion
            AchievementCatalog.MINDFUL_7 -> maxMindfulDaysInMonth(dated)
            AchievementCatalog.RECURRING_1 -> input.recurring.size
            AchievementCatalog.RECURRING_5 -> input.recurring.count { it.isEnabled }
            AchievementCatalog.VOICE_10, AchievementCatalog.VOICE_50 -> voice
            AchievementCatalog.CSV_EXPORT -> if (input.csvExported) 1 else 0
            AchievementCatalog.BACKUP_1 -> if (input.backupCreated) 1 else 0
            AchievementCatalog.SECURITY_ON -> if (input.securityEnabled) 1 else 0
            AchievementCatalog.AI_ANALYST_5 -> input.reportDays
            AchievementCatalog.SECRET_ROOM -> if (input.secretRoomOpened) 1 else 0
            else -> 0
        }
        return AchievementCatalog.ALL.map { AchievementProgress(it, current(it.id), unlocked[it.id]) }
    }

    fun maxConsecutiveDays(days: Set<LocalDate>): Int {
        var best = 0
        var run = 0
        var previous: LocalDate? = null
        for (day in days.sorted()) {
            run = if (previous?.plusDays(1) == day) run + 1 else 1
            best = maxOf(best, run)
            previous = day
        }
        return best
    }

    /** Месяцы подряд (считая с прошлого) в пределах всех лимитов; правила те же, что у реакции Noodle. */
    fun budgetKeptStreakMonths(budgets: List<BudgetEntity>, txs: List<TransactionEntity>, today: LocalDate, zone: ZoneId): Int {
        if (budgets.isEmpty()) return 0
        var streak = 0
        // budgetKept проверяет месяц, предшествующий переданной дате.
        while (streak < 3 && NoodleRules.budgetKept(budgets, txs, today.minusMonths(streak.toLong()), zone) != null) streak++
        return streak
    }

    /** Месяцы подряд (считая с прошлого), где есть расходы и доход больше них. */
    fun positiveNetStreakMonths(txs: List<TransactionEntity>, today: LocalDate, zone: ZoneId): Int {
        val months = txs.groupBy { YearMonth.from(Instant.ofEpochMilli(it.timestamp).atZone(zone)) }
        var month = YearMonth.from(today).minusMonths(1)
        var streak = 0
        while (true) {
            val list = months[month] ?: break
            val income = list.filter { it.type == TxType.INCOME }.sumOf { it.amountMinor }
            val expense = list.filter { it.type == TxType.EXPENSE }.sumOf { it.amountMinor }
            if (expense <= 0 || income <= expense) break
            streak++
            month = month.minusMonths(1)
        }
        return streak
    }

    /** Дни с расходами, среди которых нет «Другого». Дни без расходов не считаются: иначе значок дался бы за бездействие. */
    private fun maxMindfulDaysInMonth(dated: List<Pair<TransactionEntity, LocalDate>>): Int =
        dated.filter { it.first.type == TxType.EXPENSE }
            .groupBy({ it.second }, { it.first.categoryKey })
            .filterValues { keys -> Category.OTHER_EXPENSE.key !in keys }
            .keys
            .groupingBy { YearMonth.from(it) }
            .eachCount()
            .values.maxOrNull() ?: 0

    fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Новая серия недель после просмотра в [today]; [lastWeek] — понедельник прошлой засчитанной недели. */
    fun nextWeeklyStreak(streak: Int, lastWeek: LocalDate?, today: LocalDate): Int = when (lastWeek) {
        weekStart(today) -> streak
        weekStart(today).minusWeeks(1) -> streak + 1
        else -> 1
    }

    /** Серия прерывается, если прошлая неделя пропущена. */
    fun currentWeeklyStreak(streak: Int, lastWeek: LocalDate?, today: LocalDate): Int =
        if (lastWeek != null && lastWeek >= weekStart(today).minusWeeks(1)) streak else 0
}
