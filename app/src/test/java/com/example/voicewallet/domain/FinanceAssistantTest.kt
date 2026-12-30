package com.example.voicewallet.domain

import com.example.voicewallet.data.BudgetEntity
import com.example.voicewallet.data.GoalEntity
import com.example.voicewallet.data.GoalProgress
import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Помощник по отчётам: разбор фраз, контекст, расчёты и предложения изменений. */
class FinanceAssistantTest {
    private val zone = ZoneId.of("Asia/Bishkek")
    private val today = LocalDate.of(2026, 12, 20)
    private val names = mapOf("food" to "Еда Food Тамак", "transport" to "Транспорт Transport", "fun" to "Развлечения Fun")

    private fun parse(s: String, c: DialogContext = DialogContext()) = FinanceParser.parse(s, c)

    private var nextId = 0L
    private fun tx(date: LocalDate, sum: Long, category: String = "food", type: TxType = TxType.EXPENSE) =
        TransactionEntity(++nextId, type, sum * 100, category, "", date.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), 1)

    private fun schedule(title: String, sum: Long, next: LocalDate, type: TxType = TxType.EXPENSE, id: Long = 1) = RecurringEntity(
        id, type, sum * 100, "bills", title, 1, RepeatPeriod.MONTHLY, next.toEpochDay(), next.toEpochDay(), true, 0,
    )

    private fun snapshot(
        txs: List<TransactionEntity> = emptyList(),
        budgets: List<BudgetEntity> = emptyList(),
        goals: List<GoalProgress> = emptyList(),
        schedules: List<RecurringEntity> = emptyList(),
    ) = FinanceSnapshot(today, zone, 1_000_000, setOf(1L), txs, budgets = budgets, goals = goals, schedules = schedules)

    /** Вместо ресурсов: имя фразы и её аргументы. */
    private fun reports(data: FinanceSnapshot) =
        FinanceReports(data, { msg, args -> "${msg.name}(${args.joinToString("|")})" }, { it })

    private fun answer(data: FinanceSnapshot, phrase: String, category: String? = null) =
        reports(data).answer(parse(phrase)!!, category).text

    @Test fun questionsFromTheSpec() {
        val expected = mapOf(
            "Как у меня дела с финансами?" to Topic.OVERVIEW,
            "Почему у меня стало меньше денег?" to Topic.BALANCE_CHANGE,
            "На что уходит больше всего денег?" to Topic.TOP_CATEGORIES,
            "В какой категории расходы выросли?" to Topic.CATEGORY_GROWTH,
            "Сравни мои расходы за последние три месяца" to Topic.TREND,
            "Сравни мои расходы с прошлым месяцем" to Topic.COMPARE,
            "Сколько я трачу на еду в среднем?" to Topic.AVERAGE,
            "Какие бюджеты я уже превысил?" to Topic.BUDGET_OVER,
            "Сколько осталось в моём бюджете на еду?" to Topic.BUDGETS,
            "Хватит ли мне оставшегося бюджета до конца месяца?" to Topic.BUDGET_PACE,
            "Как продвигается моя цель?" to Topic.GOALS,
            "Когда я смогу накопить нужную сумму?" to Topic.GOAL_PLAN,
            "Сколько мне нужно откладывать каждый месяц?" to Topic.GOAL_PLAN,
            "Сколько денег у меня будет к концу месяца?" to Topic.FORECAST,
            "Какой баланс ожидается через три месяца?" to Topic.FORECAST,
            "Хватит ли мне денег до следующей зарплаты?" to Topic.UNTIL_SALARY,
            "Что будет, если я буду тратить на 20% меньше?" to Topic.SCENARIO,
            "Смогу ли я накопить 100 000 сомов за полгода?" to Topic.AFFORD,
            "Какие платежи меня ожидают?" to Topic.PAYMENTS,
            "Сколько я плачу каждый месяц за подписки?" to Topic.PAYMENT_LOAD,
            "Когда следующий платёж за интернет?" to Topic.PAYMENTS,
            "Что-то в последнее время слишком много денег уходит" to Topic.OVERVIEW,
            "Сделай так, чтобы я смог накопить быстрее" to Topic.SAVING_PLAN,
        )
        expected.forEach { (phrase, topic) -> assertEquals(phrase, topic, parse(phrase)?.topic) }
    }

    @Test fun otherLanguages() {
        assertEquals(Topic.OVERVIEW, parse("how am I doing with my finances?")?.topic)
        assertEquals(Topic.BUDGET_OVER, parse("which budgets did I exceed?")?.topic)
        assertEquals(Topic.GOALS, parse("how is my goal going?")?.topic)
        assertEquals(Topic.TOP_CATEGORIES, parse("эмнеге эң көп акча кетет?")?.topic)
        assertEquals(Topic.PAYMENTS, parse("кайсы төлөмдөр күтүп жатат?")?.topic)
    }

    @Test fun actionsFromTheSpec() {
        val cut = parse("Уменьши бюджет на развлечения до 3000 сомов")!!
        assertEquals(Topic.SET_BUDGET, cut.topic)
        assertEquals(300_000L, cut.amountMinor)
        assertEquals("fun", CategoryFinder.find(cut.categoryText!!, names))

        val goal = parse("Создай цель накопить 50 000 сомов")!!
        assertEquals(Topic.CREATE_GOAL, goal.topic)
        assertEquals(5_000_000L, goal.amountMinor)

        val pay = parse("Добавь регулярный платёж 500 сомов за интернет каждый месяц")!!
        assertEquals(Topic.ADD_PAYMENT, pay.topic)
        assertEquals(50_000L, pay.amountMinor)
        assertEquals("интернет", pay.name)
        assertEquals(RepeatPeriod.MONTHLY, pay.repeat)

        assertEquals(Topic.EDIT_PAYMENT, parse("Измени дату следующего платежа")?.topic)
        assertEquals(Topic.DELETE_PAYMENT, parse("удали платеж за интернет")?.topic)
        assertEquals(Topic.DELETE_LAST_TX, parse("удали последнюю операцию")?.topic)
        assertEquals("Спорт".lowercase(), parse("создай категорию Спорт")?.name)
        assertEquals(ReportSection.BUDGETS, parse("открой бюджеты")?.section)
        assertEquals(Period.LAST_MONTH, parse("открой аналитику за прошлый месяц")?.period)
    }

    @Test fun ordinaryOperationsAreNotTaken() {
        listOf(
            "потратил 500 на еду", "такси 200 наличными", "добавь 500 на продукты", "какао 200",
            "переведи 1000 с мбанка на наличные", "получил зарплату 40000", "плюс 250 на мбанк",
            "оплатил подписку 300", "отменил подписку, вернули 500", "убери 100 со счета мбанк", "Сколько я потратил в этом месяце?", "сколько у меня денег",
        ).forEach { assertNull(it, parse(it)) }
    }

    @Test fun followUpsKeepTheSubject() {
        var c = DialogContext().remember(FinanceRequest(Topic.SPENT, Period.THIS_MONTH, "еду"))
        val previous = parse("А в прошлом?", c)!!
        assertEquals(Topic.SPENT, previous.topic)
        assertEquals(Period.LAST_MONTH, previous.period)
        assertEquals("еду", previous.categoryText)

        assertEquals("такси", parse("а на такси?", c)!!.categoryText)
        val scenario = parse("А если я буду меньше тратить на еду?", c)!!
        assertEquals(Topic.SCENARIO, scenario.topic)

        // После изменения «а на такси?» только спрашивает, а не меняет.
        c = DialogContext().remember(FinanceRequest(Topic.SET_BUDGET, categoryText = "еду", amountMinor = 100))
        assertEquals(false, parse("а на такси?", c)!!.topic.changes)
        // Без контекста уточнение ничего не значит.
        assertNull(parse("А в прошлом?"))
    }

    @Test fun answerToAClarifyingQuestion() {
        val c = DialogContext(pending = FinanceRequest(Topic.SET_BUDGET, amountMinor = 300_000))
        val r = parse("на еду", c)!!
        assertEquals(Topic.SET_BUDGET, r.topic)
        assertEquals("еду", r.categoryText)
        assertEquals(300_000L, r.amountMinor)
        assertNull(parse("отмена", c))
    }

    @Test fun emptyDataIsNotInvented() {
        val empty = snapshot()
        assertEquals("NO_DATA()", answer(empty, "как у меня дела с финансами?"))
        assertEquals("NO_BUDGETS()", answer(empty, "какие бюджеты я превысил?"))
        assertEquals("NO_GOALS()", answer(empty, "как продвигается моя цель?"))
        assertEquals("NO_PAYMENTS()", answer(empty, "какие платежи меня ожидают?"))
        assertEquals("NO_SALARY()", answer(empty, "хватит ли денег до зарплаты?"))
        assertEquals("SCENARIO_NO_DATA()", answer(empty, "что если тратить на 20% меньше?"))
        assertTrue(answer(empty, "сколько денег будет к концу месяца?").startsWith("FORECAST_NO_SCHEDULES"))
    }

    @Test fun overviewComparesTheSameDaysOfLastMonth() {
        val data = snapshot(
            listOf(
                tx(LocalDate.of(2026, 11, 1), 100),
                tx(LocalDate.of(2026, 11, 25), 900), // позже 20-го: в сравнение не входит
                tx(LocalDate.of(2026, 12, 5), 300),
            ),
        )
        assertTrue(answer(data, "как мои дела с финансами?").contains("COMPARE_MORE(200|"))
    }

    @Test fun budgetsGoalsAndPayments() {
        val data = snapshot(
            txs = listOf(tx(LocalDate.of(2026, 12, 5), 600)),
            budgets = listOf(BudgetEntity("food", 50_000, 0)),
            goals = listOf(GoalProgress(GoalEntity(1, "Телефон", 4_000_000, 0), 1_000_000)),
            schedules = listOf(schedule("Интернет", 500, today.plusDays(3))),
        )
        assertEquals("OVER(food|100)", answer(data, "какие бюджеты я превысил?"))
        assertEquals("GOAL(Телефон|25|30,000)", answer(data, "сколько осталось накопить на телефон?"))
        assertTrue(answer(data, "когда следующий платеж за интернет?").startsWith("PAYMENTS(Интернет|23.12.2026|500)"))
        assertEquals("PAYMENT_LOAD(500|1)", answer(data, "сколько я плачу в месяц за подписки?"))
    }

    @Test fun changesAreOnlyProposed() {
        val data = snapshot(
            budgets = listOf(BudgetEntity("fun", 500_000, 0)),
            schedules = listOf(schedule("Интернет", 500, today.plusDays(3))),
            goals = listOf(GoalProgress(GoalEntity(1, "Телефон", 4_000_000, 0), 0)),
        )
        fun plan(phrase: String, category: String? = null, name: String? = null) =
            ActionPlanner.plan(parse(phrase)!!, data, reports(data), category, name)

        val budget = (plan("уменьши бюджет на развлечения до 3000", "fun") as Plan.Propose).action
        assertEquals(500_000L, budget.oldAmountMinor)
        assertEquals(300_000L, budget.amountMinor)
        assertEquals(Plan.Clarify(Ask.WHICH_BUDGET), plan("измени бюджет до 3000"))
        assertEquals(Plan.Clarify(Ask.DUPLICATE_PAYMENT), plan("добавь регулярный платеж 500 за интернет"))
        assertEquals(Plan.Clarify(Ask.NO_PAYMENT), plan("удали платеж за netflix"))
        val delete = (plan("удали платеж за интернет") as Plan.Propose).action
        assertTrue(delete.destructive)
        assertEquals(Plan.Clarify(Ask.NO_OPERATION), plan("удали последнюю операцию"))
    }

    @Test fun dayOfMonthInShortMonths() {
        assertEquals(LocalDate.of(2027, 2, 28), ActionPlanner.nextDay(LocalDate.of(2027, 2, 1), 31))
        assertEquals(LocalDate.of(2027, 1, 5), ActionPlanner.nextDay(today, 5))
    }
}
