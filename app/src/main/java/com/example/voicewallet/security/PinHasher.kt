package com.example.voicewallet.security

import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

/**
 * Хэширование PIN-кода без зависимостей от Android: обычные JUnit-тесты без эмулятора.
 * PIN нигде не хранится и не сравнивается в открытом виде — только случайная соль и хэш PBKDF2.
 */
object PinHasher {
    private const val ITERATIONS = 120_000
    private const val KEY_LENGTH_BITS = 256
    private const val ALGORITHM = "PBKDF2WithHmacSHA256"

    fun randomSalt(): ByteArray = ByteArray(16).also { SecureRandom().nextBytes(it) }

    fun hash(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, ITERATIONS, KEY_LENGTH_BITS)
        val key = SecretKeyFactory.getInstance(ALGORITHM).generateSecret(spec).encoded
        return Base64.getEncoder().encodeToString(key)
    }

    fun saltToString(salt: ByteArray): String = Base64.getEncoder().encodeToString(salt)
    fun saltFromString(value: String): ByteArray = Base64.getDecoder().decode(value)

    /** true — PIN совпадает с сохранённым хэшем. Сравнение занимает постоянное время. */
    fun matches(pin: String, saltB64: String, expectedHashB64: String): Boolean {
        val salt = runCatching { saltFromString(saltB64) }.getOrNull() ?: return false
        val actual = runCatching { hash(pin, salt) }.getOrNull() ?: return false
        return constantTimeEquals(actual, expectedHashB64)
    }

    private fun constantTimeEquals(a: String, b: String): Boolean {
        if (a.length != b.length) return false
        var result = 0
        for (i in a.indices) result = result or (a[i].code xor b[i].code)
        return result == 0
    }

    /** 4–8 цифр: достаточно для экрана блокировки и не усложняет ввод. */
    fun isValidPin(pin: String): Boolean = pin.length in 4..8 && pin.all { it.isDigit() }
}
