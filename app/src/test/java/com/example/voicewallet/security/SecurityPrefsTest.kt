package com.example.voicewallet.security

import android.content.SharedPreferences
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Включение, отключение и «повторный запуск» (новый [SecurityPrefs] над тем же хранилищем).
 * Само шифрование (Android Keystore) здесь не проверяется: вместо него хранилище в памяти.
 */
class SecurityPrefsTest {
    private val store = MemoryPrefs()
    private fun open(encrypted: Boolean = true) = SecurityPrefs(store, encryptedStorageAvailable = encrypted)

    @Test
    fun biometricNeedsPin() {
        val prefs = open()
        prefs.biometricEnabled = true
        assertFalse(prefs.biometricEnabled)
        assertFalse(open().isAppLockConfigured())
    }

    @Test
    fun enableThenDisableSurvivesRestart() {
        assertTrue(open().setPin("2580"))
        open().biometricEnabled = true
        assertTrue(open().biometricEnabled)
        assertTrue(open().verifyPin("2580"))

        open().biometricEnabled = false
        assertFalse(open().biometricEnabled)
        assertTrue(open().isAppLockConfigured())
        assertTrue(open().tryPin("2580", now = 0))
    }

    @Test
    fun removingPinTurnsBiometricOff() {
        open().setPin("2580")
        open().biometricEnabled = true
        open().clearPin()
        assertFalse(open().isAppLockConfigured())
        open().setPin("1357")
        assertFalse(open().biometricEnabled)
    }

    @Test
    fun pinIsNotStoredAsText() {
        open().setPin("25802580")
        assertFalse(store.all.values.any { it.toString().contains("25802580") })
    }

    @Test
    fun pinIsRefusedWithoutEncryptedStorage() {
        assertFalse(open(encrypted = false).setPin("2580"))
        assertTrue(store.all.isEmpty())
    }

    @Test
    fun lockoutSurvivesRestartAndExpires() {
        open().setPin("2580")
        repeat(PIN_LOCKOUT_THRESHOLD) { assertFalse(open().tryPin("0000", now = 1_000)) }
        assertFalse(open().tryPin("2580", now = 2_000))
        val end = 1_000 + PIN_LOCKOUT_SECONDS * 1_000L
        assertEquals(end - 2_000, open().pinLockoutRemainingMillis(2_000))
        assertTrue(open().tryPin("2580", now = end))
    }

    @Test
    fun otherSettingsSurviveRestart() {
        open().autoLockOption = AutoLockOption.MIN_5
        open().hideInRecents = true
        assertEquals(AutoLockOption.MIN_5, open().autoLockOption)
        assertTrue(open().hideInRecents)
    }
}

private class MemoryPrefs : SharedPreferences {
    private val values = mutableMapOf<String, Any?>()

    override fun getAll(): MutableMap<String, *> = values
    override fun getString(key: String, defValue: String?) = values[key] as String? ?: defValue
    @Suppress("UNCHECKED_CAST")
    override fun getStringSet(key: String, defValues: MutableSet<String>?) = values[key] as MutableSet<String>? ?: defValues
    override fun getInt(key: String, defValue: Int) = values[key] as Int? ?: defValue
    override fun getLong(key: String, defValue: Long) = values[key] as Long? ?: defValue
    override fun getFloat(key: String, defValue: Float) = values[key] as Float? ?: defValue
    override fun getBoolean(key: String, defValue: Boolean) = values[key] as Boolean? ?: defValue
    override fun contains(key: String) = key in values
    override fun registerOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit
    override fun unregisterOnSharedPreferenceChangeListener(l: SharedPreferences.OnSharedPreferenceChangeListener?) = Unit

    override fun edit(): SharedPreferences.Editor = object : SharedPreferences.Editor {
        private fun put(key: String, value: Any?): SharedPreferences.Editor = apply { values[key] = value }
        override fun putString(key: String, value: String?) = put(key, value)
        override fun putStringSet(key: String, value: MutableSet<String>?) = put(key, value)
        override fun putInt(key: String, value: Int) = put(key, value)
        override fun putLong(key: String, value: Long) = put(key, value)
        override fun putFloat(key: String, value: Float) = put(key, value)
        override fun putBoolean(key: String, value: Boolean) = put(key, value)
        override fun remove(key: String): SharedPreferences.Editor = apply { values.remove(key) }
        override fun clear(): SharedPreferences.Editor = apply { values.clear() }
        override fun commit() = true
        override fun apply(): Unit = Unit
    }
}
