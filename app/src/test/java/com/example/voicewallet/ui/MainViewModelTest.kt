package com.example.voicewallet.ui

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Сохранение из формы на настоящей Room: двойное нажатие не должно удваивать деньги. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MainViewModelTest {
    private val app get() = ApplicationProvider.getApplicationContext<VoiceWalletApp>()

    private fun saved(): List<TransactionEntity> = runBlocking { app.container.repository.observeAll().first() }

    /** Даёт отработать корутинам на главном потоке и фоновым запросам Room. */
    private fun settle() = repeat(40) {
        shadowOf(Looper.getMainLooper()).idle()
        Thread.sleep(10)
    }

    private fun custom() = runBlocking { app.container.categoryRepository.observeAll().first() }.filter { !it.isBuiltIn }

    private fun enter(vm: MainViewModel, note: String, accountId: Long = 1) {
        vm.newManualDraft(TxType.EXPENSE)
        settle()
        var opened = 0
        while (vm.draft.value == null && opened++ < 20) settle()
        assertNotNull(vm.draft.value)
        vm.updateDraft { it.copy(amount = "100", accountId = accountId, note = note) }
        vm.confirmDraft() // сразу, не дожидаясь подсказки категории
        settle()
        // В холодном процессе первая запись бывает долгой: ждём, пока форма закроется (при ошибке она остаётся).
        var waited = 0
        while (accountId == 1L && vm.draft.value != null && waited++ < 20) settle()
    }

    @Test
    fun newCategoryIsCreatedOnceReusedAndDeletable() {
        val vm = MainViewModel(app)
        enter(vm, "ветеринар")
        enter(vm, "ветклиника")

        assertEquals(listOf("k_vet"), custom().map { it.id })
        assertEquals(listOf("k_vet", "k_vet"), saved().map { it.categoryKey })

        vm.deleteCategory("k_vet", "other_expense")
        settle()
        assertEquals(emptyList<String>(), custom().map { it.id })
        assertEquals(listOf("other_expense", "other_expense"), saved().map { it.categoryKey })
    }

    @Test
    fun failedSaveDoesNotLeaveAnEmptyCategory() {
        val vm = MainViewModel(app)
        enter(vm, "ветеринар", accountId = 999)

        assertEquals(emptyList<TransactionEntity>(), saved())
        assertEquals(emptyList<String>(), custom().map { it.id })
        assertNotNull(vm.draft.value)
    }

    /** Экраны платежей и прогноза обновляются после сохранения и подтверждения, без перезапуска. */
    @Test
    fun recurringPaymentAppearsInListAndForecast() {
        val vm = MainViewModel(app)
        val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Main)
        scope.launch { vm.recurring.collect {} }
        scope.launch { vm.forecast.collect {} }
        fun waitFor(condition: () -> Boolean) {
            var n = 0
            while (!condition() && n++ < 20) settle()
        }
        waitFor { vm.forecast.value != null }

        vm.saveRecurring(
            com.example.voicewallet.data.RecurringInput(
                0, TxType.EXPENSE, 500, "bills", "Интернет", 1,
                com.example.voicewallet.data.RepeatPeriod.MONTHLY, java.time.LocalDate.now(),
            ),
        ) {}
        waitFor { vm.recurring.value.size == 1 && vm.forecast.value?.hasData == true }
        assertEquals(1, vm.recurring.value.size)
        assertEquals(true, vm.forecast.value?.hasData)

        val item = vm.recurring.value.single()
        vm.recordRecurring(item.id, item.nextDay, 500, 1) {}
        vm.recordRecurring(item.id, item.nextDay, 500, 1) {}
        waitFor { vm.recurring.value.single().nextDay > item.nextDay }
        settle()
        assertEquals(1, saved().size)
        assertEquals(true, vm.recurring.value.single().nextDay > item.nextDay)
        scope.cancel()
    }

    @Test
    fun doubleConfirmSavesOneTransaction() {
        val vm = MainViewModel(app)
        vm.newManualDraft(TxType.EXPENSE)
        settle()
        vm.updateDraft { it.copy(amount = "250", accountId = 1) }

        vm.confirmDraft()
        vm.confirmDraft()
        settle()

        assertEquals(listOf(25_000L), saved().map { it.amountMinor })
        assertNull(vm.draft.value)
    }

    @Test
    fun failedSaveKeepsFormAndShowsError() {
        val vm = MainViewModel(app)
        vm.newManualDraft(TxType.EXPENSE)
        settle()
        // Счёта с таким id нет: запись в БД падает на внешнем ключе.
        vm.updateDraft { it.copy(amount = "250", accountId = 999) }

        vm.confirmDraft()
        settle()

        assertEquals(emptyList<TransactionEntity>(), saved())
        assertEquals("250", vm.draft.value?.amount)
        assertFalse(vm.saveState.value.saving)
        assertNotNull(vm.saveState.value.error)

        // Исправили и сохранили ещё раз.
        vm.updateDraft { it.copy(accountId = 1) }
        vm.confirmDraft()
        settle()
        assertEquals(1, saved().size)
        assertNull(vm.draft.value)
    }

    @Test
    fun doubleConfirmTransfersOnceAndOnlyThenReportsSaved() {
        val vm = MainViewModel(app)
        var closed = 0
        vm.confirmTransfer(1, 2, 50_000, "") { closed++ }
        assertEquals(0, closed) // до записи ничего не закрывается
        vm.confirmTransfer(1, 2, 50_000, "") { closed++ }
        settle()

        assertEquals(1, closed)
        val balances = runBlocking { app.container.accountRepository.observeBalances().first() }
            .associate { it.account.id to it.balanceMinor }
        assertEquals(-50_000L, balances[1L])
        assertEquals(50_000L, balances[2L])
    }

    private fun say(vm: MainViewModel, phrase: String) {
        vm.setAiEnabled(false)
        vm.submitPhrase(phrase)
        var waited = 0
        while ((vm.processing.value || waited < 2) && waited++ < 20) settle()
    }

    @Test
    fun ambiguousPhraseIsNotSavedUntilClarified() {
        val vm = MainViewModel(app)
        say(vm, "300 на такси и 200 на обед наличными")
        assertEquals("", vm.draft.value?.amount)
        assertNotNull(vm.draft.value?.amountQuestion)
        vm.confirmDraft()
        settle()
        assertEquals(emptyList<TransactionEntity>(), saved())

        say(vm, "завтра такси 200 наличными")
        assertNotNull(vm.draft.value?.dateQuestion)
        vm.confirmDraft()
        settle()
        assertEquals(emptyList<TransactionEntity>(), saved())
    }

    @Test
    fun negatedPhraseAndUnclearTransferOpenNothing() {
        val vm = MainViewModel(app)
        say(vm, "не покупал кофе за 200")
        assertNull(vm.draft.value)
        say(vm, "переведи три пятьдесят с наличных на мбанк")
        assertNull(vm.pending.value)
        assertNull(vm.draft.value)
        say(vm, "завтра переведи 500 с наличных на мбанк")
        assertNull(vm.pending.value)
    }

    @Test
    fun closingTheAssistantDropsAnUnfinishedPhrase() {
        val vm = MainViewModel(app)
        vm.setAiEnabled(false)
        vm.submitPhrase("такси 200 наличными")
        vm.abandonAssistant()
        settle()
        assertNull(vm.draft.value)
    }

    @Test
    fun voiceBalanceChangeWaitsForConfirmation() {
        val vm = MainViewModel(app)
        say(vm, "плюс 250 на счет мбанк")
        val pending = vm.pending.value as PendingAction.Adjust
        assertEquals(4L, pending.accountId)
        assertEquals(25_000L, pending.newBalanceMinor)
        // Без подтверждения баланс не меняется.
        val balances = runBlocking { app.container.accountRepository.observeBalances().first() }
        assertEquals(0L, balances.first { it.account.id == 4L }.balanceMinor)
    }

    private fun budgets() = runBlocking { app.container.budgetRepository.observeAll().first() }
    private fun goals() = runBlocking { app.container.goalRepository.observeProgress().first() }

    private fun confirm(vm: MainViewModel, edit: (com.example.voicewallet.domain.ActionProposal) -> com.example.voicewallet.domain.ActionProposal = { it }) {
        vm.confirmAction(edit(vm.action.value!!))
        var waited = 0
        while (vm.action.value != null && waited++ < 20) settle()
    }

    @Test
    fun assistantChangesBudgetOnlyAfterConfirmation() {
        val vm = MainViewModel(app)
        runBlocking { app.container.budgetRepository.setLimit("fun", 500_000) }
        say(vm, "Уменьши бюджет на развлечения до 3000 сомов")
        assertEquals(300_000L, vm.action.value?.amountMinor)
        assertEquals(500_000L, budgets().single().limitMinor)
        confirm(vm)
        assertEquals(300_000L, budgets().single().limitMinor)
    }

    @Test
    fun staleProposalIsNotApplied() {
        val vm = MainViewModel(app)
        runBlocking { app.container.budgetRepository.setLimit("fun", 500_000) }
        say(vm, "Уменьши бюджет на развлечения до 3000 сомов")
        runBlocking { app.container.budgetRepository.setLimit("fun", 700_000) }
        vm.confirmAction(vm.action.value!!)
        settle()
        assertNotNull(vm.saveState.value.error)
        assertEquals(700_000L, budgets().single().limitMinor)
    }

    @Test
    fun goalIsCreatedOnceAfterConfirmation() {
        val vm = MainViewModel(app)
        say(vm, "Создай цель накопить 50 000 сомов")
        assertEquals(emptyList<Any>(), goals())
        val proposal = vm.action.value!!.copy(name = "Телефон")
        vm.confirmAction(proposal)
        vm.confirmAction(proposal)
        settle()
        assertEquals(listOf(5_000_000L), goals().map { it.goal.targetMinor })

        say(vm, "как продвигается моя цель?")
        assertEquals("Телефон", vm.chat.value.last().rows.single().label)
    }

    @Test
    fun followUpAsksAboutTheSameCategoryLastMonth() {
        val vm = MainViewModel(app)
        say(vm, "сколько я потратил на еду?")
        val first = vm.chat.value.last().text
        say(vm, "а в прошлом?")
        val second = vm.chat.value.last().text
        assertFalse(first == second)
        assertNull(vm.draft.value)
    }
}
