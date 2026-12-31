package com.example.voicewallet.domain

import com.example.voicewallet.data.Category
import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.TxType
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

class SmartCategorizerTest {
    private val store = Category.entries.map {
        CategoryEntity(it.key, it.type, null, "star", 0xFF000000L, true, false, 0)
    }.toMutableList()

    private val categorizer = SmartCategorizer(
        history = null,
        rules = HybridCategorizer(RuleCategorizer(), null),
        categories = { store.toList() },
        displayName = { it.customName ?: it.id },
        language = { "ru" },
    )

    private fun choose(note: String, type: TxType = TxType.EXPENSE, ai: String? = null) =
        runBlocking { categorizer.choose(note, type, ai) }

    /** Как при сохранении операции: предложенная категория появляется в списке. */
    private fun create(note: String, type: TxType = TxType.EXPENSE, ai: String? = null): String {
        val choice = choose(note, type, ai)
        val new = choice.new ?: return choice.key
        val id = new.stableId ?: "c_${store.size}"
        store += CategoryEntity(id, new.type, new.name, new.iconKey, new.colorArgb, false, false, 9)
        return id
    }

    @Test fun userExamplesGetTheirOwnCategories() {
        assertEquals("Ветеринар", choose("Ветеринар").new?.name)
        assertEquals("Парковка", choose("Парковка").new?.name)
        assertEquals("Компьютерная техника", choose("Ремонт компьютера").new?.name)
        // «Обучение» уже есть: это встроенное «Образование», дубль не создаётся.
        assertEquals("education", choose("Занятия английским").key)
    }

    @Test fun otherPhrasingsReuseTheCreatedCategory() {
        val vet = create("Ветеринар")
        listOf("ветклиника", "прививка собаке", "сходили к ветеринару").forEach { assertEquals(it, vet, choose(it).key) }
        val parking = create("Парковка")
        listOf("за парковку 100", "платная стоянка").forEach { assertEquals(it, parking, choose(it).key) }
        val computer = create("Ремонт компьютера")
        listOf("мышка для ноутбука", "картридж в принтер").forEach { assertEquals(it, computer, choose(it).key) }
    }

    @Test fun unknownWordBecomesACategoryOnce() {
        val first = choose("нотариус 500 сом")
        assertEquals("Нотариус", first.new?.name)
        assertNotNull(first.new?.iconKey)
        val id = create("нотариус 500 сом")
        listOf("услуги нотариуса", "заплатил нотариусу", "Нотариус").forEach { assertEquals(it, id, choose(it).key) }
    }

    @Test fun categoryMadeByHandIsFoundBeforeAnythingElse() {
        store += CategoryEntity("c_1", TxType.EXPENSE, "Кофе", "cafe", 0L, false, false, 9)
        assertEquals("c_1", choose("взял кофе").key)
    }

    @Test fun aiHintReusesExistingOrNamesANewOne() {
        assertEquals("food", choose("самса", ai = "food").key)
        assertEquals("Документы", choose("апостиль", ai = "документы").new?.name)
    }

    @Test fun builtInRulesStillWork() {
        assertEquals("food", choose("продукты").key)
        assertEquals("salary", choose("зарплата", TxType.INCOME).key)
        assertNull(choose("продукты").new)
    }

    @Test fun incomeAndExpenseAreSeparate() {
        val rent = choose("аренда от квартиранта", TxType.INCOME)
        assertEquals(TxType.INCOME, rent.new?.type)
        val expense = create("нотариус")
        assertEquals(TxType.INCOME, choose("нотариус", TxType.INCOME).new?.type)
        assertEquals(expense, choose("нотариус").key)
    }

    @Test fun nothingToNameStaysOther() {
        listOf("", "500", "перевод денег", "купил вчера").forEach {
            assertEquals(it, "other_expense", choose(it).key)
            assertNull(it, choose(it).new)
        }
    }
}
