package com.example.voicewallet.security

import android.content.Context
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricManager.Authenticators.BIOMETRIC_STRONG
import androidx.biometric.BiometricPrompt
import androidx.core.content.ContextCompat
import androidx.fragment.app.FragmentActivity

/** Официальный BiometricPrompt — никакой самодельной имитации системной биометрии. */
enum class BiometricAvailability { READY, NOT_AVAILABLE }

object BiometricSupport {
    /** READY — можно показывать запрос биометрии прямо сейчас; иначе предлагаем PIN или не запираем вовсе. */
    fun availability(context: Context): BiometricAvailability {
        val result = BiometricManager.from(context).canAuthenticate(BIOMETRIC_STRONG)
        return if (result == BiometricManager.BIOMETRIC_SUCCESS) BiometricAvailability.READY else BiometricAvailability.NOT_AVAILABLE
    }

    fun prompt(
        activity: FragmentActivity,
        title: String,
        subtitle: String,
        negativeButtonText: String,
        onSuccess: () -> Unit,
        onError: (errorCode: Int, message: CharSequence) -> Unit,
    ) {
        val executor = ContextCompat.getMainExecutor(activity)
        val callback = object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                onSuccess()
            }

            override fun onAuthenticationError(errorCode: Int, errString: CharSequence) {
                onError(errorCode, errString)
            }

            // onAuthenticationFailed (не распознано) намеренно не обрабатывается отдельно:
            // системный диалог сам даёт попробовать ещё раз и не закрывается.
        }
        val info = BiometricPrompt.PromptInfo.Builder()
            .setTitle(title)
            .setSubtitle(subtitle)
            .setAllowedAuthenticators(BIOMETRIC_STRONG)
            .setNegativeButtonText(negativeButtonText)
            .build()
        BiometricPrompt(activity, executor, callback).authenticate(info)
    }
}
