package com.example.voicewallet

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.example.voicewallet.data.AppDatabase
import com.example.voicewallet.data.TransactionRepository
import com.example.voicewallet.domain.HybridCategorizer
import com.example.voicewallet.domain.LlmCategorizer
import com.example.voicewallet.domain.RuleCategorizer

/** Простой ручной DI-контейнер. При росте проекта можно заменить на Hilt. */
class AppContainer(context: Context) {
    private val db = Room.databaseBuilder(context, AppDatabase::class.java, "voicewallet.db").build()

    val repository = TransactionRepository(db.transactionDao())

    val categorizer = HybridCategorizer(
        rules = RuleCategorizer(),
        llm = BuildConfig.ANTHROPIC_API_KEY
            .takeIf { it.isNotBlank() }
            ?.let { LlmCategorizer(it, BuildConfig.LLM_MODEL) },
    )
}

class VoiceWalletApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}
