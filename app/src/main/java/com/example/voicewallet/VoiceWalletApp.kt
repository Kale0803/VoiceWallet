package com.example.voicewallet

import android.app.Application
import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.flow.first
import com.example.voicewallet.data.AccountRepository
import com.example.voicewallet.data.AppDatabase
import com.example.voicewallet.data.AppSettings
import com.example.voicewallet.data.BackupRepository
import com.example.voicewallet.data.BudgetRepository
import com.example.voicewallet.data.CategoryRepository
import com.example.voicewallet.data.GoalRepository
import com.example.voicewallet.data.NetworkStatus
import com.example.voicewallet.data.TransactionRepository
import com.example.voicewallet.domain.HistoryCategorizer
import com.example.voicewallet.domain.HybridCategorizer
import com.example.voicewallet.domain.IntentSource
import com.example.voicewallet.domain.FirebaseGemini
import com.example.voicewallet.domain.ProxyAssistant
import com.example.voicewallet.domain.ProxyCategorizer
import com.example.voicewallet.domain.RuleCategorizer

/** Простой ручной DI-контейнер. При росте проекта можно заменить на Hilt. */
class AppContainer(context: Context) {
    private val db = Room.databaseBuilder(context, AppDatabase::class.java, "voicewallet.db")
        .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4)
        .addCallback(AppDatabase.SEED_ON_CREATE)
        .build()

    val repository = TransactionRepository(db.transactionDao())
    val accountRepository = AccountRepository(db)
    val categoryRepository = CategoryRepository(db)
    val budgetRepository = BudgetRepository(db)
    val goalRepository = GoalRepository(db, accountRepository)
    val backupRepository = BackupRepository(db)
    val settings = AppSettings(context)
    private val network = NetworkStatus(context)

    /** ИИ-разбор свободной речи: свой прокси, если настроен, иначе Gemini через Firebase, если он подключён. Иначе null: только локальные правила. */
    val assistant: IntentSource? =
        ProxyAssistant.createOrNull(BuildConfig.AI_PROXY_URL, BuildConfig.AI_APP_TOKEN) { network.isOnline() }
            ?: FirebaseGemini.createOrNull(context) { network.isOnline() }

    val categorizer = HybridCategorizer(
        history = HistoryCategorizer(
            history = { repository.observeAll().first() },
            categories = { categoryRepository.observeAll().first() },
        ),
        rules = RuleCategorizer(),
        llm = ProxyCategorizer.createOrNull(BuildConfig.AI_PROXY_URL, BuildConfig.AI_APP_TOKEN) { network.isOnline() },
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
