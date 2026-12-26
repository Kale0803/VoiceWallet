package com.example.voicewallet.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ForeignCurrencyTest {
    private fun check(phrase: String, code: String, minor: Long) =
        assertEquals(phrase, ForeignAmount(code, minor), ForeignCurrency.detect(phrase))

    @Test fun examplesFromTheTask() {
        check("кофе 5 долларов", "USD", 500)
        check("подписка 10 евро", "EUR", 1_000)
        check("перевод 1500 рублей", "RUB", 150_000)
        check("заказ 2000 тенге", "KZT", 200_000)
    }

    @Test fun symbolsWordsAndThreeLanguages() {
        check("lunch $12.50", "USD", 1_250)
        check("такси €7", "EUR", 700)
        check("20 bucks for taxi", "USD", 2_000)
        check("купил за 100 юаней", "CNY", 10_000)
        check("книга 3 фунта стерлингов", "GBP", 300)
        check("5 американских долларов", "USD", 500)
        check("пять долларов на кофе", "USD", 500)
        check("2 тысячи тенге", "KZT", 200_000)
        check("кофеге 1,200 теңге", "KZT", 120_000)
        check("5 долларов 50 центов", "USD", 550)
        check("usd 30 hosting", "USD", 3_000)
    }

    @Test fun somAndUnrelatedNumbersAreNotConverted() {
        for (phrase in listOf(
            "кофе 150 сом", "такси 200", "поменял 100 долларов на 8700 сом", "сколько я потратил в долларах",
            "долларовый счет пополнил на 500", "кофе 5 раз", "",
        )) assertNull(phrase, ForeignCurrency.detect(phrase))
    }

    @Test fun noteLosesTheCurrencyWords() {
        assertEquals("Кофе", ForeignCurrency.cleanNote("Кофе долларов"))
        assertEquals("Подписка", ForeignCurrency.cleanNote("Подписка евро"))
        assertEquals("Европейский сыр", ForeignCurrency.cleanNote("Европейский сыр"))
    }

    @Test fun conversionAndNoteTag() {
        val quote = FxQuote("USD", 500, "87.4", "2026-12-24", "nbkr.kg")
        assertEquals(43_700L, quote.somMinor)
        assertEquals("(5 USD × 87.4)", quote.noteTag(43_700))
        assertEquals("(5 USD)", quote.noteTag(44_000)) // сумму поправили руками: курс был бы неправдой
        assertNull(FxQuote("USD", 500, "").somMinor)
        assertEquals("Кофе (5 USD × 87.4)", Fx.withTag("Кофе", quote.noteTag(43_700)))
        assertEquals("Кофе", Fx.withoutTag("Кофе (5 USD × 87.4)"))
        assertEquals("Обед (на двоих)", Fx.withoutTag("Обед (на двоих)"))
        assertEquals("кофе", HistoryLearner.normalize("Кофе (5 USD × 87.4)"))
        val long = Fx.withTag("а".repeat(FinanceRules.MAX_NOTE), "(5 USD)")
        assertEquals(FinanceRules.MAX_NOTE, long.length)
        assertEquals("(5 USD)", long.takeLast(7))
    }
}
