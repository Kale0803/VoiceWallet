package com.example.voicewallet

import com.example.voicewallet.data.SecretRoomStore
import com.example.voicewallet.data.ExchangeRates
import android.app.Application
import android.content.Context
import androidx.room.Room
import kotlinx.coroutines.flow.first
import com.example.voicewallet.data.AccountRepository
import com.example.voicewallet.data.AchievementStore
import com.example.voicewallet.data.AppDatabase
import com.example.voicewallet.data.AppSettings
import com.example.voicewallet.data.BackupRepository
import com.example.voicewallet.data.BudgetRepository
import com.example.voicewallet.data.Category
import com.example.voicewallet.data.CategoryEntity
import com.example.voicewallet.data.CategoryRepository
import com.example.voicewallet.data.GoalRepository
import com.example.voicewallet.data.NetworkStatus
import com.example.voicewallet.data.NoodleController
import com.example.voicewallet.data.RecurringRepository
import com.example.voicewallet.data.TransactionRepository
import com.example.voicewallet.domain.CategoryConcepts
import com.example.voicewallet.domain.HistoryCategorizer
import com.example.voicewallet.domain.HybridCategorizer
import com.example.voicewallet.domain.IntentSource
import com.example.voicewallet.domain.FirebaseGemini
import com.example.voicewallet.domain.ProxyAssistant
import com.example.voicewallet.domain.ProxyCategorizer
import com.example.voicewallet.domain.RuleCategorizer
import com.example.voicewallet.domain.SmartCategorizer
import com.example.voicewallet.security.SecurityPrefs

/** Простой ручной DI-контейнер. При росте проекта можно заменить на Hilt. */
class AppContainer(context: Context) {
    private val db = Room.databaseBuilder(context, AppDatabase::class.java, "voicewallet.db")
        .addMigrations(AppDatabase.MIGRATION_1_2, AppDatabase.MIGRATION_2_3, AppDatabase.MIGRATION_3_4, AppDatabase.MIGRATION_4_5, AppDatabase.MIGRATION_5_6)
        .addCallback(AppDatabase.SEED_ON_CREATE)
        .build()

    val repository = TransactionRepository(db.transactionDao())
    val accountRepository = AccountRepository(db)
    val categoryRepository = CategoryRepository(db)
    val budgetRepository = BudgetRepository(db)
    val goalRepository = GoalRepository(db, accountRepository)
    val recurringRepository = RecurringRepository(db)
    val backupRepository = BackupRepository(db)
    val settings = AppSettings(context)
    val secretRoom = SecretRoomStore(context)
    val achievements = AchievementStore(context.getSharedPreferences("voicewallet_achievements", Context.MODE_PRIVATE))
    /** Реакции маскота и его настройки. */
    val noodle = NoodleController(context.getSharedPreferences("voicewallet_noodle", Context.MODE_PRIVATE))
    /** Отдельное (зашифрованное) хранилище: PIN и переключатели блокировки экрана не смешиваются с обычными настройками. */
    val security = SecurityPrefs.create(context)
    private val network = NetworkStatus(context)

    val exchangeRates = ExchangeRates(context, { network.isOnline() })

    /** ИИ-разбор свободной речи: свой прокси, если настроен, иначе Gemini через Firebase, если он подключён. Иначе null: только локальные правила. */
    val assistant: IntentSource? =
        ProxyAssistant.createOrNull(BuildConfig.AI_PROXY_URL, BuildConfig.AI_APP_TOKEN) { network.isOnline() }
            ?: FirebaseGemini.createOrNull(context) { network.isOnline() }

    /** Название категории на языке приложения. */
    val categoryName: (CategoryEntity) -> String = { c ->
        CategoryConcepts.localizedName(c.id, c.customName, Appearance.language(context))
            ?: Category.fromKeyOrNull(c.id)?.let { Appearance.wrap(context).getString(it.label) } ?: c.id
    }

    val categorizer = SmartCategorizer(
        history = HistoryCategorizer(
            history = { repository.observeAll().first() },
            categories = { categoryRepository.observeAll().first() },
        ),
        rules = HybridCategorizer(
            rules = RuleCategorizer(),
            llm = ProxyCategorizer.createOrNull(BuildConfig.AI_PROXY_URL, BuildConfig.AI_APP_TOKEN) { network.isOnline() },
        ),
        categories = { categoryRepository.observeAll().first() },
        displayName = categoryName,
        language = { Appearance.language(context) },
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
