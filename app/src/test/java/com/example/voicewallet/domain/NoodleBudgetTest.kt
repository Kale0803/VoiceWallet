package com.example.voicewallet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NoodleBudgetTest {
    private fun left(percent: Long) = NoodleBudgetRules.reaction(10_000_00, 10_000_00 - percent * 100_00)

    @Test fun reactionFollowsTheShareOfBudgetLeft() {
        assertEquals(NoodleReaction.AKCHA_BAR, left(100))
        assertEquals(NoodleReaction.AKCHA_BAR, left(61))
        assertEquals(NoodleReaction.ZEN, left(60))
        assertEquals(NoodleReaction.ZEN, left(25))
        assertEquals(NoodleReaction.THIS_IS_FINE, left(24))
        assertEquals(NoodleReaction.THIS_IS_FINE, left(10))
        assertEquals(NoodleReaction.DOSHIK, left(9))
        assertEquals(NoodleReaction.WHERE_SOM, left(0))
        assertEquals(NoodleReaction.WHERE_SOM, left(-20))
    }

    @Test fun noBudgetNoReaction() {
        assertNull(NoodleBudgetRules.reaction(0, 0))
        assertNull(NoodleBudgetRules.reaction(0, 500_00))
    }
}
