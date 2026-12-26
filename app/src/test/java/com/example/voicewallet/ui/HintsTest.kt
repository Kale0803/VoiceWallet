package com.example.voicewallet.ui

import android.content.Context
import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.example.voicewallet.R
import com.example.voicewallet.data.TxType
import com.example.voicewallet.domain.AccountAliases
import com.example.voicewallet.domain.AccountMatch
import com.example.voicewallet.domain.AccountRef
import com.example.voicewallet.domain.IntentParser
import com.example.voicewallet.domain.VoiceIntent
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/** Подсказка, которую приложение само не понимает, хуже, чем никакой: проверяем каждую на трёх языках. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HintsTest {
    private val accounts = listOf("cash", "simbank", "optima", "mbank")
        .mapIndexed { i, key -> AccountRef(i + 1L, AccountAliases.forSystemKey(key)) }

    private fun pool(language: String, id: Int): List<String> {
        val base = ApplicationProvider.getApplicationContext<Context>()
        val config = Configuration(base.resources.configuration).apply { setLocale(Locale.forLanguageTag(language)) }
        return base.createConfigurationContext(config).resources.getStringArray(id).toList()
    }

    private fun each(id: Int, ok: (VoiceIntent) -> Boolean) {
        val failed = listOf("ru", "en", "ky").flatMap { lang ->
            pool(lang, id).mapNotNull { phrase ->
                val intent = IntentParser.parse(phrase, accounts, LocalDate.of(2026, 12, 24))
                if (ok(intent)) null else "$lang «$phrase» -> $intent"
            }
        }
        assertTrue(failed.joinToString("\n"), failed.isEmpty())
    }

    private fun money(type: TxType): (VoiceIntent) -> Boolean =
        { it is VoiceIntent.AddTransaction && it.type == type && it.amountMinor != null }

    @Test fun expenses() = each(R.array.hint_expense, money(TxType.EXPENSE))
    @Test fun incomes() = each(R.array.hint_income, money(TxType.INCOME))
    @Test fun others() = each(R.array.hint_other, money(TxType.EXPENSE))

    @Test fun transfers() = each(R.array.hint_transfer) {
        it is VoiceIntent.Transfer && it.amountMinor != null && it.from is AccountMatch.Found && it.to is AccountMatch.Found
    }

    @Test fun questions() = each(R.array.hint_question) {
        it !is VoiceIntent.AddTransaction && it !is VoiceIntent.Transfer && it != VoiceIntent.Unknown
    }
}
