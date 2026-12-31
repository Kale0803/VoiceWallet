package com.example.voicewallet.security

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AppLockLogicTest {
    private fun locks(
        option: AutoLockOption,
        awaySeconds: Long?,
        configured: Boolean = true,
        cold: Boolean = false,
    ) = AppLockLogic.shouldLockOnForeground(
        configured = configured,
        cold = cold,
        option = option,
        pausedAtMillis = awaySeconds?.let { 1_000_000L },
        nowMillis = 1_000_000L + (awaySeconds ?: 0) * 1_000,
    )

    @Test
    fun neverLocksWithoutProtection() {
        assertFalse(locks(AutoLockOption.IMMEDIATELY, 600, configured = false, cold = true))
    }

    @Test
    fun locksOnColdStartEvenWithNeverOption() {
        assertTrue(locks(AutoLockOption.NEVER, null, cold = true))
    }

    @Test
    fun respectsTimeout() {
        assertTrue(locks(AutoLockOption.IMMEDIATELY, 0))
        assertFalse(locks(AutoLockOption.MIN_5, 299))
        assertTrue(locks(AutoLockOption.MIN_5, 300))
        assertFalse(locks(AutoLockOption.NEVER, 86_400))
    }

    @Test
    fun doesNotLockIfAppWasNotLeft() {
        assertFalse(locks(AutoLockOption.IMMEDIATELY, null))
    }
}
