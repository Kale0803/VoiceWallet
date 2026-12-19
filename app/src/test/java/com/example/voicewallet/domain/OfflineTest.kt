package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TxType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class OfflineTest {
    @Test fun proxyIsNotCreatedWithoutHttpsOrToken() {
        assertNull(ProxyCategorizer.createOrNull("", "t"))
        assertNull(ProxyCategorizer.createOrNull("http://example.com", "t"))
        assertNull(ProxyCategorizer.createOrNull("https://example.com", ""))
        assertNotNull(ProxyCategorizer.createOrNull("https://example.com/", "t"))
    }

    @Test fun offlineProxyReturnsNullImmediatelyWithoutNetworkCall() = runBlocking {
        var asked = 0
        val proxy = ProxyCategorizer.createOrNull("https://invalid.example", "t") { asked++; false }!!
        assertNull(proxy.categorize("такси", TxType.EXPENSE))
        assertEquals(1, asked)
    }

    @Test fun hybridFallsBackToDefaultWhenRulesAndAiGiveNothing() = runBlocking {
        val none = object : Categorizer { override suspend fun categorize(text: String, type: TxType): CategoryGuess? = null }
        val guess = HybridCategorizer(none, none).categorize("что-то странное", TxType.EXPENSE)
        assertEquals(CategoryGuess.Source.DEFAULT, guess.source)
        assertEquals(Category.defaultFor(TxType.EXPENSE), guess.category)
    }

    @Test fun aiIsNotAskedWhenRulesAlreadyKnow() = runBlocking {
        val rules = object : Categorizer {
            override suspend fun categorize(text: String, type: TxType) = CategoryGuess(Category.forType(type).first(), CategoryGuess.Source.RULES)
        }
        val ai = object : Categorizer { override suspend fun categorize(text: String, type: TxType): CategoryGuess? = error("must not be called") }
        assertEquals(CategoryGuess.Source.RULES, HybridCategorizer(rules, ai).categorize("кофе", TxType.EXPENSE).source)
    }
}
