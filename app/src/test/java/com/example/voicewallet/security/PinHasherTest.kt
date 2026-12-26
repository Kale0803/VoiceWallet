package com.example.voicewallet.security

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PinHasherTest {
    @Test
    fun matchesOnlyTheSamePin() {
        val salt = PinHasher.randomSalt()
        val saltText = PinHasher.saltToString(salt)
        val hash = PinHasher.hash("2580", salt)

        assertTrue(PinHasher.matches("2580", saltText, hash))
        assertFalse(PinHasher.matches("2581", saltText, hash))
        assertFalse(hash.contains("2580"))
    }

    @Test
    fun saltMakesEqualPinsDiffer() {
        assertNotEquals(
            PinHasher.hash("2580", PinHasher.randomSalt()),
            PinHasher.hash("2580", PinHasher.randomSalt()),
        )
    }

    @Test
    fun acceptsFourToEightDigits() {
        assertEquals(
            listOf(false, true, true, false, false),
            listOf("123", "1234", "12345678", "123456789", "12a4").map(PinHasher::isValidPin),
        )
    }
}
