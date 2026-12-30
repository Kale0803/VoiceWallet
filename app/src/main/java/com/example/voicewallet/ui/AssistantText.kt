package com.example.voicewallet.ui

import com.example.voicewallet.R
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.domain.Ask
import com.example.voicewallet.domain.Msg
import com.example.voicewallet.domain.ReportSection
import com.example.voicewallet.domain.Topic

/** Связь ответов помощника с ресурсами. Явные ссылки: иначе R8 выбросил бы строки. */
object AssistantText {
    fun resource(msg: Msg): Int = when (msg) {
        Msg.NO_DATA -> R.string.as_m_no_data
        Msg.OVERVIEW -> R.string.as_m_overview
        Msg.COMPARE_MORE -> R.string.as_m_compare_more
        Msg.COMPARE_LESS -> R.string.as_m_compare_less
        Msg.COMPARE_SAME -> R.string.as_m_compare_same
        Msg.COMPARE_NONE -> R.string.as_m_compare_none
        Msg.TOP_CATEGORIES -> R.string.as_m_top_categories
        Msg.BALANCE_CHANGE -> R.string.as_m_balance_change
        Msg.BALANCE_PARTS -> R.string.as_m_balance_parts
        Msg.GROWTH -> R.string.as_m_growth
        Msg.NO_GROWTH -> R.string.as_m_no_growth
        Msg.TREND -> R.string.as_m_trend
        Msg.AVERAGE -> R.string.as_m_average
        Msg.AVERAGE_SHORT -> R.string.as_m_average_short
        Msg.PATTERN_REPEAT -> R.string.as_m_pattern_repeat
        Msg.PATTERN_UNUSUAL -> R.string.as_m_pattern_unusual
        Msg.NO_PATTERNS -> R.string.as_m_no_patterns
        Msg.NO_BUDGETS -> R.string.as_m_no_budgets
        Msg.NO_BUDGET_FOR -> R.string.as_m_no_budget_for
        Msg.BUDGETS -> R.string.as_m_budgets
        Msg.BUDGET_ONE -> R.string.as_m_budget_one
        Msg.NONE_OVER -> R.string.as_m_none_over
        Msg.OVER -> R.string.as_m_over
        Msg.PACE_OK -> R.string.as_m_pace_ok
        Msg.PACE_RISK -> R.string.as_m_pace_risk
        Msg.PACE_EARLY -> R.string.as_m_pace_early
        Msg.NO_GOALS -> R.string.as_m_no_goals
        Msg.GOAL -> R.string.as_m_goal
        Msg.GOAL_DONE -> R.string.as_m_goal_done
        Msg.GOAL_MONTHLY -> R.string.as_m_goal_monthly
        Msg.GOAL_ETA -> R.string.as_m_goal_eta
        Msg.GOAL_NO_PACE -> R.string.as_m_goal_no_pace
        Msg.CAPACITY -> R.string.as_m_capacity
        Msg.NO_CAPACITY -> R.string.as_m_no_capacity
        Msg.PLAN_CUT -> R.string.as_m_plan_cut
        Msg.AFFORD_YES -> R.string.as_m_afford_yes
        Msg.AFFORD_NO -> R.string.as_m_afford_no
        Msg.FORECAST_ESTIMATE -> R.string.as_m_forecast_estimate
        Msg.FORECAST_NO_SCHEDULES -> R.string.as_m_forecast_no_schedules
        Msg.FORECAST_OTHER -> R.string.as_m_forecast_other
        Msg.FORECAST_NO_HISTORY -> R.string.as_m_forecast_no_history
        Msg.FORECAST_NEGATIVE -> R.string.as_m_forecast_negative
        Msg.FORECAST_OVERDUE -> R.string.as_m_forecast_overdue
        Msg.NO_SALARY -> R.string.as_m_no_salary
        Msg.UNTIL_SALARY -> R.string.as_m_until_salary
        Msg.SCENARIO -> R.string.as_m_scenario
        Msg.SCENARIO_NO_DATA -> R.string.as_m_scenario_no_data
        Msg.NO_PAYMENTS -> R.string.as_m_no_payments
        Msg.PAYMENTS -> R.string.as_m_payments
        Msg.PAYMENT_LOAD -> R.string.as_m_payment_load
        Msg.PAYMENT_OVERDUE -> R.string.as_m_payment_overdue
        Msg.PAYMENT_CHANGED -> R.string.as_m_payment_changed
        Msg.ALL_EXPENSES -> R.string.as_m_all_expenses
        Msg.ROW_INCOME -> R.string.as_m_row_income
        Msg.ROW_EXPENSE -> R.string.as_m_row_expense
        Msg.ROW_BALANCE -> R.string.as_m_row_balance
        Msg.ROW_GOALS -> R.string.as_m_row_goals
        Msg.ROW_ADJUSTMENTS -> R.string.as_m_row_adjustments
    }

    fun question(ask: Ask): Int = when (ask) {
        Ask.WHICH_BUDGET -> R.string.as_q_which_budget
        Ask.NO_BUDGET -> R.string.as_q_no_budget
        Ask.WHICH_GOAL -> R.string.as_q_which_goal
        Ask.NO_GOAL -> R.string.as_q_no_goal
        Ask.DUPLICATE_GOAL -> R.string.as_q_duplicate_goal
        Ask.WHICH_PAYMENT -> R.string.as_q_which_payment
        Ask.NO_PAYMENT -> R.string.as_q_no_payment
        Ask.DUPLICATE_PAYMENT -> R.string.as_q_duplicate_payment
        Ask.CATEGORY_NAME -> R.string.as_q_category_name
        Ask.NO_OPERATION -> R.string.as_q_no_operation
    }

    /** На эти вопросы ждём короткий ответ. */
    val awaitsAnswer = setOf(Ask.WHICH_BUDGET, Ask.WHICH_GOAL, Ask.WHICH_PAYMENT, Ask.CATEGORY_NAME)

    fun title(section: ReportSection): Int = when (section) {
        ReportSection.OVERVIEW -> R.string.overview_title
        ReportSection.ANALYTICS -> R.string.analytics_title
        ReportSection.BUDGETS -> R.string.budgets_title
        ReportSection.GOALS -> R.string.goals_title
        ReportSection.FORECAST -> R.string.fc_title
        ReportSection.PAYMENTS -> R.string.rp_title
    }

    fun title(topic: Topic): Int = when (topic) {
        Topic.SET_BUDGET -> R.string.as_set_budget
        Topic.DELETE_BUDGET -> R.string.as_delete_budget
        Topic.CREATE_GOAL -> R.string.as_create_goal
        Topic.EDIT_GOAL -> R.string.as_edit_goal
        Topic.ADD_PAYMENT -> R.string.as_add_payment
        Topic.EDIT_PAYMENT -> R.string.as_edit_payment
        Topic.DELETE_PAYMENT -> R.string.as_delete_payment
        Topic.CREATE_CATEGORY -> R.string.as_create_category
        Topic.DELETE_LAST_TX -> R.string.as_delete_tx
        else -> title(topic.section)
    }

    fun repeat(period: RepeatPeriod): Int = when (period) {
        RepeatPeriod.ONCE -> R.string.as_once
        RepeatPeriod.DAILY -> R.string.as_daily
        RepeatPeriod.WEEKLY -> R.string.as_weekly
        RepeatPeriod.MONTHLY -> R.string.as_monthly
        RepeatPeriod.YEARLY -> R.string.as_yearly
    }
}
