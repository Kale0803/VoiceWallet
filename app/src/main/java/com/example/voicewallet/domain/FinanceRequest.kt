package com.example.voicewallet.domain

import com.example.voicewallet.data.RepeatPeriod

/** Раздел «Отчётов», который можно открыть из помощника. */
enum class ReportSection { OVERVIEW, ANALYTICS, BUDGETS, GOALS, FORECAST, PAYMENTS }

/** О чём спросили или что попросили сделать. [changes] — меняет данные и требует подтверждения. */
enum class Topic(val section: ReportSection, val changes: Boolean = false) {
    OVERVIEW(ReportSection.OVERVIEW),
    BALANCE_CHANGE(ReportSection.OVERVIEW),
    SPENT(ReportSection.ANALYTICS),
    INCOME(ReportSection.ANALYTICS),
    TOP_CATEGORIES(ReportSection.ANALYTICS),
    CATEGORY_GROWTH(ReportSection.ANALYTICS),
    COMPARE(ReportSection.ANALYTICS),
    TREND(ReportSection.ANALYTICS),
    AVERAGE(ReportSection.ANALYTICS),
    PATTERNS(ReportSection.ANALYTICS),
    BUDGETS(ReportSection.BUDGETS),
    BUDGET_OVER(ReportSection.BUDGETS),
    BUDGET_PACE(ReportSection.BUDGETS),
    GOALS(ReportSection.GOALS),
    GOAL_PLAN(ReportSection.GOALS),
    SAVING_PLAN(ReportSection.GOALS),
    AFFORD(ReportSection.GOALS),
    FORECAST(ReportSection.FORECAST),
    UNTIL_SALARY(ReportSection.FORECAST),
    SCENARIO(ReportSection.FORECAST),
    PAYMENTS(ReportSection.PAYMENTS),
    PAYMENT_LOAD(ReportSection.PAYMENTS),
    OPEN(ReportSection.OVERVIEW),

    SET_BUDGET(ReportSection.BUDGETS, true),
    DELETE_BUDGET(ReportSection.BUDGETS, true),
    CREATE_GOAL(ReportSection.GOALS, true),
    EDIT_GOAL(ReportSection.GOALS, true),
    ADD_PAYMENT(ReportSection.PAYMENTS, true),
    EDIT_PAYMENT(ReportSection.PAYMENTS, true),
    DELETE_PAYMENT(ReportSection.PAYMENTS, true),
    CREATE_CATEGORY(ReportSection.ANALYTICS, true),
    EDIT_LAST_TX(ReportSection.OVERVIEW, true),
    DELETE_LAST_TX(ReportSection.OVERVIEW, true),
}

/** Разобранный запрос. Всё, чего пользователь не называл, остаётся null. */
data class FinanceRequest(
    val topic: Topic,
    val period: Period? = null,
    val categoryText: String? = null,
    val amountMinor: Long? = null,
    /** Для сценария: на сколько процентов тратить меньше (отрицательное — больше). */
    val percent: Int? = null,
    /** Название цели, платежа или новой категории. */
    val name: String? = null,
    val months: Int? = null,
    val dayOfMonth: Int? = null,
    val repeat: RepeatPeriod? = null,
    val section: ReportSection? = null,
) {
    val target: ReportSection get() = section ?: topic.section
}

/**
 * Память текущего разговора: только тема и параметры последнего вопроса. Живёт в оперативной памяти,
 * сбрасывается вместе с чатом и наружу не передаётся. Сумм из базы здесь нет.
 */
data class DialogContext(
    val last: FinanceRequest? = null,
    /** Просьба, по которой помощник переспросил и ждёт ответа («какой бюджет?»). */
    val pending: FinanceRequest? = null,
) {
    /** Изменения не наследуются: «а на еду?» после «уменьши бюджет» не должно снова что-то менять. */
    fun remember(r: FinanceRequest): DialogContext =
        DialogContext(if (r.topic.changes) r.copy(topic = r.topic.readOnly(), amountMinor = null) else r)

    private fun Topic.readOnly(): Topic = when (section) {
        ReportSection.BUDGETS -> Topic.BUDGETS
        ReportSection.GOALS -> Topic.GOALS
        ReportSection.PAYMENTS -> Topic.PAYMENTS
        ReportSection.ANALYTICS -> Topic.TOP_CATEGORIES
        else -> Topic.OVERVIEW
    }
}
