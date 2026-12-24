package com.example.voicewallet

import android.content.Context
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.example.voicewallet.ui.AppRoot
import com.example.voicewallet.ui.SplashOverlay
import com.example.voicewallet.ui.VoiceWalletTheme

class MainActivity : ComponentActivity() {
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
                var splash by remember { mutableStateOf(coldStart) }
                Box {
                    AppRoot()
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
