package com.example.voicewallet.domain

import com.example.voicewallet.data.RecurringEntity
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

class SpendingAnalysisTest {
    private val zone = ZoneId.of("UTC")

    /** Воскресенье. Неделя «последние 7 дней» — с 21 по 27 декабря, предыдущая — с 14 по 20. */
    private val today = LocalDate.of(2026, 12, 27)

    private var nextId = 1L

    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)
    private fun at(date: LocalDate, hour: Int = 12) = date.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    private fun som(n: Long) = n * 100

    private fun exp(date: LocalDate, som: Long, cat: String = "food", note: String = "", account: Long = 1) =
        TransactionEntity(nextId++, TxType.EXPENSE, som * 100, cat, note, at(date), account)

    private fun inc(date: LocalDate, som: Long, cat: String = "salary", note: String = "") =
        TransactionEntity(nextId++, TxType.INCOME, som * 100, cat, note, at(date), 1)

    /** Пять мелких расходов в начале ноября: дают историю, но не попадают ни в одну из недель декабря. */
    private fun base(): List<TransactionEntity> =
        (1..5).map { exp(d(2026, 11, it), 10, "bills") }

    private fun report(
        txs: List<TransactionEntity>,
        schedules: List<RecurringEntity> = emptyList(),
        budgets: Set<String> = emptySet(),
        day: LocalDate = today,
        zoneId: ZoneId = zone,
    ) = SpendingAnalysis.build(txs, schedules, budgets, day, zoneId)

    // ---- пустая и короткая история ----

    @Test fun emptyHistoryGivesNoNumbersAndNoInsights() {
        val r = report(emptyList())
        assertEquals(DataLevel.EMPTY, r.level)
        assertNull(r.week)
        assertNull(r.month)
        assertNull(r.pace)
        assertTrue(r.recurring.isEmpty())
        assertTrue(r.unusual.isEmpty())
        assertFalse(r.hasInsights)
        assertEquals(0, r.historyDays)
    }

    @Test fun futureOperationsAloneCountAsEmpty() {
        val r = report(listOf(exp(today.plusDays(1), 100)))
        assertEquals(DataLevel.EMPTY, r.level)
    }

    @Test fun littleHistoryShowsTotalsButNoConclusions() {
        val r = report(listOf(exp(today, 100), exp(today.minusDays(1), 50), inc(today, 1000)))
        assertEquals(DataLevel.TOO_LITTLE, r.level)
        val week = r.week!!
        assertEquals(som(150), week.current.expenseMinor)
        assertEquals(som(1000), week.current.incomeMinor)
        assertEquals(ComparisonState.HISTORY_TOO_SHORT, week.comparison)
        assertNull(week.previous)
        assertNull(week.expenseChangePercent)
        assertTrue(week.rises.isEmpty())
        assertTrue(r.recurring.isEmpty() && r.unusual.isEmpty() && r.pace == null)
    }

    @Test fun enoughDataNeedsSevenDaysAndFiveExpenses() {
        fun fiveFrom(first: LocalDate) = (0..4).map { exp(first.plusDays(it.toLong()), 10) }
        // Ровно 7 дней и 5 расходов: достаточно.
        assertEquals(DataLevel.ENOUGH, report(fiveFrom(today.minusDays(6))).level)
        // 6 дней: ещё мало.
        assertEquals(DataLevel.TOO_LITTLE, report(fiveFrom(today.minusDays(5))).level)
        // 4 расхода и много дней: мало; доходы расходами не считаются.
        val four = (0..3).map { exp(today.minusDays(30L + it), 10) } + inc(today, 500)
        assertEquals(DataLevel.TOO_LITTLE, report(four).level)
    }

    // ---- сопоставимые периоды ----

    @Test fun weekComparesSevenDaysWithPreviousSevenDays() {
        val txs = base() + listOf(
            exp(d(2026, 12, 21), 1000), exp(d(2026, 12, 27), 500), // текущая неделя
            exp(d(2026, 12, 20), 2000), exp(d(2026, 12, 14), 1000), // предыдущая неделя, её границы
            exp(d(2026, 12, 13), 9999), // за пределами обеих
            exp(d(2026, 12, 28), 7777), // будущее: не учитывается
        )
        val w = report(txs).week!!
        assertEquals(DateSpan(d(2026, 12, 21), d(2026, 12, 27)), w.current.span)
        assertEquals(DateSpan(d(2026, 12, 14), d(2026, 12, 20)), w.previous!!.span)
        assertEquals(som(1500), w.current.expenseMinor)
        assertEquals(som(3000), w.previous!!.expenseMinor)
        assertEquals(ComparisonState.OK, w.comparison)
        assertEquals(-50, w.expenseChangePercent)
        assertEquals(7, w.current.span.days)
        assertEquals(7, w.previous!!.span.days)
    }

    @Test fun monthComparesSameDaysOfPreviousMonthNotTheWholeMonth() {
        val txs = listOf(
            exp(d(2026, 10, 5), 100),
            exp(d(2026, 11, 3), 800), exp(d(2026, 11, 10), 400),
            exp(d(2026, 11, 11), 5000), // после 10-го числа: в сравнение не входит
            exp(d(2026, 12, 3), 1000), exp(d(2026, 12, 10), 500),
        )
        val m = report(txs, day = d(2026, 12, 10)).month!!
        assertEquals(DateSpan(d(2026, 12, 1), d(2026, 12, 10)), m.current.span)
        assertEquals(DateSpan(d(2026, 11, 1), d(2026, 11, 10)), m.previous!!.span)
        assertEquals(som(1500), m.current.expenseMinor)
        assertEquals(som(1200), m.previous!!.expenseMinor)
        assertEquals(25, m.expenseChangePercent)
        assertFalse(m.comparedShorter)
    }

    @Test fun shorterPreviousMonthComparesFirstDaysOfBoth() {
        // Сегодня 30 марта, в феврале 28 дней: сравниваем 1–28 марта с 1–28 февраля.
        val txs = listOf(
            exp(d(2026, 1, 10), 100), exp(d(2026, 1, 20), 100), exp(d(2026, 1, 25), 100),
            exp(d(2026, 2, 5), 600), exp(d(2026, 2, 28), 200),
            exp(d(2026, 3, 5), 1000), exp(d(2026, 3, 29), 700),
        )
        val m = report(txs, day = d(2026, 3, 30)).month!!
        assertTrue(m.comparedShorter)
        assertEquals(som(1700), m.current.expenseMinor) // итог месяца целиком
        assertEquals(DateSpan(d(2026, 3, 1), d(2026, 3, 28)), m.compared.span)
        assertEquals(som(1000), m.compared.expenseMinor)
        assertEquals(DateSpan(d(2026, 2, 1), d(2026, 2, 28)), m.previous!!.span)
        assertEquals(som(800), m.previous!!.expenseMinor)
        assertEquals(25, m.expenseChangePercent)
    }

    @Test fun historyStartingAfterPreviousPeriodGivesNoPercentages() {
        val txs = (20..27).map { exp(d(2026, 12, it), 100) }
        val r = report(txs)
        assertEquals(DataLevel.ENOUGH, r.level)
        for (o in listOf(r.week!!, r.month!!)) {
            assertEquals(ComparisonState.HISTORY_TOO_SHORT, o.comparison)
            assertNull(o.previous)
            assertNull(o.expenseChangePercent)
            assertTrue(o.rises.isEmpty())
        }
        assertEquals(d(2026, 12, 20), r.firstRecordDay)
    }

    @Test fun previousPeriodWithoutExpensesHasNoPercent() {
        val txs = base() + listOf(exp(d(2026, 12, 22), 500), inc(d(2026, 12, 16), 3000))
        val w = report(txs).week!!
        assertEquals(ComparisonState.PREVIOUS_HAS_NO_EXPENSES, w.comparison)
        assertNotNull(w.previous)
        assertEquals(0, w.previous!!.expenseMinor)
        assertNull(w.expenseChangePercent)
        assertTrue(w.rises.isEmpty())
    }

    @Test fun incomeNeverCountsAsExpense() {
        val txs = base() + listOf(inc(d(2026, 12, 22), 50_000), exp(d(2026, 12, 22), 100, "food"))
        val w = report(txs).week!!
        assertEquals(som(100), w.current.expenseMinor)
        assertEquals(som(50_000), w.current.incomeMinor)
        assertEquals(listOf("food"), w.current.byCategory.map { it.categoryKey })
    }

    @Test fun dayBoundariesFollowTheDeviceTimeZone() {
        // 26 декабря 20:00 UTC — это уже 27 декабря 02:00 в Бишкеке (UTC+6).
        val bishkek = ZoneId.of("Asia/Bishkek")
        val tx = TransactionEntity(nextId++, TxType.EXPENSE, som(300), "food", "", d(2026, 12, 26).atTime(20, 0).atZone(zone).toInstant().toEpochMilli(), 1)
        val r = report(listOf(tx), zoneId = bishkek)
        assertEquals(d(2026, 12, 27), r.firstRecordDay)
        assertEquals(1, r.historyDays)
    }

    // ---- рост по категориям ----

    private fun weekWith(prev: List<TransactionEntity>, cur: List<TransactionEntity>, budgets: Set<String> = emptySet()) =
        report(base() + prev + cur, budgets = budgets).week!!

    private fun inPrev(som: Long, cat: String = "food") = exp(d(2026, 12, 16), som, cat)
    private fun inCur(som: Long, cat: String = "food") = exp(d(2026, 12, 23), som, cat)

    @Test fun growthIsFlaggedAtExactlyThirtyPercent() {
        val w = weekWith(listOf(inPrev(5000), inPrev(5000)), listOf(inCur(4000), inCur(4000), inCur(5000)))
        val c = w.rises.single().change
        assertEquals("food", c.categoryKey)
        assertEquals(ChangeKind.GROWTH, c.kind)
        assertEquals(30, c.percent)
        assertEquals(som(13_000), c.currentMinor)
        assertEquals(som(10_000), c.previousMinor)
        assertEquals(3, c.currentCount)
        assertEquals(2, c.previousCount)
        assertEquals(som(5000), c.largest.amountMinor)
    }

    @Test fun growthJustBelowThirtyPercentIsIgnored() {
        val w = weekWith(listOf(inPrev(5000), inPrev(5000)), listOf(inCur(4000), inCur(4000), inCur(4999)))
        assertTrue(w.rises.isEmpty())
    }

    @Test fun smallAbsoluteGrowthIsIgnoredEvenWhenPercentIsHuge() {
        // 200 -> 400 сомов: +100%, но всего +200 сомов, меньше порога в 500.
        val w = weekWith(listOf(inPrev(100), inPrev(100)), listOf(inCur(200), inCur(200)))
        assertTrue(w.rises.isEmpty())
    }

    @Test fun growthSmallComparedToAllPreviousSpendingIsIgnored() {
        // +500 сомов (порог достигнут), но прошлые расходы 21 000: 5% от них — 1 050.
        val prev = listOf(inPrev(500), inPrev(500), inPrev(20_000, "home"))
        val cur = listOf(inCur(750), inCur(750), inCur(20_000, "home"))
        assertTrue(weekWith(prev, cur).rises.isEmpty())
    }

    @Test fun categoryAbsentBeforeIsMarkedNew() {
        val prev = listOf(inPrev(1000, "food"), inPrev(1000, "food"))
        val cur = listOf(inCur(1000, "fun"), inCur(1000, "fun"), inCur(1000, "fun"))
        val c = weekWith(prev, cur).rises.single().change
        assertEquals("fun", c.categoryKey)
        assertEquals(ChangeKind.NEW, c.kind)
        assertNull(c.percent)
        assertEquals(0, c.previousMinor)
        assertEquals(0, c.previousCount)
    }

    @Test fun growthFromOnePurchaseIsMarkedOneOff() {
        val c = weekWith(listOf(inPrev(1000)), listOf(inCur(5000), inCur(500))).rises.single().change
        assertEquals(ChangeKind.ONE_OFF, c.kind)
        assertEquals(som(5000), c.largest.amountMinor)
    }

    @Test fun onlyThreeLargestRisesAreShownBiggestFirst() {
        val prev = listOf("food", "home", "fun", "health").flatMap { listOf(inPrev(500, it), inPrev(500, it)) }
        val cur = listOf("food" to 1500L, "home" to 1400L, "fun" to 1300L, "health" to 1200L)
            .flatMap { (cat, each) -> listOf(inCur(each, cat), inCur(each, cat)) }
        val rises = weekWith(prev, cur).rises
        assertEquals(listOf("food", "home", "fun"), rises.map { it.change.categoryKey })
        assertTrue(rises.zipWithNext().all { (a, b) -> a.change.deltaMinor >= b.change.deltaMinor })
    }

    @Test fun risesCarryTheSpansTheyAreBuiltFrom() {
        val r = weekWith(listOf(inPrev(5000), inPrev(5000)), listOf(inCur(4000), inCur(4000), inCur(5000))).rises.single()
        assertEquals(DateSpan(d(2026, 12, 21), d(2026, 12, 27)), r.currentSpan)
        assertEquals(DateSpan(d(2026, 12, 14), d(2026, 12, 20)), r.previousSpan)
        assertEquals(OverviewScope.WEEK, r.scope)
    }

    // ---- ориентир лимита ----

    private fun monthlyFood(): List<TransactionEntity> = listOf(
        exp(d(2026, 8, 1), 10, "bills"),
        exp(d(2026, 9, 3), 3000), exp(d(2026, 10, 3), 3300), exp(d(2026, 11, 3), 3600),
    )

    private val foodRise = listOf(inPrev(500), inPrev(500)) + listOf(inCur(1500), inCur(1500))

    @Test fun budgetHintAveragesLastFullMonthsAndRoundsToHundredSom() {
        val txs = monthlyFood() + foodRise
        val s = report(txs).week!!.rises.single().budgetSuggestion!!
        assertEquals(som(3300), s.limitMinor)
        assertEquals(listOf(som(3000), som(3300), som(3600)), s.months.map { it.amountMinor })
    }

    @Test fun budgetHintIsSkippedWhenLimitAlreadyExists() {
        val txs = monthlyFood() + foodRise
        val rises = report(txs, budgets = setOf("food")).week!!.rises
        assertNull(rises.single().budgetSuggestion)
    }

    @Test fun budgetHintNeedsTwoFullMonthsOfHistory() {
        // История с середины ноября: полных месяцев до декабря нет совсем.
        val txs = base().map { it.copy(timestamp = it.timestamp + 14L * 24 * 3600 * 1000) } + foodRise
        val rises = report(txs).week!!.rises
        assertTrue(rises.isNotEmpty())
        assertNull(rises.single().budgetSuggestion)
    }

    // ---- повторяющиеся платежи ----

    private fun filler() = listOf(
        exp(d(2026, 12, 1), 40, "transport", "такси"),
        exp(d(2026, 12, 2), 30, "food", "хлеб"),
    )

    private fun netflix(vararg dates: LocalDate, amount: Long = 599, note: String = "Netflix") =
        dates.map { exp(it, amount, "fun", note) }

    private val monthlyDates = arrayOf(d(2026, 9, 5), d(2026, 10, 5), d(2026, 11, 5), d(2026, 12, 5))

    @Test fun monthlyPaymentIsDetectedWithItsEvidence() {
        val r = report(netflix(*monthlyDates) + filler())
        val p = r.recurring.single().payment
        assertEquals(RepeatPeriod.MONTHLY, p.period)
        assertEquals("Netflix", p.note)
        assertEquals("fun", p.categoryKey)
        assertEquals(som(599), p.typicalMinor)
        assertEquals(4, p.occurrences.size)
        assertEquals(d(2027, 1, 5), p.nextExpected)
        assertFalse(p.alreadyScheduled)
    }

    @Test fun weeklyPaymentIsDetected() {
        val weekly = listOf(d(2026, 11, 30), d(2026, 12, 7), d(2026, 12, 14), d(2026, 12, 21)).map { exp(it, 300, "health", "Спортзал") }
        val p = report(weekly + base()).recurring.single().payment
        assertEquals(RepeatPeriod.WEEKLY, p.period)
        assertEquals(d(2026, 12, 28), p.nextExpected)
    }

    @Test fun notesAreGroupedIgnoringCaseAndPunctuation() {
        val txs = listOf(
            exp(d(2026, 10, 5), 599, "fun", "Netflix"), exp(d(2026, 11, 5), 599, "fun", " netflix "),
            exp(d(2026, 12, 5), 599, "fun", "NETFLIX."),
        ) + base()
        assertEquals(1, report(txs).recurring.size)
    }

    @Test fun twoOccurrencesAreNotEnough() {
        assertTrue(report(netflix(d(2026, 11, 5), d(2026, 12, 5)) + base()).recurring.isEmpty())
    }

    @Test fun irregularStepIsNotRecurring() {
        val txs = netflix(d(2026, 9, 5), d(2026, 10, 25), d(2026, 12, 5)) + base()
        assertTrue(report(txs).recurring.isEmpty())
    }

    @Test fun amountOutsideToleranceIsNotRecurring() {
        val txs = netflix(d(2026, 9, 5), d(2026, 10, 5), d(2026, 11, 5), amount = 599) +
            netflix(d(2026, 12, 5), amount = 900) + base()
        assertTrue(report(txs).recurring.isEmpty())
    }

    @Test fun amountWithinToleranceIsStillRecurring() {
        val txs = netflix(d(2026, 10, 5), amount = 590) + netflix(d(2026, 11, 5), amount = 600) +
            netflix(d(2026, 12, 5), amount = 640) + base()
        assertEquals(600L * 100, report(txs).recurring.single().payment.typicalMinor)
    }

    @Test fun paymentThatStoppedLongAgoIsNotShown() {
        val txs = netflix(d(2026, 5, 5), d(2026, 6, 5), d(2026, 7, 5), d(2026, 8, 5)) + base()
        assertTrue(report(txs).recurring.isEmpty())
    }

    @Test fun twoPaymentsOnTheSameDayAreNotARegularSchedule() {
        val txs = listOf(d(2026, 10, 5), d(2026, 11, 5), d(2026, 11, 5), d(2026, 12, 5)).map { exp(it, 599, "fun", "Netflix") } + base()
        assertTrue(report(txs).recurring.isEmpty())
    }

    @Test fun blankNotesAndIncomeAreNeverRecurringPayments() {
        val blank = listOf(d(2026, 10, 5), d(2026, 11, 5), d(2026, 12, 5)).map { exp(it, 599, "fun", "") }
        val salary = listOf(d(2026, 10, 5), d(2026, 11, 5), d(2026, 12, 5)).map { inc(it, 50_000, "salary", "Зарплата") }
        assertTrue(report(blank + salary + base()).recurring.isEmpty())
    }

    private fun schedule(title: String, cat: String, amountSom: Long, period: RepeatPeriod = RepeatPeriod.MONTHLY) = RecurringEntity(
        id = 1, type = TxType.EXPENSE, amountMinor = som(amountSom), categoryKey = cat, title = title, accountId = 1,
        period = period, anchorDay = d(2026, 12, 5).toEpochDay(), nextDay = d(2027, 1, 5).toEpochDay(), isEnabled = true, createdAt = 0,
    )

    @Test fun paymentAlreadyInPlansIsMarked() {
        val txs = netflix(*monthlyDates) + filler()
        assertTrue(report(txs, listOf(schedule("Подписка", "fun", 600))).recurring.single().payment.alreadyScheduled)
        // По названию — даже если сумма в плане другая.
        assertTrue(report(txs, listOf(schedule("netflix", "bills", 1))).recurring.single().payment.alreadyScheduled)
        // Другой период или другая категория и сумма — не то же самое.
        assertFalse(report(txs, listOf(schedule("Подписка", "fun", 600, RepeatPeriod.WEEKLY))).recurring.single().payment.alreadyScheduled)
        assertFalse(report(txs, listOf(schedule("Другое", "home", 5000))).recurring.single().payment.alreadyScheduled)
    }

    @Test fun recurringPaymentFallingIntoOneWeekIsNotARise() {
        val txs = netflix(d(2026, 9, 25), d(2026, 10, 25), d(2026, 11, 25), d(2026, 12, 25)) + base()
        val r = report(txs)
        assertEquals(1, r.recurring.size)
        assertTrue(r.week!!.rises.isEmpty())
    }

    @Test fun realGrowthNextToARecurringPaymentIsStillShown() {
        val txs = netflix(d(2026, 9, 25), d(2026, 10, 25), d(2026, 11, 25), d(2026, 12, 25)) + base() +
            listOf(exp(d(2026, 12, 16), 100, "food"), exp(d(2026, 12, 22), 700, "fun", "кино"), exp(d(2026, 12, 23), 800, "fun", "театр"))
        val c = report(txs).week!!.rises.single().change
        assertEquals("fun", c.categoryKey)
        assertEquals(som(2099), c.currentMinor)
    }

    // ---- необычные расходы ----

    private fun coffees(count: Int, each: Long = 200) = (1..count).map { exp(d(2026, 11, it), each, "fun") }

    @Test fun unusuallyLargeExpenseIsFlaggedWithItsBaseline() {
        // В ноябре такой же крупный расход уже был, поэтому рост месяца не «разовая покупка».
        val txs = coffees(6) + exp(d(2026, 11, 20), 5000, "fun") + exp(d(2026, 12, 5), 5000, "fun")
        val u = report(txs).unusual.single()
        assertEquals(som(5000), u.tx.amountMinor)
        assertEquals(at(d(2026, 12, 5)), u.tx.timestamp)
        assertEquals(som(200), u.typicalMinor)
        assertEquals(7, u.samples)
    }

    @Test fun unusualNeedsEnoughEarlierExpensesAndEnoughSize() {
        // 4 прошлых расхода — мало.
        assertTrue(report(coffees(4) + exp(d(2026, 12, 5), 5000, "fun")).unusual.isEmpty())
        // Крупнее в 9 раз, но меньше 1000 сомов.
        assertTrue(report(coffees(6, 100) + exp(d(2026, 12, 5), 900, "fun")).unusual.isEmpty())
        // Больше 1000 сомов, но меньше чем в 3 раза.
        assertTrue(report(coffees(6, 400) + exp(d(2026, 12, 5), 1100, "fun")).unusual.isEmpty())
    }

    @Test fun oneOffPurchaseIsReportedOnceNotTwice() {
        val r = report(coffees(6) + exp(d(2026, 12, 5), 5000, "fun"))
        val rise = r.month!!.rises.single()
        assertEquals(ChangeKind.ONE_OFF, rise.change.kind)
        assertTrue(r.unusual.isEmpty())
    }

    // ---- темп месяца ----

    private fun decemberSpending() = listOf(1, 2, 4, 6, 8).map { exp(d(2026, 12, it), 1000) }

    @Test fun paceExtrapolatesWithoutPretendingToBeExact() {
        val p = report(decemberSpending(), day = d(2026, 12, 10)).pace!!
        assertEquals(som(5000), p.spentMinor)
        assertEquals(10, p.elapsedDays)
        assertEquals(31, p.daysInMonth)
        assertEquals(5, p.expenseCount)
        assertEquals(som(5000) * 31 / 10, p.projectedMinor)
        assertNull(p.previousMonthMinor) // история началась в декабре: прошлого месяца нет
    }

    @Test fun paceShowsPreviousMonthOnlyWhenHistoryCoversIt() {
        val txs = decemberSpending() + exp(d(2026, 11, 1), 700) + exp(d(2026, 11, 20), 300)
        assertEquals(som(1000), report(txs, day = d(2026, 12, 10)).pace!!.previousMonthMinor)
    }

    @Test fun paceIsAbsentEarlyInMonthOnLastDayOrWithPartialMonthHistory() {
        assertNull(report(decemberSpending(), day = d(2026, 12, 6)).pace) // 6-й день
        assertNull(report(decemberSpending(), day = d(2026, 12, 31)).pace) // месяц закончился
        // Запись началась 3 декабря: темп считался бы с неполного месяца.
        val late = listOf(3, 4, 5, 6, 8).map { exp(d(2026, 12, it), 1000) }
        assertNull(report(late, day = d(2026, 12, 10)).pace)
        // Меньше пяти расходов.
        assertNull(report(decemberSpending().take(4) + inc(d(2026, 12, 9), 100), day = d(2026, 12, 10)).pace)
    }

    @Test fun plainHistoryWithoutChangesHasNoInsights() {
        val steady = (0 until 8).flatMap { week ->
            listOf(exp(today.minusDays(week * 7L + 1), 300, "food"), exp(today.minusDays(week * 7L + 3), 200, "transport"))
        }
        val r = report(steady)
        assertEquals(DataLevel.ENOUGH, r.level)
        assertTrue(r.week!!.rises.isEmpty())
        assertTrue(r.unusual.isEmpty())
        assertTrue(r.recurring.isEmpty())
    }
}
