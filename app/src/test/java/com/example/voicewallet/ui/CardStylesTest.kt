package com.example.voicewallet.ui

import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.VoiceWalletApp
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CardStylesTest {
    private val added = listOf(
        CardStyle.PAYDAY_COUNTDOWN, CardStyle.EMPTY_POCKET, CardStyle.LONG_RECEIPT,
        CardStyle.MIDNIGHT_RAMEN, CardStyle.ISSYK_KUL, CardStyle.LEDGER_GRID,
    )

    /** Хороший, пустой и плохой месяц. */
    private val months = listOf(BalanceData(100, 50, 10), BalanceData(0, 0, 0), BalanceData(100, 10, 50))

    @Test fun newStylesHaveCaptionsInEveryLanguage() {
        val app = ApplicationProvider.getApplicationContext<VoiceWalletApp>()
        for (tag in listOf("ru", "ky", "en")) {
            val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val res = app.createConfigurationContext(config).resources
            for (style in added) for (month in months) {
                val caption = requireNotNull(style.caption(month)) { "$style has no caption" }
                assertTrue("$style/$tag is blank", res.getString(caption).isNotBlank())
                assertTrue(res.getString(style.title).isNotBlank())
            }
        }
    }

    @Test fun stickersFollowTheMonth() {
        assertEquals(listOf("🎉", "📅", "⏳"), months.map { CardStyle.PAYDAY_COUNTDOWN.sticker(it) })
        assertEquals(listOf("🪙", "💨", "💨"), months.map { CardStyle.EMPTY_POCKET.sticker(it) })
        assertEquals(listOf(null, null, null), months.map { CardStyle.LEDGER_GRID.sticker(it) })
    }
}
