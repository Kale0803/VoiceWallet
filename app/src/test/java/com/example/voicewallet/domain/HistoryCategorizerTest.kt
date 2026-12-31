package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class HistoryCategorizerTest {
    private var nextId = 1L
    private fun tx(note: String, cat: String, ts: Long, type: TxType = TxType.EXPENSE) =
        TransactionEntity(nextId++, type, 10_000, cat, note, ts, 1)

    private fun guess(note: String, history: List<TransactionEntity>, type: TxType = TxType.EXPENSE, usable: (String) -> Boolean = { true }) =
        HistoryLearner.guess(note, type, history, usable)

    @Test fun oneCorrectionOfAWholeNoteIsLearned() {
        val h = listOf(tx("кофе", "fun", 1))
        assertEquals("fun", guess("кофе", h))
        assertEquals("fun", guess("Кофе!", h)) // регистр и знаки не важны
        assertNull(guess("чай", h))
    }

    @Test fun exactNoteUsesMajorityOfTheLastThreeNewestWinsOnTie() {
        assertEquals("b", guess("обед", listOf(tx("обед", "a", 1), tx("обед", "b", 2), tx("обед", "b", 3))))
        assertEquals("b", guess("обед", listOf(tx("обед", "a", 1), tx("обед", "b", 2)))) // 1:1, побеждает свежая
        // давнее прошлое окно не перевешивает: три свежих «b» против пяти старых «a»
        val old = (1..5).map { tx("обед", "a", it.toLong()) }
        assertEquals("b", guess("обед", old + listOf(tx("обед", "b", 10), tx("обед", "b", 11), tx("обед", "b", 12))))
    }

    @Test fun wordsNeedEvidenceBeforeTheyCountSoOneOddEntryDoesNotStick() {
        assertNull(guess("продукты в магазине", listOf(tx("магазин продукты", "food", 1))))
        assertEquals(
            "food",
            guess("продукты в магазине", listOf(tx("магазин продукты", "food", 1), tx("продукты на неделю", "food", 2))),
        )
    }

    @Test fun aSingleWordNoteIsStrongEnoughForLongerPhrases() {
        assertEquals("transport", guess("такси до дома", listOf(tx("такси", "transport", 1))))
    }

    @Test fun inflectionsShareAStem() {
        assertEquals("food", guess("в магазине", listOf(tx("магазин", "food", 1))))
    }

    @Test fun mixedEvidenceBelowSeventyPercentGivesNothing() {
        val h = listOf(tx("кино вечером", "fun", 1), tx("кино днём", "fun", 2), tx("кино снова", "education", 3), tx("кино опять", "education", 4))
        assertNull(guess("кино завтра", h))
    }

    @Test fun otherTypeAndUnusableCategoriesAreIgnored() {
        assertNull(guess("кофе", listOf(tx("кофе", "salary", 1, TxType.INCOME))))
        assertNull(guess("кофе", listOf(tx("кофе", "gone", 1)), usable = { it != "gone" }))
    }

    @Test fun numbersShortWordsAndBlankGiveNothing() {
        val h = listOf(tx("250", "food", 1), tx("за", "food", 2))
        assertNull(guess("250", h))
        assertNull(guess("   ", h))
        assertNull(guess("за", h))
    }

    // ---- обёртка с категориями и порядок в гибриде ----

    private fun category(id: String, hidden: Boolean = false, type: TxType = TxType.EXPENSE) =
        CategoryEntity(id, type, null, "star", 0xFF000000L, false, hidden, 0)

    @Test fun learnsCustomCategoriesButSkipsHiddenOnes() = runBlocking {
        val h = listOf(tx("йога", "custom_yoga", 1))
        val visible = HistoryCategorizer({ h }, { listOf(category("custom_yoga")) })
        assertEquals(CategoryGuess("custom_yoga", CategoryGuess.Source.HISTORY), visible.categorize("йога", TxType.EXPENSE))
        val hidden = HistoryCategorizer({ h }, { listOf(category("custom_yoga", hidden = true)) })
        assertNull(hidden.categorize("йога", TxType.EXPENSE))
    }

    @Test fun historyBeatsBuiltInRulesAndAiIsNotAsked() = runBlocking {
        val history = HistoryCategorizer({ listOf(tx("кофе", "fun", 1)) }, { listOf(category("fun")) })
        val ai = object : Categorizer { override suspend fun categorize(text: String, type: TxType): CategoryGuess? = error("must not be called") }
        val hybrid = HybridCategorizer(RuleCategorizer(), ai, history)
        val g = hybrid.categorize("кофе", TxType.EXPENSE)
        assertEquals("fun", g.key) // правила дали бы «еда»
        assertEquals(CategoryGuess.Source.HISTORY, g.source)
        assertEquals(Category.FOOD, hybrid.categorize("чай", TxType.EXPENSE).category) // без истории работают правила
    }
}
