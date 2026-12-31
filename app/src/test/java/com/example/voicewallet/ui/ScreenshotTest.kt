package com.example.voicewallet.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.MainActivity
import com.example.voicewallet.R
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.AccountBalance
import com.example.voicewallet.data.AccountEntity
import com.example.voicewallet.data.AccountType
import com.example.voicewallet.data.RecurringInput
import com.example.voicewallet.data.RepeatPeriod
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.domain.Money
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.CardLive
import com.example.voicewallet.domain.OpResult
import com.example.voicewallet.domain.OverviewScope
import com.example.voicewallet.domain.PeriodComparison
import com.example.voicewallet.domain.SpendingAnalysis
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Рисует настоящие экраны приложения (настоящая Room, настоящий AppRoot) в PNG для визуальной проверки.
 * Без эмулятора: Robolectric с нативной графикой. Картинки: app/build/screenshots/.
 * Тест не сравнивает пиксели, он падает только если экран не удалось открыть или нарисовать.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
abstract class ScreenshotBase {
    protected open val prefix = ""
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val out = File("build/screenshots").apply { mkdirs() }
    protected val app get() = ApplicationProvider.getApplicationContext<VoiceWalletApp>()

    protected fun text(id: Int) = rule.activity.getString(id)

    protected fun settle() {
        // Бесконечные анимации не дают Compose «затихнуть», поэтому часы ведём вручную.
        rule.mainClock.autoAdvance = false
        repeat(3) {
            rule.mainClock.advanceTimeBy(600)
            // Room отвечает из фоновых потоков: даём им закончить.
            Thread.sleep(100)
            shadowOf(Looper.getMainLooper()).idle()
        }
        rule.mainClock.advanceTimeBy(600)
    }

    protected fun click(label: String) {
        settle()
        val node = rule.onAllNodesWithText(label).onFirst()
        // Вкладка отчётов на узком экране может быть за краем: касание туда не попадёт, вызываем само действие.
        if (SemanticsActions.OnClick in node.fetchSemanticsNode().config) node.performSemanticsAction(SemanticsActions.OnClick)
        else node.performClick()
    }

