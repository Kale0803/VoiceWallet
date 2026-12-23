package com.example.voicewallet

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33], application = Application::class)
class AppNameTest {
    @Test
    fun nameIsTheSameInEveryLanguage() {
        for (language in listOf("en", "ru", "ky")) {
            RuntimeEnvironment.setQualifiers(language)
            val context = ApplicationProvider.getApplicationContext<Application>()
            assertEquals("VoiceWallet", context.getString(R.string.app_name))
            assertEquals("VoiceWallet", context.applicationInfo.loadLabel(context.packageManager).toString())
        }
    }
}
