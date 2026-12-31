package com.example.voicewallet.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Fingerprint
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.withResumed
import com.example.voicewallet.R
import com.example.voicewallet.security.BiometricAvailability
import com.example.voicewallet.security.BiometricSupport
import kotlinx.coroutines.delay

private enum class LockMode { BIOMETRIC, PIN }

/**
 * Экран блокировки вместо приложения. Показывается только когда задан PIN, а биометрия — быстрый
 * способ входа поверх него. Отмена, системная ошибка или пропавшая биометрия ведут к вводу PIN,
 * но никогда не открывают приложение сами.
 */
@Composable
fun LockScreen(activity: FragmentActivity, vm: MainViewModel) {
    val biometricEnabled by vm.biometricEnabled.collectAsStateWithLifecycle()
    val availability = remember { BiometricSupport.availability(activity) }
    val biometricReady = biometricEnabled && availability == BiometricAvailability.READY

    var mode by remember { mutableStateOf(if (biometricReady) LockMode.BIOMETRIC else LockMode.PIN) }

    val promptTitle = stringResource(R.string.biometric_prompt_title)
    val promptSubtitle = stringResource(R.string.biometric_prompt_subtitle)
    val negativeLabel = stringResource(R.string.lock_use_pin_instead)

    fun tryBiometric() {
        BiometricSupport.prompt(
            activity = activity,
            title = promptTitle,
            subtitle = promptSubtitle,
            negativeButtonText = negativeLabel,
            onSuccess = { vm.unlock() },
            onError = { _, _ -> mode = LockMode.PIN },
        )
    }

    // Системное окно можно показывать только когда экран уже на переднем плане.
    LaunchedEffect(mode) {
        if (mode == LockMode.BIOMETRIC) activity.lifecycle.withResumed { tryBiometric() }
    }

    Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
        Column(
            Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
        ) {
            IconBadge(Icons.Rounded.Lock, MaterialTheme.colorScheme.primary, size = 64.dp)
            Spacer(Modifier.height(16.dp))
            Text(stringResource(R.string.lock_title), style = MaterialTheme.typography.titleLarge)
            Spacer(Modifier.height(28.dp))

            when (mode) {
                LockMode.BIOMETRIC -> {
                    SecondaryButton(
                        stringResource(R.string.lock_use_biometric),
                        onClick = ::tryBiometric,
                        icon = Icons.Rounded.Fingerprint,
                    )
                    Spacer(Modifier.height(12.dp))
                    TextButton(onClick = { mode = LockMode.PIN }) { Text(stringResource(R.string.lock_use_pin_instead)) }
                }
                LockMode.PIN -> PinUnlockPad(vm, canRetryBiometric = biometricReady, onTryBiometric = { mode = LockMode.BIOMETRIC })
            }
        }
    }
}

@Composable
private fun PinUnlockPad(vm: MainViewModel, canRetryBiometric: Boolean, onTryBiometric: () -> Unit) {
    var pin by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    var lockedUntilMillis by remember {
        mutableLongStateOf(System.currentTimeMillis() + vm.pinLockoutRemainingMillis())
    }
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }

    val wrongPinMsg = stringResource(R.string.lock_wrong_pin)
    val tooManyLabel = stringResource(R.string.lock_too_many_attempts)

    LaunchedEffect(lockedUntilMillis) {
        while (System.currentTimeMillis() < lockedUntilMillis) {
            now = System.currentTimeMillis()
            delay(1_000)
        }
        now = System.currentTimeMillis()
    }

    val blocked = now < lockedUntilMillis
    val remainingSeconds = ((lockedUntilMillis - now) / 1000L + 1).coerceAtLeast(0)

    Text(stringResource(R.string.lock_enter_pin), style = MaterialTheme.typography.titleMedium)
    Spacer(Modifier.height(16.dp))
    PinDots(filled = pin.length)
    Spacer(Modifier.height(8.dp))
    val message = if (blocked) "$tooManyLabel $remainingSeconds" else error
    if (message != null) {
        Text(message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodyMedium)
    }
    Spacer(Modifier.height(16.dp))
    PinPad(
        canConfirm = pin.length >= 4 && !blocked,
        onDigit = { d -> if (!blocked && pin.length < 8) { pin += d; error = null } },
        onBackspace = { if (!blocked && pin.isNotEmpty()) pin = pin.dropLast(1) },
        onConfirm = {
            if (!blocked) {
                if (vm.tryPin(pin)) {
                    vm.unlock()
                } else {
                    pin = ""
                    error = wrongPinMsg
                    now = System.currentTimeMillis()
                    lockedUntilMillis = now + vm.pinLockoutRemainingMillis()
                }
            }
        },
    )
    if (canRetryBiometric) {
        Spacer(Modifier.height(12.dp))
        TextButton(onClick = onTryBiometric) { Text(stringResource(R.string.lock_try_biometric_again)) }
    }
}
