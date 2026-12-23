package com.example.voicewallet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun `toMinor handles spaces and comma`() = assertEquals(125_050L, Money.toMinor("1 250,5"))

    @Test
    fun `toMinor rejects garbage`() = assertNull(Money.toMinor("abc"))

    @Test
    fun `plain trims trailing zeros`() {
        assertEquals("1250.5", Money.plain(125_050))
        assertEquals("250", Money.plain(25_000))
    }

    @Test
    fun `toMinor rejects more than two decimals and huge amounts`() {
        assertNull(Money.toMinor("1,200"))
        assertNull(Money.toMinor("99999999999999999999"))
        assertEquals(Money.MAX_MINOR, Money.toMinor("10000000000"))
    }
}
