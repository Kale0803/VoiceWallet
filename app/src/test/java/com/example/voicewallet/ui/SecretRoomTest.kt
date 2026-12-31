package com.example.voicewallet.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.MainActivity
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.SecretRoomStore
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Дата первого открытия записывается один раз. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SecretRoomStoreTest {
    @Test
    fun keepsTheFirstDate() {
        val app = ApplicationProvider.getApplicationContext<VoiceWalletApp>()
        app.container.secretRoom.unlock(1_000)
        app.container.secretRoom.unlock(2_000)
        assertEquals(1_000L, app.container.secretRoom.openedAt.value)
        // Новый экземпляр читает то же с диска, как после перезапуска.
        assertEquals(1_000L, SecretRoomStore(app).openedAt.value)
    }
}

/**
 * Комната с маскотом и без него на картинках для проверки глазами.
 * Семь нажатий и возврат «Назад» проверяются на эмуляторе (ci/smoke.py).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class ScreenshotSecretRoomTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String, showNoodle: Boolean) {
        rule.runOnUiThread {
            rule.activity.setContent {
                VoiceWalletTheme {
                    SecretRoomScreen(openedAt = 1_798_300_000_000, showNoodle = showNoodle, animations = false, onBack = {})
                }
            }
        }
        rule.waitForIdle()
        shadowOf(Looper.getMainLooper()).idle()
        val view = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(view.width.coerceAtLeast(1), view.height.coerceAtLeast(1), Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bmp))
        File("build/screenshots").apply { mkdirs() }
            .resolve("$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Test
    fun room() {
        shot("secret-room", showNoodle = true)
        shot("secret-room-no-noodle", showNoodle = false)
    }
}
