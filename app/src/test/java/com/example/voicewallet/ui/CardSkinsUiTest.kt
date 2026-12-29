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
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.AccountEntity
import com.example.voicewallet.data.AccountType
import com.example.voicewallet.domain.CardLive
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

    private val data = BalanceData(
        1_000_00, 500_00, 100_00,
        parts = BalanceParts(
            listOf(
                account(1, "cash", AccountType.CASH, 300_00),
                account(2, "simbank", AccountType.BANK, 400_00),
                account(3, "optima", AccountType.BANK, 250_00),
                account(4, "mbank", AccountType.BANK, 50_00),
            ),
        ),
    )

    private fun account(id: Long, key: String, type: AccountType, balance: Long) =
        AccountBalance(AccountEntity(id = id, systemKey = key, type = type, createdAt = 0), balance)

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
                val layout = rule.onNodeWithText("${Money.format(amount)} сом", useUnmergedTree = true).layout()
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
        rule.onNodeWithText(amount, useUnmergedTree = true).performTouchInput { swipeRight() }
        rule.runOnIdle { assertEquals(false, hidden) }
        rule.onNodeWithText(amount, useUnmergedTree = true).performTouchInput { swipeLeft() }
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
        for (row in listOf("Наличные", "Simbank", "Optima Bank", "MBank", "Общий баланс")) rule.onNodeWithText(row).assertExists()
        rule.onNodeWithText("${Money.format(250_00)} сом").assertExists()
        rule.onNodeWithContentDescription("Вернуться к общему балансу").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("${Money.format(data.total)} сом").assertExists()
    }

    @Test fun tapOnTheCardFlipsItAndTapOnTheBackReturns() {
        rule.setContent { VoiceWalletTheme { BalanceCard(data, CardStyle.VIOLET, hidden = true) } }
        rule.onNodeWithText("Общий баланс").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Где лежат деньги").assertExists()
        // При скрытом балансе суммы на обороте тоже закрыты.
        rule.onNodeWithText("${Money.format(250_00)} сом").assertDoesNotExist()
        rule.onNodeWithText("Где лежат деньги").performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Где лежат деньги").assertDoesNotExist()
    }

    @Test fun sideSwipeIsNotATap() {
        rule.setContent { VoiceWalletTheme { BalanceCard(data, CardStyle.VIOLET) } }
        rule.onNodeWithText("Общий баланс").performTouchInput {
            down(centerLeft)
            moveBy(androidx.compose.ui.geometry.Offset(width * 0.6f, 0f))
            up()
        }
        rule.waitForIdle()
        rule.onNodeWithText("Где лежат деньги").assertDoesNotExist()
    }

    @Test fun budgetIndicatorFollowsTheRealBudgetState() {
        var live by mutableStateOf(CardLive())
        rule.setContent { VoiceWalletTheme { BalanceCard(data.copy(live = live), CardStyle.OCEAN) } }
        rule.onNodeWithText("Бюджет", substring = true).assertDoesNotExist()
        live = CardLive(budgetLimit = 1_000_00, budgetSpent = 680_00, budgetPercent = 68)
        rule.onNodeWithText("Бюджет: 68%").assertExists()
        live = live.copy(budgetPercent = 114)
        rule.onNodeWithText("Есть превышение").assertExists()
        live = live.copy(budgetSpent = 1_200_00)
        rule.onNodeWithText("Бюджет превышен").assertExists()
    }

    @Test fun studioCarouselSwitchesCardsAndAppliesTheShownOne() {
        var saved: CardStyle? = null
        var tilt by mutableStateOf(true)
        rule.setContent {
            VoiceWalletTheme {
                CardStudioContent(
                    data, CardStyle.VIOLET, { saved = it }, captions = true, onCaptionsChange = {}, hidden = false,
                    tilt = tilt, onTiltChange = { tilt = it },
                )
            }
        }
        rule.onNodeWithContentDescription("Следующая карточка").performScrollTo().performClick()
        rule.waitForIdle()
        rule.onNodeWithText("Выбрать эту карточку").performScrollTo().performClick()
        assertEquals(CardStyle.OCEAN, saved)
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText("Наклон карточки"))
        rule.onNodeWithText("Наклон карточки").performClick()
        rule.runOnIdle { assertEquals(false, tilt) }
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
