package com.example.voicewallet

import android.app.Application
import android.content.Context
import androidx.room.Room
import com.example.voicewallet.data.AccountRepository
import com.example.voicewallet.data.AppDatabase
import com.example.voicewallet.data.AppSettings
import com.example.voicewallet.data.BudgetRepository
import com.example.voicewallet.data.CategoryRepository
import com.example.voicewallet.data.GoalRepository
import com.example.voicewallet.data.TransactionRepository
import com.example.voicewallet.domain.HybridCategorizer
import com.example.voicewallet.domain.LlmCategorizer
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
    val settings = AppSettings(context)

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
