package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PhraseParserTest {

    @Test
    fun `simple expense with currency word`() {
        val p = PhraseParser.parse("кофе 250 рублей")
        assertEquals(TxType.EXPENSE, p.type)
        assertEquals(25_000L, p.amountMinor)
        assertEquals("Кофе", p.note)
    }

    @Test
    fun `income with thousand multiplier`() {
        val p = PhraseParser.parse("получил зарплату 50 тысяч")
        assertEquals(TxType.INCOME, p.type)
        assertEquals(5_000_000L, p.amountMinor)
    }

    @Test
    fun `amount with space as thousands separator`() {
        val p = PhraseParser.parse("такси 1 200")
        assertEquals(120_000L, p.amountMinor)
        assertEquals("Такси", p.note)
    }

    @Test
    fun `yesterday and bought verb`() {
        val p = PhraseParser.parse("вчера купил продукты на 3500")
        assertEquals(TxType.EXPENSE, p.type)
        assertEquals(1, p.daysAgo)
        assertEquals(350_000L, p.amountMinor)
    }

    @Test
    fun `day before yesterday is not confused with yesterday`() {
        val p = PhraseParser.parse("позавчера такси 300")
        assertEquals(2, p.daysAgo)
        assertEquals("Такси", p.note)
    }

    @Test
    fun `english decimal amount`() {
        val p = PhraseParser.parse("lunch 12.50")
        assertEquals(1_250L, p.amountMinor)
    }

    @Test
    fun `english income with k suffix`() {
        val p = PhraseParser.parse("received salary 1k")
        assertEquals(TxType.INCOME, p.type)
        assertEquals(100_000L, p.amountMinor)
    }

    @Test
    fun `no amount in phrase`() {
        assertNull(PhraseParser.parse("привет").amountMinor)
    }

    @Test
    fun `comma and dot can separate thousands`() {
        assertEquals(120_000L, PhraseParser.parse("такси 1,200").amountMinor)
        assertEquals(5_000_000L, PhraseParser.parse("salary 50,000").amountMinor)
        assertEquals(120_050L, PhraseParser.parse("taxi 1,200.50").amountMinor)
        assertEquals(250_000L, PhraseParser.parse("обед 2.500").amountMinor)
        assertEquals(1_250L, PhraseParser.parse("lunch 12,50").amountMinor)
    }

    @Test
    fun `million suffix and implausible amounts`() {
        assertEquals(200_000_000L, PhraseParser.parse("получил 2 миллиона").amountMinor)
        assertNull(PhraseParser.parse("кофе 99999999999999999999").amountMinor)
    }
}
