package com.example.voicewallet

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LauncherIconTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    private fun themed(night: Int): Context {
        val config = Configuration(context.resources.configuration)
        config.uiMode = (config.uiMode and Configuration.UI_MODE_NIGHT_MASK.inv()) or night
        return context.createConfigurationContext(config)
    }

    private fun state(name: String) =
        context.packageManager.getComponentEnabledSetting(ComponentName(context.packageName, name))

    @Test fun switchesOnlyWhenThemeChanges() {
        // Тёмная тема — это значок по умолчанию: системные настройки не трогаются.
        LauncherIcon.apply(themed(Configuration.UI_MODE_NIGHT_YES))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, state(LauncherIcon.DARK))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DEFAULT, state(LauncherIcon.LIGHT))

        LauncherIcon.apply(themed(Configuration.UI_MODE_NIGHT_NO))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state(LauncherIcon.LIGHT))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state(LauncherIcon.DARK))

        LauncherIcon.apply(themed(Configuration.UI_MODE_NIGHT_YES))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_ENABLED, state(LauncherIcon.DARK))
        assertEquals(PackageManager.COMPONENT_ENABLED_STATE_DISABLED, state(LauncherIcon.LIGHT))
    }
}
