package com.example.voicewallet.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.MainActivity
import com.example.voicewallet.VoiceWalletApp
import com.example.voicewallet.data.NoodleController
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.NoodleMood
import com.example.voicewallet.domain.NoodleReaction
import com.example.voicewallet.domain.NoodleTrigger
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

private val app get() = ApplicationProvider.getApplicationContext<VoiceWalletApp>()

private fun settle() = repeat(40) {
    shadowOf(Looper.getMainLooper()).idle()
    Thread.sleep(10)
}

/** Частота реакций и отключение. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoodleControllerTest {
    private var now = 1_800_000_000_000L
    private val prefs get() = app.getSharedPreferences("noodle_test", Context.MODE_PRIVATE)
    private fun controller() = NoodleController(prefs, clock = { now })

    private val voice = NoodleTrigger(NoodleReaction.VOICE, "voice")
    private val first = NoodleTrigger(NoodleReaction.FIRST_TRANSACTION, "first")

    @Test
    fun oneTimeReactionIsNotRepeated() {
        val noodle = controller()
        noodle.offer(first)
        assertEquals(first, noodle.current.value)
        noodle.dismiss()
        noodle.offer(first)
        assertNull(noodle.current.value)
        // И после перезапуска тоже.
        val again = controller()
        again.offer(first)
        assertNull(again.current.value)
    }

    @Test
    fun voiceIsRare() {
        val noodle = controller()
        noodle.offer(voice)
        assertEquals(voice, noodle.current.value)
        noodle.dismiss()
        now += 2 * 60 * 60 * 1000L
        noodle.offer(voice)
        assertNull("второй раз за день не показываем", noodle.current.value)
        now += 24 * 60 * 60 * 1000L
        noodle.offer(voice)
        assertEquals(voice, noodle.current.value)
    }

    @Test
    fun importantReplacesVoiceButNotTheOtherWayRound() {
        val noodle = controller()
        noodle.offer(voice)
        noodle.offer(first)
        noodle.offer(voice)
        assertEquals(first, noodle.current.value)
    }

    @Test
    fun disabledShowsNothingAndDoesNotReplayLater() {
        val noodle = controller()
        noodle.setEnabled(false)
        noodle.offer(first)
        assertNull(noodle.current.value)
        noodle.setEnabled(true)
        noodle.offer(first)
        assertNull(noodle.current.value)
    }
}

/** Настоящая Room и форма: первая сохранённая операция вызывает реакцию. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoodleFirstOperationTest {
    @Test
    fun firstSavedOperationIsNoticed() {
        val vm = MainViewModel(app)
        settle()
        vm.newManualDraft(TxType.EXPENSE)
        var tries = 0
        while (vm.draft.value == null && tries++ < 20) settle()
        vm.updateDraft { it.copy(amount = "100", accountId = 1) }
        vm.confirmDraft()
        tries = 0
        while (app.container.noodle.current.value == null && tries++ < 30) settle()
        assertEquals(NoodleReaction.FIRST_TRANSACTION, app.container.noodle.current.value?.reaction)
    }
}

/** Все образы и карточки на листах для проверки глазами: ничего не обрезано и не растянуто. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ru-w411dp-h891dp-xxhdpi")
class ScreenshotNoodleTest {
    @get:Rule val rule = createAndroidComposeRule<MainActivity>()

    private fun shot(name: String, content: @androidx.compose.runtime.Composable () -> Unit) {
        rule.runOnUiThread {
            rule.activity.setContent {
                VoiceWalletTheme {
                    Column(
                        Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) { content() }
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
    fun gallery() {
        shot("noodle-cards") {
            NoodleReaction.entries.forEach { NoodleCard(NoodleTrigger(it, "k", name = "Отпуск", count = 10), animate = false) }
        }
        shot("noodle-moods") {
            NoodleMood.entries.chunked(2).forEach { pair ->
                Row { pair.forEach { NoodleImage(it, size = 170.dp) } }
            }
        }
        shot("noodle-empty") {
            CompositionLocalProvider(LocalNoodleEnabled provides true) {
                EmptyState(listOf("кофе 250", "вчера такси 120"), onExample = {})
            }
        }
    }
}
