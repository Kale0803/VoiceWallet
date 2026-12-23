package com.example.voicewallet.ui

import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
}
