package com.example.voicewallet.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.example.voicewallet.MainActivity
import com.example.voicewallet.R
import com.example.voicewallet.data.TransactionEntity
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.OverviewScope
import com.example.voicewallet.domain.SpendingAnalysis
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId

/**
 * Карточки выводов «Разбора расходов». Рисуются напрямую из фиксированной истории и даты:
 * база в общем процессе тестов переживает соседние классы, а экран высокий, чтобы не прокручивать.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h1900dp-xhdpi")
open class ScreenshotInsightsTest {
    protected open val prefix = ""
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun report() = run {
        val zone = ZoneId.of("Asia/Bishkek")
        val today = LocalDate.of(2026, 12, 27)
        var id = 0L
        fun expense(day: LocalDate, som: Long, category: String, note: String) = TransactionEntity(
            id = ++id, type = TxType.EXPENSE, amountMinor = som * 100, categoryKey = category, note = note,
            timestamp = day.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), accountId = 2,
        )
        val history = (0L..3L).map { expense(today.minusMonths(it), 599, "fun", "Netflix") } +
            listOf(8L, 9L).map { expense(today.minusDays(it), 1_000, "health", "Аптека") } +
            listOf(1L, 2L, 3L).map { expense(today.minusDays(it), 3_000, "health", "Клиника") }
        SpendingAnalysis.build(history, emptyList(), emptySet(), today, zone)
    }

    private fun shot(name: String) {
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File("build/screenshots").apply { mkdirs() }
            .resolve("$prefix$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test fun cards() {
        val report = report()
        rule.runOnUiThread {
            rule.activity.setContent {
                VoiceWalletTheme {
                    LazyColumn(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        insightsItems(report, OverviewScope.WEEK, onScope = {}, categoryName = { it })
                    }
                }
            }
        }
        // 9 000 против 2 000 по категории: рост 350%.
        rule.onNodeWithText("+350%)", substring = true).assertExists()
        rule.onNodeWithText("Netflix", substring = true).assertExists()
        shot("35-insights-cards")
        val show = rule.activity.getString(R.string.in_why_show)
        rule.onAllNodesWithText(show).onFirst().performClick()
        rule.onNodeWithText(rule.activity.getString(R.string.in_why_hide)).assertExists()
        shot("36-insights-why")
    }
}

/** Самые длинные подписи на узком телефоне. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ky-w320dp-h1900dp-xhdpi")
class ScreenshotInsightsKyrgyzTest : ScreenshotInsightsTest() {
    override val prefix = "ky-"
}
