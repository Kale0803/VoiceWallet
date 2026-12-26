package com.example.voicewallet.domain

import com.example.voicewallet.domain.SecretTapCounter.Result
import org.junit.Assert.assertEquals
import org.junit.Test

class SecretTapCounterTest {
    @Test
    fun sevenQuickTapsOpenWithHintsFromTheFourth() {
        val counter = SecretTapCounter()
        val results = (1..7).map { counter.tap(it * 700L) }
        assertEquals(
            listOf(Result.Nothing, Result.Nothing, Result.Nothing, Result.Hint(3), Result.Hint(2), Result.Hint(1), Result.Open),
            results,
        )
        assertEquals("после открытия счёт с нуля", Result.Nothing, counter.tap(5_600))
    }

    @Test
    fun pauseResetsTheSeries() {
        val counter = SecretTapCounter()
        repeat(6) { counter.tap(it * 100L) }
        assertEquals(Result.Nothing, counter.tap(500 + 701))
    }
}
