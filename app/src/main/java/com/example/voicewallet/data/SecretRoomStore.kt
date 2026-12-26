package com.example.voicewallet.data

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Когда секретную комнату открыли впервые. Непустая дата означает, что достижение [ACHIEVEMENT_ID] получено. */
class SecretRoomStore(context: Context) {
    private val prefs = context.getSharedPreferences("voicewallet_secret", Context.MODE_PRIVATE)

    private val _openedAt = MutableStateFlow(if (prefs.contains(KEY)) prefs.getLong(KEY, 0L) else null)
    val openedAt: StateFlow<Long?> = _openedAt.asStateFlow()

    /** Записывает дату только один раз. */
    fun unlock(now: Long = System.currentTimeMillis()) {
        if (_openedAt.value != null) return
        prefs.edit().putLong(KEY, now).apply()
        _openedAt.value = now
    }

    companion object {
        const val ACHIEVEMENT_ID = "ach_secret_room"
        private const val KEY = "opened_at"
    }
}
