package com.example.voicewallet.ui

import android.os.Looper
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.lifecycle.ViewModelProvider
import com.example.voicewallet.MainActivity
import com.example.voicewallet.R
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Настоящий интерфейс: экран помощника закрывается только после успешной записи операции в Room. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class AssistantCloseTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun text(id: Int) = rule.activity.getString(id)

    private fun settle() {
        // Бесконечные анимации помощника не дают Compose «затихнуть», поэтому часы ведём вручную.
        rule.mainClock.autoAdvance = false
        repeat(30) {
            rule.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    private fun assistantShown() = rule.onAllNodesWithText(text(R.string.assistant_title)).fetchSemanticsNodes().size

    @Test
    fun closesOnlyAfterSuccessfulSave() {
        settle()
        val vm = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        rule.runOnUiThread { vm.setAiEnabled(false) } // без сетевых запросов
        rule.onAllNodesWithContentDescription(text(R.string.voice_input)).onFirst().performClick()
        settle()
        assertEquals(1, assistantShown())

        rule.runOnUiThread { vm.submitPhrase("Потратил 300 сом на продукты наличными") }
        settle()
        assertEquals("форма открыта, помощник ещё на месте", 1, assistantShown())

        rule.runOnUiThread { vm.updateDraft { it.copy(accountId = 999) }; vm.confirmDraft() }
        settle()
        assertEquals("ошибка записи: экран остаётся", 1, assistantShown())
        val app = rule.activity.application
        val diag = "app=${app.resources.configuration.locales} activity=${rule.activity.resources.configuration.locales}" +
            " default=${java.util.Locale.getDefault()} setting=${com.example.voicewallet.data.AppSettings(app).appLanguage}" +
            " resolved=${com.example.voicewallet.Appearance.language(app)}" +
            " wrapped=${com.example.voicewallet.Appearance.wrap(app).getString(R.string.err_save_retry)}"
        assertEquals(diag, text(R.string.err_save_retry), vm.saveState.value.error)
        rule.onAllNodesWithText(text(R.string.err_save_retry)).onFirst().assertExists()

        rule.runOnUiThread { vm.updateDraft { it.copy(accountId = 1) }; vm.confirmDraft() }
        settle()
        assertEquals("сохранено: помощник закрыт", 0, assistantShown())
    }
}
