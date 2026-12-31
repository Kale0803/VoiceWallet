package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Test

class NumberWordsTest {
    private fun n(s: String) = NumberWords.normalize(s)

    @Test fun russian() {
        assertEquals("кофе 250 сом", n("кофе двести пятьдесят сом"))
        assertEquals("такси 500", n("такси пятьсот"))
        assertEquals("купил 2500", n("купил две тысячи пятьсот"))
        assertEquals("100000", n("сто тысяч"))
        assertEquals("1000 сом", n("тысяча сом"))
        assertEquals("11 сом", n("одиннадцать сом"))
        assertEquals("1000000", n("миллион"))
    }

    @Test fun english() {
        assertEquals("150", n("one hundred and fifty"))
        assertEquals("coffee 25 dollars", n("coffee twenty five dollars"))
        assertEquals("coffee 25 dollars", n("coffee twenty-five dollars"))
        assertEquals("salary 50000", n("salary fifty thousand"))
        assertEquals("1205", n("one thousand two hundred and five"))
    }

    @Test fun kyrgyz() {
        assertEquals("такси 250 сом", n("такси эки жүз элүү сом"))
        assertEquals("5000 сом", n("беш миң сом"))
        assertEquals("15000", n("он беш миң"))
        assertEquals("120", n("жүз жыйырма"))
        assertEquals("1200", n("бир миң эки жүз"))
    }

    @Test fun textWithDigitsIsLeftAlone() {
        assertEquals("кофе 2 пятьсот", n("кофе 2 пятьсот"))
        assertEquals("купил 5 тысяч", n("купил 5 тысяч"))
    }

    @Test fun smallNumbersNeedACurrency() {
        assertEquals("кофе один", n("кофе один"))
        assertEquals("кофе 5 сом", n("кофе пять сом"))
        assertEquals("три 5 сом", n("три пять сом")) // «три пять» не склеивается в 8
        assertEquals("три пять", n("три пять"))
    }

    @Test fun amountIsTheNumberNextToTheCurrencyOtherwiseTheLastOne() {
        assertEquals("два кофе 500 сом", n("два кофе пятьсот сом"))
        assertEquals("два билета 500", n("два билета пятьсот"))
        assertEquals("сорок 15 сом", n("сорок пятнадцать сом"))
    }

    @Test fun malformedSequencesAreNotGlued() {
        assertEquals("двадцать 10", n("двадцать десять")) // две разные цепочки, берётся последняя
        assertEquals("двести 100", n("двести сто"))
    }

    @Test fun ordinaryWordsAndTheKyrgyzTenAreNotNumbers() {
        assertEquals("он купил кофе", n("он купил кофе"))
        assertEquals("он сом", n("он сом"))
        assertEquals("тысячелетие", n("тысячелетие"))
        assertEquals("someone and nobody", n("someone and nobody"))
    }

    @Test fun phraseParserUsesIt() {
        assertEquals(25_000L, PhraseParser.parse("кофе двести пятьдесят сом").amountMinor)
        val salary = PhraseParser.parse("salary fifty thousand")
        assertEquals(TxType.INCOME, salary.type)
        assertEquals(5_000_000L, salary.amountMinor)
    }
}
