package com.example.voicewallet.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.BuildConfig
import com.example.voicewallet.MainActivity
import com.example.voicewallet.R
import com.example.voicewallet.VoiceWalletApp
import java.io.File
import kotlin.concurrent.thread
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Настоящий интерфейс: семь нажатий открывают комнату, «Назад» возвращает в настройки. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class SecretRoomTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private val app get() = ApplicationProvider.getApplicationContext<VoiceWalletApp>()
    private fun text(id: Int) = rule.activity.getString(id)

    private fun step(name: String) = System.err.println("SECRET-STEP $name")

    /** Если тест завис, печатаем стеки и завершаем процесс: иначе причину не узнать. */
    private val watchdog = thread(isDaemon = true) {
        try {
            Thread.sleep(150_000)
        } catch (e: InterruptedException) {
            return@thread
        }
        Thread.getAllStackTraces()
            .filter { (t, _) -> t.name.contains("Main") || t.name.contains("Test") || t.name.contains("Dispatcher") }
            .forEach { (t, stack) ->
                System.err.println("SECRET-DUMP ${t.name} ${t.state}")
                stack.take(60).forEach { System.err.println("SECRET-DUMP   at $it") }
            }
        System.err.flush()
        Thread.sleep(3_000)
        Runtime.getRuntime().halt(3)
    }

    @org.junit.After fun stopWatchdog() = watchdog.interrupt()

    private fun settle() {
        rule.mainClock.autoAdvance = false
        repeat(15) {
            rule.mainClock.advanceTimeBy(100)
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
    }

    /** Читаем в стороннем потоке и прокручиваем главный: блокировать его ожиданием DataStore нельзя. */
    private fun openedAt(): Long? {
        var value: Long? = null
        val reader = thread(isDaemon = true) { value = runBlocking { app.container.secretRoom.openedAt.first() } }
        var waited = 0
        while (reader.isAlive && waited++ < 500) {
            shadowOf(Looper.getMainLooper()).idle()
            Thread.sleep(10)
        }
        check(!reader.isAlive) { "DataStore не ответил" }
        return value
    }

    private fun shot(name: String) {
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File("build/screenshots").apply { mkdirs() }
            .resolve("$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun rooms() = rule.onAllNodesWithTextCount(text(R.string.secret_title))

    private fun androidx.compose.ui.test.junit4.ComposeTestRule.onAllNodesWithTextCount(value: String) =
        onAllNodes(androidx.compose.ui.test.hasText(value)).fetchSemanticsNodes().size

    private fun openRoom() {
        val version = "${BuildConfig.VERSION_NAME} (${BuildConfig.VERSION_CODE})"
        step("scroll")
        rule.onNodeWithText(version, useUnmergedTree = true).performScrollTo()
        repeat(7) {
            step("tap $it")
            rule.onNodeWithText(version).performClick()
            rule.mainClock.advanceTimeByFrame()
        }
        step("settle after taps")
        settle()
        step("opened")
    }

    @Test
    fun sevenTapsOpenAndBackReturns() {
        // Без бесконечного вращения кольца: тесту нужен неподвижный экран.
        rule.runOnUiThread { app.container.noodle.setAnimations(false) }
        // Сначала должна уйти заставка: пока она на экране, нажатие достаётся ей.
        repeat(3) { settle() }
        rule.onNodeWithContentDescription(text(R.string.settings_title)).performClick()
        settle()
        rule.onNodeWithText(text(R.string.section_about)).assertExists()
        openRoom()
        assertEquals(1, rooms())
        step("read date")
        val first = openedAt()
        assertNotNull(first)
        step("shot")
        shot("secret-room")
        step("back")

        rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
        settle()
        assertEquals(0, rooms())
        rule.onNodeWithText(text(R.string.settings_title)).assertExists()

        // Без маскота и повторно: дата первого открытия не меняется.
        rule.runOnUiThread { app.container.noodle.setEnabled(false) }
        openRoom()
        assertEquals(1, rooms())
        assertEquals(first, openedAt())
        shot("secret-room-no-noodle")
    }
}
