package com.example.voicewallet

import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration

/**
 * Значок на рабочем столе под активную тему приложения. Переключаются activity-alias из манифеста.
 * Система обращается к ярлыку только при настоящей смене темы, иначе он мигал бы при каждом запуске.
 */
object LauncherIcon {
    const val DARK = "com.example.voicewallet.LauncherDark"
    const val LIGHT = "com.example.voicewallet.LauncherLight"

    /** [context] должен быть контекстом экрана: в нём уже учтён выбор темы в настройках. */
    fun apply(context: Context) {
        val dark = context.resources.configuration.uiMode and Configuration.UI_MODE_NIGHT_MASK == Configuration.UI_MODE_NIGHT_YES
        val pm = context.packageManager
        val wanted = ComponentName(context.packageName, if (dark) DARK else LIGHT)
        val other = ComponentName(context.packageName, if (dark) LIGHT else DARK)
        if (isEnabled(pm, wanted) && !isEnabled(pm, other)) return
        // Сначала включаем новый, потом выключаем старый: приложение ни на миг не остаётся без ярлыка.
        set(pm, wanted, PackageManager.COMPONENT_ENABLED_STATE_ENABLED)
        set(pm, other, PackageManager.COMPONENT_ENABLED_STATE_DISABLED)
    }

    private fun isEnabled(pm: PackageManager, name: ComponentName): Boolean =
        when (pm.getComponentEnabledSetting(name)) {
            PackageManager.COMPONENT_ENABLED_STATE_ENABLED -> true
            // Состояние из манифеста: по умолчанию включён тёмный ярлык (прежний значок).
            PackageManager.COMPONENT_ENABLED_STATE_DEFAULT -> name.className == DARK
            else -> false
        }

    private fun set(pm: PackageManager, name: ComponentName, state: Int) =
        pm.setComponentEnabledSetting(name, state, PackageManager.DONT_KILL_APP)
}
