package com.example.voicewallet.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class CardLiveTest {
    private fun pulse(income: Long, expense: Long) = CardLiveRules.pulse(income, expense)

    @Test fun pulseUsesTwelvePercentThreshold() {
        assertEquals(MonthPulse.NO_DATA, pulse(0, 0))
        assertEquals(MonthPulse.GOOD, pulse(100, 0))
        assertEquals(MonthPulse.OVERSPENT, pulse(0, 100))
        assertEquals(MonthPulse.BALANCED, pulse(112, 100))
        assertEquals(MonthPulse.GOOD, pulse(113, 100))
        assertEquals(MonthPulse.BALANCED, pulse(100, 112))
        assertEquals(MonthPulse.OVERSPENT, pulse(100, 113))
    }

    @Test fun leftPercentStaysInRange() {
        assertEquals(75, CardLiveRules.leftPercent(100, 25))
        assertEquals(0, CardLiveRules.leftPercent(100, 250))
        assertEquals(0, CardLiveRules.leftPercent(0, 10))
        assertEquals(50, CardLiveRules.leftPercent(0, 0))
    }

    @Test fun streakSurvivesUntilAWholeDayIsMissed() {
        val today = LocalDate.of(2026, 12, 29)
        val days = setOf(today.minusDays(1), today.minusDays(2), today.minusDays(4))
        assertEquals(2, CardLiveRules.streak(days, today))
        assertEquals(3, CardLiveRules.streak(days + today, today))
        assertEquals(0, CardLiveRules.streak(days, today.plusDays(1)))
    }
}
