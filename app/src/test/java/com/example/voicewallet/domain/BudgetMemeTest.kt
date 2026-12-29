package com.example.voicewallet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class BudgetMemeTest {
    private fun left(percent: Long) = BudgetMemeRules.reaction(10_000_00, 10_000_00 - percent * 100_00)

    @Test fun reactionFollowsTheShareOfBudgetLeft() {
        assertEquals(BudgetMeme.AKCHA_BAR, left(100))
        assertEquals(BudgetMeme.AKCHA_BAR, left(61))
        assertEquals(BudgetMeme.ZEN, left(60))
        assertEquals(BudgetMeme.ZEN, left(25))
        assertEquals(BudgetMeme.THIS_IS_FINE, left(24))
        assertEquals(BudgetMeme.THIS_IS_FINE, left(10))
        assertEquals(BudgetMeme.DOSHIK, left(9))
        assertEquals(BudgetMeme.WHERE_SOM, left(0))
        assertEquals(BudgetMeme.WHERE_SOM, left(-20))
    }

    @Test fun noBudgetNoReaction() {
        assertNull(BudgetMemeRules.reaction(0, 0))
        assertNull(BudgetMemeRules.reaction(0, 500_00))
    }
}
