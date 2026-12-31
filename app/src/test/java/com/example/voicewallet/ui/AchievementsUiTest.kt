package com.example.voicewallet.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.AchievementStore
import com.example.voicewallet.domain.AchievementCatalog
import com.example.voicewallet.domain.AchievementProgress
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Экран достижений с фиксированными данными: общая база тестов на него не влияет. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h2600dp-xhdpi")
class AchievementsUiTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<VoiceWalletApp>()
    private val items = AchievementCatalog.ALL.mapIndexed { i, def ->
        AchievementProgress(def, current = def.target / 2, unlockedAt = if (i % 2 == 0) 1_795_000_000_000L else null)
    }

    private fun show(name: String) {
        rule.setContent { VoiceWalletTheme { AchievementsScreen(items, PaddingValues()) } }
        rule.waitForIdle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        val out = File("build/screenshots").apply { mkdirs() }
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun lightAndDialog() {
        show("achievements-light")
        val first = rule.activity.getString(AchievementCatalog.STREAK_7.achievementTitleRes)
        rule.onNodeWithText(first).performClick()
        rule.onNodeWithText(rule.activity.getString(AchievementCatalog.STREAK_7.achievementDescRes)).assertExists()
    }

    @Test
    fun dark() {
        RuntimeEnvironment.setQualifiers("+night")
        show("achievements-dark")
    }

    /** Монета: докручивается, показывает название и закрывается нажатием. Полный путь проверяет ci/smoke.py. */
    @Test
    fun coinShowsTitleAndCloses() {
        rule.setContent {
            VoiceWalletTheme {
                var shown by remember { mutableStateOf(true) }
                if (shown) CoinTossOverlay(AchievementCatalog.STREAK_7, onDismiss = { shown = false })
            }
        }
        rule.waitForIdle()
        val title = rule.activity.getString(AchievementCatalog.STREAK_7.achievementTitleRes)
        rule.onNodeWithText(title, substring = true).assertExists().performClick()
        rule.onNodeWithText(title, substring = true).assertDoesNotExist()
    }

    @Test
    fun everyAchievementHasItsOwnBadgeFile() {
        AchievementCatalog.ALL.forEach {
            assertEquals(it.id, app.resources.getResourceEntryName(it.id.achievementDrawableRes))
            app.getString(it.id.achievementTitleRes)
            app.getString(it.id.achievementDescRes)
        }
    }

    @Test
    fun firstPassIsSilentAndReportsAreCountedOncePerDay() {
        val prefs = app.getSharedPreferences("achievements-test", Context.MODE_PRIVATE)
        prefs.edit().clear().commit()
        val store = AchievementStore(prefs)
        assertEquals(emptyList<String>(), store.unlock(listOf("a"), now = 1))
        assertEquals(listOf("b"), store.unlock(listOf("a", "b"), now = 2))
        assertEquals(emptyList<String>(), store.unlock(listOf("a", "b"), now = 3))
        assertEquals(mapOf("a" to 1L, "b" to 2L), AchievementStore(prefs).state.value.unlocked)

        val monday = LocalDate.of(2026, 12, 7)
        store.recordReportViewed(monday)
        store.recordReportViewed(monday)
        store.recordReportViewed(monday.plusWeeks(1))
        assertEquals(2, store.state.value.reportDays)
        assertEquals(2, store.state.value.weeklyStreak)
    }
}
