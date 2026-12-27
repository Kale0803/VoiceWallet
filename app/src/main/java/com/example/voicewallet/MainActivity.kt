package com.example.voicewallet

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.voicewallet.ui.AppRoot
import com.example.voicewallet.ui.LockScreen
import com.example.voicewallet.ui.MainViewModel
import com.example.voicewallet.ui.SplashOverlay
import com.example.voicewallet.ui.VoiceWalletTheme

/**
 * FragmentActivity, а не ComponentActivity: официальному androidx.biometric.BiometricPrompt
 * нужен именно FragmentActivity (он добавляет служебный headless-фрагмент под капотом).
 */
class MainActivity : FragmentActivity() {
    /** Открыт системный экран (выбор файла), и мы ждём ответа. */
    private var awaitingResult = false

    @Deprecated("Через этот метод проходят и Activity Result API")
    override fun startActivityForResult(intent: Intent, requestCode: Int, options: Bundle?) {
        awaitingResult = true
        @Suppress("DEPRECATION")
        super.startActivityForResult(intent, requestCode, options)
    }

    override fun onResume() {
        super.onResume()
        awaitingResult = false
    }

    // Значок меняем, когда приложение уходит с экрана: на некоторых телефонах смена ярлыка
    // при открытом приложении закрывает его даже с DONT_KILL_APP.
    override fun onStop() {
        super.onStop()
        if (!isChangingConfigurations && !awaitingResult) runCatching { LauncherIcon.apply(this) }
    }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(Appearance.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        // Заставка только при настоящем запуске, не при повороте экрана или смене языка и темы.
        val coldStart = savedInstanceState == null
        if (!coldStart) window.setBackgroundDrawableResource(R.color.app_window)
        setContent {
            VoiceWalletTheme {
                val vm: MainViewModel = viewModel()
                var splash by remember { mutableStateOf(coldStart) }

                // Скрыть содержимое в списке последних приложений (и заодно запретить скриншоты).
                val hideInRecents by vm.hideInRecents.collectAsStateWithLifecycle()
                LaunchedEffect(hideInRecents) {
                    if (hideInRecents) {
                        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    } else {
                        window.clearFlags(WindowManager.LayoutParams.FLAG_SECURE)
                    }
                }

                // Поворот, смена темы или языка пересоздают экран, но это не уход из приложения.
                LifecycleEventEffect(Lifecycle.Event.ON_STOP) {
                    if (!isChangingConfigurations) vm.onAppBackgrounded()
                }
                // ON_START, а не ON_RESUME: запереть до того, как содержимое снова покажется.
                LifecycleEventEffect(Lifecycle.Event.ON_START) { vm.onAppForegrounded() }

                val locked by vm.locked.collectAsStateWithLifecycle()
                val screens = rememberSaveableStateHolder()
                Box {
                    // Под замком интерфейс не строится вовсе: диалоги и нижние листы живут в отдельных
                    // окнах и иначе оказались бы поверх экрана блокировки. Вкладка и состояние сохраняются.
                    if (locked) {
                        LockScreen(activity = this@MainActivity, vm = vm)
                    } else {
                        screens.SaveableStateProvider("app") { AppRoot(vm, covered = splash) }
                    }
                    if (splash) {
                        SplashOverlay {
                            window.setBackgroundDrawableResource(R.color.app_window)
                            splash = false
                        }
                    }
                }
            }
        }
    }
}
