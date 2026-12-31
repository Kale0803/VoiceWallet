package com.example.voicewallet.domain

import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import java.time.LocalDate

/**
 * Предложенное изменение. Ничего не меняет само: пользователь видит его в форме, может поправить
 * и подтверждает кнопкой. Поля old* — то, что было на момент предложения: перед записью они сверяются с базой.
 */
data class ActionProposal(
    val topic: Topic,
    val amountMinor: Long? = null,
    val name: String = "",
    val categoryKey: String? = null,
    val goalId: Long = 0,
    val accountId: Long = 0,
    val date: LocalDate? = null,
    val repeat: RepeatPeriod = RepeatPeriod.MONTHLY,
    val type: TxType = TxType.EXPENSE,
    val oldAmountMinor: Long? = null,
    val oldSchedule: RecurringEntity? = null,
    val oldTransaction: TransactionEntity? = null,
) {
    val destructive: Boolean get() = topic == Topic.DELETE_BUDGET || topic == Topic.DELETE_PAYMENT || topic == Topic.DELETE_LAST_TX
}

/** Чего не хватает, чтобы предложить изменение. */
enum class Ask { WHICH_BUDGET, NO_BUDGET, WHICH_GOAL, NO_GOAL, DUPLICATE_GOAL, WHICH_PAYMENT, NO_PAYMENT, DUPLICATE_PAYMENT, CATEGORY_NAME, NO_OPERATION }

sealed interface Plan {
    data class Propose(val action: ActionProposal) : Plan
    data class Clarify(val ask: Ask) : Plan
}

object ActionPlanner {
    /**
     * @param category категория, найденная по фразе (или из предыдущего вопроса).
     * @param contextName цель или платёж из предыдущего вопроса.
     */
    fun plan(r: FinanceRequest, data: FinanceSnapshot, reports: FinanceReports, category: String?, contextName: String?): Plan {
        fun ask(a: Ask) = Plan.Clarify(a)
        fun propose(a: ActionProposal) = Plan.Propose(a)
        val name = r.name ?: contextName
        return when (r.topic) {
            Topic.SET_BUDGET -> {
                val key = category ?: return ask(Ask.WHICH_BUDGET)
                val old = data.budgets.firstOrNull { it.categoryId == key }?.limitMinor
                propose(ActionProposal(r.topic, r.amountMinor, categoryKey = key, oldAmountMinor = old))
            }
            Topic.DELETE_BUDGET -> {
                val key = category ?: return ask(Ask.WHICH_BUDGET)
                val old = data.budgets.firstOrNull { it.categoryId == key } ?: return ask(Ask.NO_BUDGET)
                propose(ActionProposal(r.topic, categoryKey = key, oldAmountMinor = old.limitMinor))
            }
            Topic.CREATE_GOAL -> {
                val title = r.name.orEmpty().replaceFirstChar(Char::uppercase)
                if (title.isNotEmpty() && data.goals.any { it.goal.name.equals(title, ignoreCase = true) }) return ask(Ask.DUPLICATE_GOAL)
                propose(ActionProposal(r.topic, r.amountMinor, name = title))
            }
            Topic.EDIT_GOAL -> {
                if (data.goals.isEmpty()) return ask(Ask.NO_GOAL)
                val goal = reports.matchGoals(name).singleOrNull() ?: return ask(Ask.WHICH_GOAL)
                propose(ActionProposal(r.topic, r.amountMinor, goal.goal.name, goalId = goal.goal.id, oldAmountMinor = goal.goal.targetMinor))
            }
            Topic.ADD_PAYMENT -> {
                val title = r.name.orEmpty().replaceFirstChar(Char::uppercase)
                if (title.isNotEmpty() && data.schedules.any { it.title.equals(title, ignoreCase = true) && it.period == (r.repeat ?: RepeatPeriod.MONTHLY) }) {
                    return ask(Ask.DUPLICATE_PAYMENT)
                }
                propose(
                    ActionProposal(
                        r.topic, r.amountMinor, title, categoryKey = category ?: "bills",
                        accountId = data.activeAccounts.singleOrNull() ?: 0,
                        date = r.dayOfMonth?.let { nextDay(data.today, it) } ?: data.today,
                        repeat = r.repeat ?: RepeatPeriod.MONTHLY,
                    ),
                )
            }
            Topic.EDIT_PAYMENT, Topic.DELETE_PAYMENT -> {
                if (data.schedules.isEmpty()) return ask(Ask.NO_PAYMENT)
                val found = reports.matchPayments(name)
                if (name != null && found.isEmpty()) return ask(Ask.NO_PAYMENT)
                val s = found.singleOrNull() ?: return ask(Ask.WHICH_PAYMENT)
                val date = LocalDate.ofEpochDay(s.nextDay)
                propose(
                    ActionProposal(
                        r.topic, r.amountMinor ?: s.amountMinor, s.title, categoryKey = s.categoryKey, accountId = s.accountId,
                        date = r.dayOfMonth?.let { nextDay(data.today, it) } ?: date, repeat = s.period, type = s.type,
                        oldAmountMinor = s.amountMinor, oldSchedule = s,
                    ),
                )
            }
            Topic.CREATE_CATEGORY -> {
                val title = r.name ?: return ask(Ask.CATEGORY_NAME)
                propose(ActionProposal(r.topic, name = title.replaceFirstChar(Char::uppercase)))
            }
            Topic.EDIT_LAST_TX, Topic.DELETE_LAST_TX -> {
                // «Последняя» — та, что добавлена последней, а не с самой поздней датой.
                val tx = data.transactions.maxByOrNull { it.id } ?: return ask(Ask.NO_OPERATION)
                propose(ActionProposal(r.topic, r.amountMinor, tx.note, categoryKey = tx.categoryKey, oldAmountMinor = tx.amountMinor, oldTransaction = tx))
            }
            else -> error("not a change: ${r.topic}")
        }
    }

    /** Ближайшее такое число месяца не раньше сегодня; 31-е в коротком месяце — его последний день. */
    fun nextDay(today: LocalDate, day: Int): LocalDate {
        val here = today.withDayOfMonth(minOf(day, today.lengthOfMonth()))
        if (!here.isBefore(today)) return here
        val next = today.plusMonths(1)
        return next.withDayOfMonth(minOf(day, next.lengthOfMonth()))
    }
}
