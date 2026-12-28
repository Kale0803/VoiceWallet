package com.example.voicewallet.ui

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class LiveCardsUiTest {
    @get:Rule val rule = createComposeRule()

    private val data = BalanceData(total = 1_000_00, income = 500_00, expense = 100_00)

    @Test fun tappingTheSceneAnswersAndDoesNotOpenTheCard() {
        var opened = 0
        rule.setContent { VoiceWalletTheme { BalanceCard(data, CardStyle.LIVE_NOODLE, onClick = { opened++ }) } }
        rule.onNodeWithText("Нажми на сцену").performClick()
        rule.onNodeWithText("Мур. Записал — молодец.").assertExists()
        assertEquals(0, opened)
    }

    @Test fun studioTriesAStyleAndSavesOnlyByButton() {
        var saved: CardStyle? = null
        rule.setContent {
            VoiceWalletTheme {
                CardStudioContent(data, CardStyle.LIVE_VAULT, { saved = it }, captions = true, onCaptionsChange = {}, hidden = false)
            }
        }
        rule.onNodeWithText("Аквариум").performScrollTo().performClick()
        assertEquals(null, saved)
        rule.onNodeWithText("Выбрать эту карточку").performClick()
        assertEquals(CardStyle.LIVE_AQUARIUM, saved)
    }
}