    protected fun shot(name: String) {
        settle()
        // captureToImage ждёт «тишины» и упирается в таймаут из-за бесконечных анимаций,
        // поэтому рисуем окно напрямую на Bitmap (Robolectric NATIVE это поддерживает).
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)
        view.draw(canvas)
        // Шторки и диалоги живут в отдельном окне, его дорисовываем поверх.
        ShadowDialog.getLatestDialog()?.takeIf { it.isShowing }?.window?.decorView?.let { dialog ->
            canvas.save()
            canvas.translate((view.width - dialog.width) / 2f, (view.height - dialog.height) / 2f)
            dialog.draw(canvas)
            canvas.restore()
        }
        File(out, "$prefix$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Прошлые расходы для сравнения и расписание регулярного платежа. */
    private suspend fun seedHistory() {
        val day = 24 * 3_600_000L
        val now = System.currentTimeMillis()
        listOf(
            Triple(75, "food", 900_00L), Triple(35, "food", 1_200_00L),
            Triple(34, "entertainment", 600_00L), Triple(33, "transport", 3_000_00L),
        ).forEach { (ago, category, amount) ->
            app.container.repository.save(
                TransactionEntity(
                    type = TxType.EXPENSE, amountMinor = amount, categoryKey = category, note = "",
                    timestamp = now - ago * day, accountId = 2,
                ),
            )
        }
        val saved = app.container.recurringRepository.save(
            RecurringInput(
                type = TxType.EXPENSE, amountMinor = 990_00, categoryKey = "bills", title = "Интернет",
                accountId = 2, period = RepeatPeriod.MONTHLY, nextDate = LocalDate.now().plusDays(5),
            ),
        )
        check(saved is OpResult.Ok) { "Расписание не сохранилось: $saved" }
    }

    protected fun seed(history: Boolean = false) {
        val repo = app.container.repository
        val now = System.currentTimeMillis()
        val h = 3_600_000L
        // счета из сидов: 1 Наличные, 2 Simbank, 3 Optima, 4 MBank
        val rows = listOf(
            Triple(TxType.INCOME, 14_500_00L, "salary" to 1L),
            Triple(TxType.INCOME, 42_250_00L, "salary" to 2L),
            Triple(TxType.INCOME, 38_000_00L, "salary" to 3L),
            Triple(TxType.INCOME, 31_450_00L, "salary" to 4L),
        ).map { (t, a, c) -> TransactionEntity(type = t, amountMinor = a, categoryKey = c.first, note = "Остаток", timestamp = now - 40 * 24 * h, accountId = c.second) }
        val recent = listOf(
            TransactionEntity(type = TxType.EXPENSE, amountMinor = 250_00, categoryKey = "food", note = "Кофе", timestamp = now - 1 * h, accountId = 2),
            TransactionEntity(type = TxType.EXPENSE, amountMinor = 1_450_00, categoryKey = "shopping", note = "Продукты", timestamp = now - 3 * h, accountId = 4),
            TransactionEntity(type = TxType.EXPENSE, amountMinor = 180_00, categoryKey = "transport", note = "Такси", timestamp = now - 26 * h, accountId = 1),
            TransactionEntity(type = TxType.INCOME, amountMinor = 50_000_00, categoryKey = "salary", note = "Зарплата", timestamp = now - 28 * h, accountId = 3),
            TransactionEntity(type = TxType.EXPENSE, amountMinor = 7_800_00, categoryKey = "transport", note = "Бензин", timestamp = now - 50 * h, accountId = 2),
        )
        runBlocking {
            if (history) seedHistory()
            (rows + recent).forEach { repo.save(it) }
            app.container.budgetRepository.setLimit("food", 5_000_00)
            app.container.budgetRepository.setLimit("transport", 7_000_00)
            app.container.goalRepository.create("Отпуск", 120_000_00)
            if (history) {
                val goal = app.container.goalRepository.observeProgress().first().first()
                app.container.goalRepository.contribute(goal.goal.id, 2, 10_000_00)
            }
        }
    }

    protected fun waitForData() {
        try {
            // Ждём итоговую сумму на карточке: список операций на низком экране может быть ниже края
            // и тогда в разметке его ещё нет.
            rule.waitUntil(10_000) {
                rule.onAllNodesWithText(Money.format(166_520_00), substring = true, useUnmergedTree = true)
                    .fetchSemanticsNodes().isNotEmpty()
            }
        } catch (e: Throwable) {
            // Что было на экране в момент отказа: без этого причину по журналу не понять.
            shot("fail-wait")
            val saved = runBlocking { app.container.repository.observeAll().first().size }
            throw AssertionError("Операций в базе: $saved, на экране они не появились", e)
        }
    }

    /** Монеты за достижения из тестовых данных закрываем, чтобы они не перехватывали нажатия. */
    protected fun dismissCoins() {
        val vm = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        settle()
        rule.runOnUiThread { while (vm.coinQueue.value.isNotEmpty()) vm.dismissCoin() }
        settle()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
open class ScreenshotTest : ScreenshotBase() {
    @Test fun screens() {
        seed()
        waitForData()
        dismissCoins()
        shot("1-home")
        click(text(R.string.tab_history))
        shot("2-history")
        click(text(R.string.tab_stats))
        shot("3-stats")
        click(text(R.string.tab_accounts))
        shot("4-accounts")
        click(text(R.string.tab_home))
        settle()
        rule.onNodeWithContentDescription(text(R.string.settings_title)).performClick()
        shot("5-settings")
    }

    @Test fun reports() {
        seed()
        waitForData()
        dismissCoins()
        click(text(R.string.tab_stats))
        click(text(R.string.analytics_title))
        shot("31-analytics")
        click(text(R.string.budgets_title))
        shot("32-budgets")
        click(text(R.string.goals_title))
        shot("33-goals")
    }

    /** Нижняя часть отчётов: ленивый список рисует её только после прокрутки, поэтому нужен свой кадр. */
    /** Настоящий экран на настоящей базе. Карточки выводов проверяются в [ScreenshotInsightsTest]. */
    @Test fun insights() {
        seed()
        waitForData()
        dismissCoins()
        click(text(R.string.tab_stats))
        click(text(R.string.analytics_title))
        click(text(R.string.in_scope_week))
        shot("34-insights-week")
    }

    @Test fun planForm() {
        seed()
        waitForData()
        dismissCoins()
        click(text(R.string.tab_stats))
        click(text(R.string.plans_title))
        click(text(R.string.rp_title))
        click(text(R.string.rp_add))
        shot("55-plan-form")
    }

    @Test fun expenseForm() {
        seed()
        waitForData()
        dismissCoins()
        click(text(R.string.action_expense))
        shot("6-form")
    }

    @Test fun transferForm() {
        seed()
        waitForData()
        dismissCoins()
        click(text(R.string.transfer))
        shot("7-transfer")
    }

    @Test fun assistant() {
        seed()
        waitForData()
        dismissCoins()
        rule.onAllNodesWithContentDescription(text(R.string.voice_input)).onFirst().performClick()
        shot("8-assistant")
    }

    /** Достижения — вторая страница главного экрана: свайп вправо открывает её, «Назад» возвращает. */
    @Test fun achievementsPage() {
        seed()
        waitForData()
        dismissCoins()
        rule.onRoot().performTouchInput { swipeRight() }
        settle()
        rule.onNodeWithText(text(R.string.ach_screen_title)).assertExists()
        shot("9-achievements")
        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
        rule.onNodeWithText(text(R.string.home_title)).assertExists()
    }

    @Test fun accountSheet() {
        seed()
        waitForData()
        dismissCoins()
        click(text(R.string.tab_accounts))
        click(text(R.string.acct_simbank))
        shot("41-account")
        click(text(R.string.delete_account))
        shot("42-account-delete")
    }
}

/** Те же экраны в тёмной теме: именно её описывают макеты. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-night-xxhdpi")
class ScreenshotDarkTest : ScreenshotTest() {
    override val prefix = "dark-"
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xxhdpi")
class ScreenshotEnglishTest : ScreenshotTest() {
    override val prefix = "en-"
}

/** Кыргызские подписи самые длинные, поэтому проверяем их на узком телефоне. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ky-w320dp-h640dp-xhdpi")
class ScreenshotKyrgyzTest : ScreenshotTest() {
    override val prefix = "ky-"
}

/** Маленький и узкий телефон: здесь первыми обрезаются подписи и наезжают элементы. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w320dp-h640dp-xhdpi")
class ScreenshotSmallTest : ScreenshotTest() {
    override val prefix = "small-"
}

/**
 * Пустое состояние. Компонент рисуется напрямую: в общем процессе тестов база переживает соседние
 * классы, и «пустое приложение» получить надёжно не выходит.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class ScreenshotEmptyTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun emptyState() {
        rule.runOnUiThread {
            rule.activity.setContent {
                VoiceWalletTheme {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp), Alignment.Center) {
                        EmptyState(listOf("кофе 250", "вчера такси 120", "зарплата 50 тысяч"), onExample = {})
                    }
                }
            }
        }
        rule.onNodeWithText(rule.activity.getString(R.string.empty_title)).assertExists()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File("build/screenshots").apply { mkdirs() }
            .resolve("0-empty.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/** Разбор расходов без единой операции: вместо цифр и выводов только пояснение. Рисуется напрямую по той же причине. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class ScreenshotEmptyInsightsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun emptyHistory() {
        val report = SpendingAnalysis.build(emptyList(), emptyList(), emptySet(), LocalDate.now(), ZoneId.systemDefault())
        rule.runOnUiThread {
            rule.activity.setContent {
                VoiceWalletTheme {
                    LazyColumn(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        insightsItems(report, OverviewScope.MONTH, onScope = {}, categoryName = { it })
                    }
                }
            }
        }
        rule.onNodeWithText(rule.activity.getString(R.string.in_empty_title)).assertExists()
        rule.onNodeWithText(rule.activity.getString(R.string.in_scope_week)).assertDoesNotExist()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File("build/screenshots").apply { mkdirs() }
            .resolve("37-insights-empty.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/** Кадры заставки в разные моменты: по ним глазами проверяется порядок появления частей логотипа. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class ScreenshotSplashTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun splashFrames() {
        var time by mutableFloatStateOf(0f)
        rule.runOnUiThread {
            rule.activity.setContent {
                Box(Modifier.fillMaxSize().background(Color(0xFF161513)), Alignment.Center) { SplashArt(time = { time }) }
            }
        }
        File("build/screenshots").mkdirs()
        for (ms in listOf(200, 420, 650, 1_100)) {
            time = ms.toFloat()
            rule.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
            val view = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            File("build/screenshots/splash-$ms.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }
}

/** Все стили карточки баланса на одном листе: читаемость текста проверяется глазами. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h1900dp-xhdpi")
class ScreenshotCardsTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    @Test fun cardStyles() {
        val data = BalanceData(total = 166_520_00, income = 50_000_00, expense = 9_680_00)
        var page by mutableFloatStateOf(0f)
        rule.runOnUiThread {
            rule.activity.setContent {
                VoiceWalletTheme {
                    Column(Modifier.fillMaxSize().background(Color(0xFF0C0D11)).padding(12.dp), Arrangement.spacedBy(8.dp)) {
                        CardStyle.entries.chunked(6)[page.toInt()].forEach { BalanceCard(data, it, onChangeStyle = {}) }
                    }
                }
            }
        }
        File("build/screenshots").mkdirs()
        repeat(CardStyle.entries.chunked(6).size) { i ->
            page = i.toFloat()
            rule.waitForIdle()
            shadowOf(Looper.getMainLooper()).idle()
            val view = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
            view.draw(Canvas(bmp))
            File("build/screenshots/cards-$i.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
    }

    /** Новые стили в светлой теме и в «плохом» месяце: другие фоны, стикеры и подписи. */
    @Test @Config(qualifiers = "ru-w411dp-h1900dp-notnight-xhdpi")
    fun newCardStylesLight() = newCards("cards-new-light", BalanceData(total = 3_200_00, income = 20_000_00, expense = 29_680_00))

    @Test @Config(qualifiers = "ru-w411dp-h1900dp-night-xhdpi")
    fun newCardStylesDark() = newCards("cards-new-dark", BalanceData(total = 0, income = 0, expense = 0))

    /** Живые карточки с данными и студия выбора. */
    @Test @Config(qualifiers = "ru-w411dp-h1900dp-xhdpi")
    fun liveCards() {
        val live = CardLive(
            lastTxId = 5, streakDays = 4, weekExpenses = listOf(900_00, 250_00, 120_00, 60_00),
            budgetPercent = 86, budgetName = "Продукты", goalsSaved = 42_000_00, goalsTarget = 100_000_00,
        )
        val data = BalanceData(166_520_00, 50_000_00, 9_680_00, live)
        show { CardStyle.entries.filter { it.live != null }.forEach { BalanceCard(data, it, onChangeStyle = {}) } }
        snapshot("cards-live")
        show { CardStudioContent(data, CardStyle.LIVE_VAULT, {}, captions = true, onCaptionsChange = {}, hidden = false) }
        snapshot("cards-studio")
    }

    /** Все 19 дизайнерских скинов: обычный и узкий экран, длинная сумма. */
    @Test @Config(qualifiers = "ru-w360dp-h1900dp-xhdpi")
    fun designerSkins() {
        val data = BalanceData(123_456_789_50, 50_000_00, 9_680_00, parts = BalanceParts(demoAccounts()))
        CardStyle.entries.filter { it.skin != null }.chunked(6).forEachIndexed { i, page ->
            show { page.forEach { BalanceCard(data, it, onChangeStyle = {}, onToggleHidden = {}) } }
            snapshot("skins-$i")
        }
    }

    /** Оборот карточки с Noodle и индикатор бюджета на лицевой стороне. */
    @Test @Config(qualifiers = "ru-w360dp-h1900dp-xhdpi")
    fun cardBacks() {
        val live = CardLive(budgetLimit = 12_000_00, budgetSpent = 8_230_00, budgetPercent = 114)
        val data = BalanceData(166_520_00, 50_000_00, 9_680_00, live, BalanceParts(demoAccounts()))
        val styles = listOf(CardStyle.VIOLET, CardStyle.OBSIDIAN_TITANIUM, CardStyle.LEDGER_GRID)
        show {
            CompositionLocalProvider(LocalNoodleEnabled provides true) {
                styles.forEach { BalanceCard(data, it, onChangeStyle = {}, onToggleHidden = {}) }
            }
        }
        snapshot("card-budget")
        repeat(styles.size) {
            rule.onAllNodesWithContentDescription("Показать детали баланса")[0].performClick()
            rule.waitForIdle()
        }
        snapshot("card-back")
    }

    private fun demoAccounts() = listOf("cash" to 14_320_00L, "simbank" to 34_200_00L, "optima" to 88_000_00L, "mbank" to 30_000_00L)
        .mapIndexed { i, (key, balance) ->
            val type = if (key == "cash") AccountType.CASH else AccountType.BANK
            AccountBalance(AccountEntity(id = i + 1L, systemKey = key, type = type, createdAt = 0), balance)
        }

    private fun show(content: @Composable () -> Unit) {
        rule.runOnUiThread {
            rule.activity.setContent {
                VoiceWalletTheme {
                    Column(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(12.dp),
                        Arrangement.spacedBy(8.dp),
                    ) { content() }
                }
            }
        }
    }

    private fun snapshot(name: String) {
        rule.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File("build/screenshots").mkdirs()
        File("build/screenshots/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun newCards(name: String, data: BalanceData) {
        val styles = listOf(
            CardStyle.PAYDAY_COUNTDOWN, CardStyle.EMPTY_POCKET, CardStyle.LONG_RECEIPT,
            CardStyle.MIDNIGHT_RAMEN, CardStyle.ISSYK_KUL, CardStyle.LEDGER_GRID,
        )
        rule.runOnUiThread {
            rule.activity.setContent {
                VoiceWalletTheme {
                    Column(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(12.dp),
                        Arrangement.spacedBy(8.dp),
                    ) { styles.forEach { BalanceCard(data, it, onChangeStyle = {}) } }
                }
            }
        }
        rule.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File("build/screenshots").mkdirs()
        File("build/screenshots/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

/**
 * Нижняя часть отчётов: сравнение категорий, регулярные расходы, пополнение цели.
 * Отдельный класс с одним тестом: после соседнего теста открытый экран здесь видел его данные, а не свои.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
open class ScreenshotReportTest : ScreenshotBase() {
    @Test fun reportDetails() {
        // Всё пишется одним заходом: добавленное позже в этой тестовой среде до открытого экрана не доходит.
        seed(history = true)
        dismissCoins()
        click(text(R.string.tab_stats))
        click(text(R.string.analytics_title))
        // Экран должен видеть добавленную историю и расписание, иначе снимки ниже ничего не проверяют.
        val vm = ViewModelProvider(rule.activity)[MainViewModel::class.java]
        fun ready() = vm.recurring.value.size == 1 && vm.analytics.value.comparison == PeriodComparison.OK
        var tries = 0
        while (!ready() && tries++ < 30) settle()
        check(ready()) {
            val inDb = runBlocking {
                "${app.container.repository.observeAll().first().size} операций, " +
                    "${app.container.recurringRepository.observeAll().first().size} расписаний"
            }
            "На экране: операций ${vm.transactions.value.size}, расписаний ${vm.recurring.value.size}, " +
                "сравнение ${vm.analytics.value.comparison}. В базе: $inDb"
        }
        scrollTo(text(R.string.an_by_category), 1_200f)
        shot("31b-analytics-categories")
        scrollTo(text(R.string.an_regular_open), 300f)
        shot("31c-analytics-regular")
        click(text(R.string.goals_title))
        shot("33b-goals-topup")
    }

    /**
     * Прокрутка шагами. performScrollToNode здесь нельзя: часы стоят, анимация прокрутки не идёт,
     * и он крутится бесконечно.
     */
    private fun scrollTo(label: String, extraPx: Float) {
        repeat(20) {
            settle()
            val visible = rule.onAllNodesWithText(label).fetchSemanticsNodes().any { it.boundsInRoot.height > 0f }
            if (visible) {
                scrollDown(extraPx)
                return
            }
            scrollDown(900f)
        }
        error("Не удалось прокрутить до: $label")
    }

    private fun scrollDown(px: Float) {
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange))
            .onFirst()
            .performSemanticsAction(SemanticsActions.ScrollBy) { it(0f, px) }
        settle()
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w320dp-h640dp-night-xhdpi")
class ScreenshotReportSmallDarkTest : ScreenshotReportTest() {
    override val prefix = "small-dark-"
}
