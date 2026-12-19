package com.example.voicewallet.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class CategoryMatcherTest {
    private val names = mapOf("food" to "Еда", "c_1" to "Кафе и бары", "transport" to "Транспорт", "c_2" to "Продукты питания")

    @Test fun matchesByStemIgnoringCaseAndEnding() {
        assertEquals(setOf("c_2"), CategoryMatcher.match("продуктов", names))
        assertEquals(setOf("c_1"), CategoryMatcher.match("кафе", names))
        assertEquals(setOf("transport"), CategoryMatcher.match("Транспорте", names))
    }

    @Test fun shortOrUnknownPhraseMatchesNothing() {
        assertEquals(emptySet<String>(), CategoryMatcher.match("на", names))
        assertEquals(emptySet<String>(), CategoryMatcher.match("космос", names))
    }
}
