package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.TxType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RuleCategorizerTest {
    private val categorizer = RuleCategorizer()

    private fun guess(text: String, type: TxType = TxType.EXPENSE) =
        runBlocking { categorizer.categorize(text, type) }

    @Test
    fun `russian food`() = assertEquals(Category.FOOD, guess("Кофе")?.category)

    @Test
    fun `russian transport`() = assertEquals(Category.TRANSPORT, guess("Такси до аэропорта")?.category)

    @Test
    fun `english food`() = assertEquals(Category.FOOD, guess("coffee with friends")?.category)

    @Test
    fun `health`() = assertEquals(Category.HEALTH, guess("Аптека")?.category)

    @Test
    fun `salary for income`() =
        assertEquals(Category.SALARY, guess("Получил зарплату", TxType.INCOME)?.category)

    @Test
    fun `gift is shopping for expense and gift for income`() {
        assertEquals(Category.SHOPPING, guess("Подарок маме")?.category)
        assertEquals(Category.GIFT, guess("Подарили деньги", TxType.INCOME)?.category)
    }

    @Test
    fun `source is rules`() = assertEquals(CategoryGuess.Source.RULES, guess("Кофе")?.source)

    @Test
    fun `unknown text gives null`() = assertNull(guess("непонятное"))
}
