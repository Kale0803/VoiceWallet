package com.example.voicewallet.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.secretRoom by preferencesDataStore(name = "voicewallet_secret")

/** Когда секретную комнату открыли впервые. Непустая дата означает, что достижение [ACHIEVEMENT_ID] получено. */
class SecretRoomStore(private val context: Context) {
    val openedAt: Flow<Long?> = context.secretRoom.data.map { it[KEY_OPENED_AT] }

    /** Записывает дату только один раз. */
    suspend fun unlock(now: Long = System.currentTimeMillis()) {
        context.secretRoom.edit { if (it[KEY_OPENED_AT] == null) it[KEY_OPENED_AT] = now }
    }

    companion object {
        const val ACHIEVEMENT_ID = "ach_secret_room"
        private val KEY_OPENED_AT = longPreferencesKey("opened_at")
    }
}
