package com.example.voicewallet.domain

import com.example.voicewallet.data.TxType
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class GeminiAssistantTest {
    private val today = LocalDate.of(2026, 12, 22)
    private val accounts = listOf(AiAccount(1, listOf("наличные")), AiAccount(2, listOf("simbank", "симбанк")))

    private fun run(
        online: Boolean = true,
        timeout: Long = 2_000,
        gen: suspend (String) -> String?,
    ): VoiceIntent? = runBlocking {
        GeminiAssistant({ online }, timeout, generate = gen).interpret("кофе двести пятьдесят с симбанка", "ru", today, accounts)
    }

    @Test fun validJsonBecomesIntent() {
        val r = run { """{"action":"add_transaction","type":"EXPENSE","amount":250,"note":"кофе","days_ago":0,"account_id":2}""" }
        assertTrue(r is VoiceIntent.AddTransaction)
        r as VoiceIntent.AddTransaction
        assertEquals(TxType.EXPENSE, r.type)
        assertEquals(25_000L, r.amountMinor)
        assertEquals(AccountMatch.Found(2), r.account)
    }

    @Test fun jsonInsideMarkdownFenceIsAccepted() {
        val r = run { "```json\n{\"action\":\"query_total_balance\"}\n```" }
        assertEquals(VoiceIntent.QueryTotalBalance, r)
    }

    @Test fun unknownAccountIdIsDropped() {
        val r = run { """{"action":"add_transaction","type":"EXPENSE","amount":10,"account_id":99}""" } as VoiceIntent.AddTransaction
        assertEquals(AccountMatch.NotMentioned, r.account)
    }

    @Test fun garbageAndUnknownActionAreNotTrusted() {
        assertNull(run { "не знаю" })
        assertEquals(VoiceIntent.Unknown, run { """{"action":"drop_all_tables"}""" })
    }

    @Test fun negativeAmountIsRejected() {
        val r = run { """{"action":"add_transaction","type":"EXPENSE","amount":-5}""" } as VoiceIntent.AddTransaction
        assertNull(r.amountMinor)
    }

    @Test fun failuresGiveNullNotUnknown() {
        assertNull(run { throw IllegalStateException("403 app check") })
        assertNull(run { null })
        assertNull(run(online = false) { error("must not be called") })
    }

    @Test fun slowModelHitsTimeout() {
        assertNull(run(timeout = 50) { delay(5_000); """{"action":"query_total_balance"}""" })
    }

    @Test fun cancellationIsNotSwallowed() {
        var thrown = false
        try {
            run { throw CancellationException("cancel") }
        } catch (e: CancellationException) {
            thrown = true
        }
        assertTrue(thrown)
    }

    @Test fun promptContainsAccountsButNoBalancesAndMarksMessageUntrusted() {
        var seen = ""
        run { seen = it; null }
        assertTrue(seen.contains("2: simbank / симбанк"))
        assertTrue(seen.contains("untrusted"))
        assertTrue(seen.contains("Message: кофе двести пятьдесят с симбанка"))
    }

    @Test fun failureReasonIsReported() = runBlocking {
        val a = GeminiAssistant({ true }, 2_000) { throw IllegalStateException("App Check token is invalid") }
        assertNull(a.interpret("кофе", "ru", today, accounts))
        assertTrue(a.lastError!!.contains("IllegalStateException") && a.lastError!!.contains("App Check"))
        val ok = GeminiAssistant({ true }, 2_000) { """{"action":"query_total_balance"}""" }
        ok.interpret("баланс", "ru", today, accounts)
        assertNull(ok.lastError)
    }

    @Test fun restResponseTextSkipsThoughtsAndSignatures() {
        val json = """{"candidates":[{"content":{"parts":[{"text":"hidden","thought":true},{"text":"{\"action\":\"query_total_balance\"}","thoughtSignature":"abc"}]}}]}"""
        assertEquals("{\"action\":\"query_total_balance\"}", FirebaseGemini.extractText(json))
        assertNull(FirebaseGemini.extractText("""{"candidates":[]}"""))
    }

    @Test fun overloadedModelFallsBackButSetupErrorsDoNot() = runBlocking {
        val tried = mutableListOf<String>()
        val r = FirebaseGemini.firstAvailable(listOf("a", "b")) { m ->
            tried += m
            if (m == "a") throw java.io.IOException("HTTP 429 overloaded") else m
        }
        assertEquals("b", r)
        assertEquals(listOf("a", "b"), tried)

        tried.clear()
        val failed = runCatching {
            FirebaseGemini.firstAvailable(listOf("a", "b")) { m -> tried += m; throw java.io.IOException("HTTP 403 key blocked") }
        }
        assertTrue(failed.isFailure)
        assertEquals(listOf("a"), tried)
    }

    @Test fun incomeAndFreeReplyAreSupported() {
        assertEquals(VoiceIntent.QueryIncome(Period.THIS_WEEK), run { """{"action":"query_income","period":"THIS_WEEK"}""" })
        assertEquals(VoiceIntent.Reply("Привет!"), run { """{"action":"reply","reply":"Привет!"}""" })
        assertEquals(VoiceIntent.Unknown, run { """{"action":"reply","reply":"  "}""" })
    }
}
