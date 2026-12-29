package com.example.voicewallet.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.example.voicewallet.domain.Money
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Поведение карточки со скином на узком экране. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w320dp-h640dp-xhdpi", fontScale = 1.3f)
class CardSkinsUiTest {
    @get:Rule val rule = createComposeRule()

    private val data = BalanceData(1_000_00, 500_00, 100_00, parts = BalanceParts(cash = 300_00, banks = 700_00, other = 0))

    private fun SemanticsNodeInteraction.layout(): TextLayoutResult {
        val result = mutableListOf<TextLayoutResult>()
        fetchSemanticsNode().config[SemanticsActions.GetTextLayoutResult].action!!.invoke(result)
        return result.first()
    }

    @Test fun longZeroAndNegativeAmountsStayOnOneLineOnEverySkin() {
        var style by mutableStateOf(CardStyle.OBSIDIAN_TITANIUM)
        var total by mutableStateOf(0L)
        rule.setContent {
            VoiceWalletTheme { Box(Modifier.width(288.dp)) { BalanceCard(data.copy(total = total), style, onChangeStyle = {}) } }
        }
        for (skin in CardStyle.entries.filter { it.skin != null }) {
            for (amount in listOf(0L, 123_456_789_50L, -99_999_999_00L)) {
                style = skin
                total = amount
                rule.mainClock.advanceTimeBy(1_000)
                rule.waitForIdle()
                val layout = rule.onNodeWithText("${Money.format(amount)} сом").layout()
                assertEquals("${skin.id} $amount", 1, layout.lineCount)
                assertFalse("${skin.id} $amount", layout.didOverflowWidth)
            }
        }
    }

    @Test fun eyeAndSwipeLeftHideTheBalanceButSwipeRightDoesNot() {
        var hidden by mutableStateOf(false)
        rule.setContent {
            VoiceWalletTheme {
                BalanceCard(data, CardStyle.SWISS_MONOLITH, hidden = hidden, onToggleHidden = { hidden = !hidden })
            }
        }
        val amount = "${Money.format(data.total)} сом"
        rule.onNodeWithText(amount).performTouchInput { swipeRight() }
        rule.runOnIdle { assertEquals(false, hidden) }
        rule.onNodeWithText(amount).performTouchInput { swipeLeft() }
        rule.runOnIdle { assertEquals(true, hidden) }
        rule.onNodeWithText("${Money.MASK} сом").assertExists()
        rule.onNodeWithContentDescription("Показать баланс").performClick()
        rule.runOnIdle { assertEquals(false, hidden) }
        rule.onNodeWithContentDescription("Скрыть баланс").assertExists()
    }

    @Test fun flipShowsTheBreakdownAndReturns() {
        rule.setContent { VoiceWalletTheme { BalanceCard(data, CardStyle.ISSYK_KUL_DUSK) } }
        rule.onNodeWithContentDescription("Показать детали баланса").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("${Money.format(data.parts!!.cash)} сом").assertExists()
        rule.onNodeWithContentDescription("Вернуться к общему балансу").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("${Money.format(data.total)} сом").assertExists()
    }

    @Test fun tappingNoodleChangesTheJokeAndDoesNotOpenTheCard() {
        var opened = 0
        rule.setContent {
            VoiceWalletTheme { BalanceCard(data, CardStyle.MEME_NOODLE_DOSHIK, onClick = { opened++ }, showCaption = false) }
        }
        rule.onNodeWithText("До аванса доживём").assertDoesNotExist()
        for (joke in listOf("Мур. Записал — молодец.", "Считаю вместе с тобой…", "Погладил. Баланс не изменился.", "До аванса доживём")) {
            rule.onNodeWithContentDescription("Поменять шутку Noodle").performClick()
            rule.waitForIdle()
            rule.onNodeWithText(joke).assertExists()
        }
        assertEquals(0, opened)
    }

    @Test fun eyeReportsItsState() {
        rule.setContent { VoiceWalletTheme { BalanceCard(data, CardStyle.AURORA_GLASS, onToggleHidden = {}) } }
        val node = rule.onNodeWithContentDescription("Скрыть баланс").fetchSemanticsNode()
        val owner = generateSequence(node) { it.parent }.first { SemanticsProperties.StateDescription in it.config }
        assertEquals("Баланс виден", owner.config[SemanticsProperties.StateDescription])
    }
}
