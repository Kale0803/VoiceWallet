package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class RecipientsTest {
    private val today = LocalDate.of(2027, 1, 1)
    private val accounts = listOf(
        AccountRef(1, AccountAliases.forSystemKey("cash")),
        AccountRef(2, AccountAliases.forSystemKey("optima")),
        AccountRef(3, AccountAliases.forSystemKey("mbank")),
    )
    private val people = listOf(
        RecipientRef("mom", "Апам"),
        RecipientRef("nurbek", "Нурбек"),
        RecipientRef("aidai", " Айдай жеңе"),
    )

    private fun parse(text: String) = IntentParser.parse(text, accounts, today, people)

    private fun expense(text: String) = parse(text) as VoiceIntent.AddTransaction

    @Test
    fun sendingToPersonIsExpense() {
        val mom = expense("перевел Апам с Оптимабанк")
        assertEquals(TxType.EXPENSE, mom.type)
        assertEquals("mom", mom.categoryId)
        assertEquals(AccountMatch.Found(2), mom.account)
        assertEquals(null, mom.amountMinor)

        val nurbek = expense("перевод Нурбек 100 сом")
        assertEquals("nurbek", nurbek.categoryId)
        assertEquals(10_000L, nurbek.amountMinor)
        assertEquals("Нурбек", nurbek.note)
    }

    @Test
    fun endingsAndKyrgyz() {
        assertEquals("nurbek", expense("перевела Нурбеку 500 с мбанка").categoryId)
        assertEquals("mom", expense("апамга 300 сом которуп").categoryId)
        assertEquals("aidai", expense("перевел Айдай жеңеге 200").categoryId)
        assertEquals("aidai", expense("перевод Айдай 200").categoryId)
    }

    @Test
    fun transferBetweenOwnAccountsStays() {
        assertTrue(parse("перевел 500 с оптимы на мбанк") is VoiceIntent.Transfer)
        assertTrue(parse("перевод 500 с оптимы на мбанк для Нурбека") is VoiceIntent.Transfer)
    }

    @Test
    fun moneyFromPersonIsIncome() {
        listOf(
            "Нурбек перевел мне 100",
            "Айбек перевела мне 100 на мбанк",
            "получил перевод от Нурбека 100",
            "пришел перевод 100",
            "Нурбектен 100 сом которду мага",
        ).forEach {
            val intent = parse(it) as VoiceIntent.AddTransaction
            assertEquals(it, TxType.INCOME, intent.type)
            assertEquals(it, 10_000L, intent.amountMinor)
        }
    }

    @Test
    fun howMuchIsQuestion() {
        assertTrue(parse("сколько я перевел Апам") is VoiceIntent.QuerySpent)
    }
}
