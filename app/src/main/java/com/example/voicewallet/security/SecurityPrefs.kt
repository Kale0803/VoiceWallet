package com.example.voicewallet.security

import android.content.Context
import android.content.SharedPreferences
import android.util.Log
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKeys

/**
 * Настройки защиты входа: включена ли биометрия, хэш PIN-кода (никогда не сам PIN), таймаут
 * автоблокировки, скрытие содержимого в списке последних приложений.
 *
 * Хранится в [EncryptedSharedPreferences] (ключ — в Android Keystore, не в коде и не в резервной копии).
 * Это защищает только экран входа и сами эти настройки — не заменяет общую защиту телефона и не
 * шифрует базу операций (Room). Финансовые данные никуда не отправляются.
 *
 * [encryptedStorageAvailable] = false — случился сбой Keystore (редко, обычно после переноса на другое
 * устройство нестандартным способом): настройки живут в обычном хранилище, но PIN в этом режиме
 * не предлагается и не сохраняется, чтобы не лежать открытым текстом. Без PIN замок приложения в этом
 * режиме не работает (биометрия включается только вместе с PIN).
 */
class SecurityPrefs(
    private val prefs: SharedPreferences,
    val encryptedStorageAvailable: Boolean,
) {
    /** Биометрия — только дополнение к PIN: без PIN не включается, поэтому запасной вход есть всегда. */
    var biometricEnabled: Boolean
        get() = prefs.getBoolean(KEY_BIOMETRIC, false) && hasPin()
        set(value) = prefs.edit().putBoolean(KEY_BIOMETRIC, value && hasPin()).apply()

    private var pinSalt: String?
        get() = prefs.getString(KEY_PIN_SALT, null)
        set(value) = prefs.edit().putString(KEY_PIN_SALT, value).apply()

    private var pinHash: String?
        get() = prefs.getString(KEY_PIN_HASH, null)
        set(value) = prefs.edit().putString(KEY_PIN_HASH, value).apply()

    fun hasPin(): Boolean = pinSalt != null && pinHash != null

    /** false — PIN не сохранён (хранилище не зашифровано или PIN не прошёл проверку формата). */
    fun setPin(pin: String): Boolean {
        if (!encryptedStorageAvailable || !PinHasher.isValidPin(pin)) return false
        val salt = PinHasher.randomSalt()
        prefs.edit()
            .putString(KEY_PIN_SALT, PinHasher.saltToString(salt))
            .putString(KEY_PIN_HASH, PinHasher.hash(pin, salt))
            .remove(KEY_PIN_FAILURES)
            .remove(KEY_PIN_LOCKED_UNTIL)
            .apply()
        return true
    }

    /** Убирает PIN и вместе с ним биометрию: замок отключается целиком, а не остаётся без запасного входа. */
    fun clearPin() {
        prefs.edit()
            .remove(KEY_PIN_SALT)
            .remove(KEY_PIN_HASH)
            .remove(KEY_BIOMETRIC)
            .remove(KEY_PIN_FAILURES)
            .remove(KEY_PIN_LOCKED_UNTIL)
            .apply()
    }

    fun verifyPin(pin: String): Boolean {
        val salt = pinSalt ?: return false
        val hash = pinHash ?: return false
        return PinHasher.matches(pin, salt, hash)
    }

    /** Сколько ещё ждать после серии неверных PIN. Переживает поворот экрана и перезапуск приложения. */
    fun pinLockoutRemainingMillis(now: Long): Long =
        (prefs.getLong(KEY_PIN_LOCKED_UNTIL, 0L) - now).coerceIn(0L, PIN_LOCKOUT_SECONDS * 1_000L)

    /** Вход по PIN с учётом неудачных попыток. Во время паузы не проверяет даже верный PIN. */
    fun tryPin(pin: String, now: Long): Boolean {
        if (pinLockoutRemainingMillis(now) > 0) return false
        if (verifyPin(pin)) {
            prefs.edit().remove(KEY_PIN_FAILURES).remove(KEY_PIN_LOCKED_UNTIL).apply()
            return true
        }
        val failures = prefs.getInt(KEY_PIN_FAILURES, 0) + 1
        if (failures >= PIN_LOCKOUT_THRESHOLD) {
            prefs.edit()
                .putInt(KEY_PIN_FAILURES, 0)
                .putLong(KEY_PIN_LOCKED_UNTIL, now + PIN_LOCKOUT_SECONDS * 1_000L)
                .apply()
        } else {
            prefs.edit().putInt(KEY_PIN_FAILURES, failures).apply()
        }
        return false
    }

    var autoLockOption: AutoLockOption
        get() = AutoLockOption.fromName(prefs.getString(KEY_AUTO_LOCK, null))
        set(value) = prefs.edit().putString(KEY_AUTO_LOCK, value.name).apply()

    var hideInRecents: Boolean
        get() = prefs.getBoolean(KEY_HIDE_RECENTS, false)
        set(value) = prefs.edit().putBoolean(KEY_HIDE_RECENTS, value).apply()

    /** Настроена ли защита входа хоть одним способом. */
    fun isAppLockConfigured(): Boolean = hasPin()

    companion object {
        private const val PREFS_NAME = "voicewallet_security"
        private const val KEY_BIOMETRIC = "biometric_enabled"
        private const val KEY_PIN_SALT = "pin_salt"
        private const val KEY_PIN_HASH = "pin_hash"
        private const val KEY_AUTO_LOCK = "auto_lock_option"
        private const val KEY_HIDE_RECENTS = "hide_in_recents"
        private const val KEY_PIN_FAILURES = "pin_failures"
        private const val KEY_PIN_LOCKED_UNTIL = "pin_locked_until"

        fun create(context: Context): SecurityPrefs {
            val app = context.applicationContext
            // Вторая попытка без очистки: разовый сбой Keystore не должен стирать PIN.
            repeat(2) {
                encryptedOrNull(app)?.let { return SecurityPrefs(it, encryptedStorageAvailable = true) }
            }
            // Файл не читается и повторно (повреждён или потерян мастер-ключ): пересоздаём.
            app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
            encryptedOrNull(app)?.let { return SecurityPrefs(it, encryptedStorageAvailable = true) }
            val fallback = app.getSharedPreferences("${PREFS_NAME}_fallback", Context.MODE_PRIVATE)
            return SecurityPrefs(fallback, encryptedStorageAvailable = false)
        }

        private fun encryptedOrNull(context: Context): SharedPreferences? = try {
            createEncrypted(context)
        } catch (e: Throwable) {
            Log.w("SecurityPrefs", "Encrypted prefs unavailable", e)
            null
        }

        private fun createEncrypted(context: Context): SharedPreferences {
            // API версии 1.0.0: ключ AES-256-GCM в Android Keystore, дальше нужен только его псевдоним.
            val masterKeyAlias = MasterKeys.getOrCreate(MasterKeys.AES256_GCM_SPEC)
            return EncryptedSharedPreferences.create(
                PREFS_NAME,
                masterKeyAlias,
                context,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM,
            )
        }
    }
}
