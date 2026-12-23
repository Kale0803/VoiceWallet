package com.example.voicewallet.ui

import android.content.res.Configuration
import android.os.Looper
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.MainActivity
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.AppLanguage
import com.example.voicewallet.data.ThemeMode
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Переключатели в настройках действительно меняют язык и тему и запоминают выбор. */
@RunWith(RobolectricTestRunner::class)
// Свой SDK = своя «песочница»: ViewModelProvider статически кэширует Application, и без этого ViewModel
// следующего теста читала бы настройки языка отсюда.
@Config(sdk = [33], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class AppearanceTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<VoiceWalletApp>()

    private val defaultLocale = java.util.Locale.getDefault()

    @After fun restoreLocale() = java.util.Locale.setDefault(defaultLocale)

    private fun settle() {
        rule.mainClock.autoAdvance = false
        repeat(4) {
            rule.mainClock.advanceTimeBy(600)
            Thread.sleep(50)
            shadowOf(Looper.getMainLooper()).idle()
        }
    }

    private fun shown(text: String): Boolean = rule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()

    private fun click(text: String, scroll: Boolean = true) {
        settle()
        val node = rule.onAllNodesWithText(text).onFirst()
        if (scroll) node.performScrollTo()
        node.performClick()
        settle()
    }

    private val night: Int
        get() = rule.activity.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK

    @Test
    fun languageAndThemeSwitchInPlaceAndPersist() {
        settle()
        rule.onNodeWithContentDescription("Настройки").performClick() // значок на главной
        settle()

        click("English")
        assertTrue(shown("Appearance"))
        assertTrue(shown("App language"))
        assertTrue(!shown("Оформление"))
        assertEquals(AppLanguage.EN, app.container.settings.appLanguage)

        click("Кыргызча")
        assertTrue(shown("Көрүнүш"))
        assertTrue(!shown("Appearance"))

        click("Караңгы")
        assertEquals(Configuration.UI_MODE_NIGHT_YES, night)
        assertEquals(ThemeMode.DARK, app.container.settings.themeMode)

        click("Жарык")
        assertEquals(Configuration.UI_MODE_NIGHT_NO, night)
        assertTrue(shown("Көрүнүш"))
    }
}
