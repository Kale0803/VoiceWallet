package com.example.voicewallet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CategoryRulesTest {
    @Test fun fallbackCategoriesCannotBeHidden() {
        assertFalse(CategoryRules.canHide("other_expense"))
        assertFalse(CategoryRules.canHide("other_income"))
        assertTrue(CategoryRules.canHide("food"))
        assertTrue(CategoryRules.canHide("c_1700000000000"))
    }

    @Test fun nameNormalization() {
        assertEquals("Кафе и бары", CategoryRules.normalizeName("  Кафе   и бары "))
        assertNull(CategoryRules.normalizeName("   "))
        assertNull(CategoryRules.normalizeName("x".repeat(41)))
    }

    @Test fun duplicatesIgnoreCaseAndSpaces() {
        assertTrue(CategoryRules.isDuplicate(" еда ", listOf("Еда", "Транспорт")))
        assertFalse(CategoryRules.isDuplicate("Кафе", listOf("Еда", "Транспорт")))
    }
}
