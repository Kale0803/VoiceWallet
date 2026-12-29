package com.example.voicewallet.ui

import android.content.res.Configuration
import android.graphics.BitmapFactory
import android.view.Surface
import androidx.compose.ui.geometry.Offset
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.AppSettings
import com.example.voicewallet.domain.CardBudgetState
import com.example.voicewallet.domain.CardLive
import com.example.voicewallet.domain.budget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/** Дизайнерские скины: состав, строки, картинки, замена старых мемов и сохранение выбора. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class CardSkinsTest {
    private val app get() = ApplicationProvider.getApplicationContext<VoiceWalletApp>()
    private val skins = CardStyle.entries.filter { it.skin != null }

    @Test fun nineteenSkinsInFiveCategories() {
        assertEquals(19, skins.size)
        assertEquals(
            mapOf(
                CardGroup.PREMIUM to 3, CardGroup.LOCAL_NATURE to 3, CardGroup.GLASS_AESTHETIC to 3,
                CardGroup.RETRO_TECH to 2, CardGroup.MEMES to 8,
            ),
            skins.groupingBy { it.group }.eachCount(),
        )
        assertEquals(8, CardStyle.entries.count { it.group == CardGroup.MEMES })
    }

    @Test fun everySkinHasArtAndTextInThreeLanguages() {
        for (style in skins) {
            assertNotNull(style.id, BitmapFactory.decodeResource(app.resources, style.skin!!.art))
        }
        for (tag in listOf("ru", "ky", "en")) {
            val config = Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) }
            val res = app.createConfigurationContext(config).resources
            for (style in skins) {
                assertTrue("${style.id}/$tag", res.getString(style.title).isNotBlank())
                if (style.group == CardGroup.MEMES) {
                    assertTrue("${style.id}/$tag", res.getString(style.caption(BalanceData(0, 0, 0))!!).isNotBlank())
                }
            }
        }
    }

    @Test fun removedMemesAreReplacedNotLost() {
        assertEquals(CardStyle.MEME_NOODLE_THIS_IS_FINE, CardStyle.byName("CAT"))
        assertEquals(CardStyle.MEME_NOODLE_THIS_IS_FINE, CardStyle.byName("ROCKET"))
        assertEquals(CardStyle.MEME_NOODLE_ZEN, CardStyle.byName("ZEN"))
        assertEquals(CardStyle.MEME_NOODLE_DOSHIK, CardStyle.byName("NOODLES"))
        assertEquals(CardStyle.OBSIDIAN_TITANIUM, CardStyle.byName("obsidian_titanium"))
        assertEquals(CardStyle.VIOLET, CardStyle.byName("something_else"))
        assertEquals(CardStyle.VIOLET, CardStyle.byName(null))
        assertEquals(CardStyle.OCEAN, CardStyle.byName("OCEAN"))
    }

    @Test fun oldChoiceIsRewrittenAndNewChoiceSurvivesRestart() {
        AppSettings(app).cardStyle = "ZEN"
        val first = MainViewModel(app)
        assertEquals(CardStyle.MEME_NOODLE_ZEN, first.cardStyle.value)
        assertEquals("MEME_NOODLE_ZEN", AppSettings(app).cardStyle)

        first.setCardAutoNoodle(true)
        assertTrue(MainViewModel(app).cardAutoNoodle.value)
        // Ручной выбор закрепляет скин и выключает авто-режим.
        first.setCardStyle(CardStyle.LIQUID_CHROME)
        val restarted = MainViewModel(app)
        assertEquals(CardStyle.LIQUID_CHROME, restarted.cardStyle.value)
        assertEquals(false, restarted.cardAutoNoodle.value)
    }

    @Test fun tiltCanBeSwitchedOffAndStaysOffAfterRestart() {
        val first = MainViewModel(app)
        assertTrue(first.cardTilt.value)
        first.setCardTilt(false)
        assertEquals(false, MainViewModel(app).cardTilt.value)
    }

    @Test fun sensorAxesFollowScreenRotation() {
        assertEquals(Offset(1f, 2f), screenAxes(1f, 2f, Surface.ROTATION_0))
        assertEquals(Offset(-2f, 1f), screenAxes(1f, 2f, Surface.ROTATION_90))
        assertEquals(Offset(-1f, -2f), screenAxes(1f, 2f, Surface.ROTATION_180))
        assertEquals(Offset(2f, -1f), screenAxes(1f, 2f, Surface.ROTATION_270))
    }

    @Test fun budgetStateComesFromRealLimits() {
        assertEquals(null, CardLive().budget())
        fun state(spent: Long, top: Int) = CardLive(budgetLimit = 100_00, budgetSpent = spent, budgetPercent = top).budget()?.state
        assertEquals(CardBudgetState.OK, state(50_00, 50))
        assertEquals(CardBudgetState.CLOSE, state(80_00, 80))
        assertEquals(CardBudgetState.CLOSE, state(100_00, 100))
        assertEquals(CardBudgetState.CATEGORY_OVER, state(50_00, 114))
        assertEquals(CardBudgetState.OVER, state(101_00, 114))
    }

    @Test fun autoModeOnlyWithBudget() {
        val chosen = CardStyle.SHYRDAK_GOLD
        val spent = CardLive(budgetLimit = 1_000_00, budgetSpent = 100_00)
        assertEquals(CardStyle.MEME_NOODLE_AKCHA_BAR, chosen.orAuto(true, spent))
        assertEquals(chosen, chosen.orAuto(false, spent))
        assertEquals(chosen, chosen.orAuto(true, CardLive()))
    }
}
