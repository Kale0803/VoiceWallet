package com.example.voicewallet.domain

import com.sun.net.httpserver.HttpExchange
import com.sun.net.httpserver.HttpServer
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.InetAddress
import java.net.InetSocketAddress
import java.time.LocalDate
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference

/**
 * Клиент ИИ-помощника на настоящем локальном HTTP-сервере: что уходит наружу, как разбирается ответ
 * и что происходит при сбоях. Любой сбой должен давать null (а не «ИИ не понял»), и быстро.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProxyAssistantTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val accounts = listOf(AiAccount(1, listOf("Наличные")), AiAccount(2, listOf("MBank", "мбанк")))
    private var server: HttpServer? = null

    @After fun stop() {
        server?.stop(0)
    }

    private fun start(handler: (HttpExchange) -> Unit): String {
        val s = HttpServer.create(InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0)
        s.createContext("/v1/assist") { ex -> handler(ex) }
        s.executor = Executors.newCachedThreadPool { r -> Thread(r).apply { isDaemon = true } }
        s.start()
        server = s
        return "http://127.0.0.1:${s.address.port}/v1/assist"
    }

    private fun reply(ex: HttpExchange, code: Int, body: String) {
        val bytes = body.toByteArray()
        ex.responseHeaders.add("content-type", "application/json")
        ex.sendResponseHeaders(code, bytes.size.toLong())
        ex.responseBody.use { it.write(bytes) }
    }

    private fun ask(url: String, online: Boolean = true, timeoutMs: Long = 5_000, text: String = "сколько на мбанке"): VoiceIntent? =
        runBlocking { ProxyAssistant(url, "tok", { online }, timeoutMs).interpret(text, "ru", today, accounts) }

    @Test fun answerIsMappedAndOnlyAllowedDataIsSent() {
        val sentBody = AtomicReference<String>()
        val sentToken = AtomicReference<String>()
        val url = start { ex ->
            sentBody.set(ex.requestBody.readBytes().toString(Charsets.UTF_8))
            sentToken.set(ex.requestHeaders.getFirst("x-app-token"))
            reply(ex, 200, """{"intent":{"action":"query_account_balance","account_id":2}}""")
        }
        assertEquals(VoiceIntent.QueryAccountBalance(AccountMatch.Found(2)), ask(url))
        assertEquals("tok", sentToken.get())
        val body = JSONObject(sentBody.get())
        assertEquals(setOf("text", "lang", "today", "accounts"), body.keys().asSequence().toSet())
        assertEquals("2026-12-20", body.getString("today"))
        assertEquals("сколько на мбанке", body.getString("text"))
        assertEquals(2, body.getJSONArray("accounts").length())
    }

    @Test fun modelSayingUnknownIsDifferentFromNoAnswer() {
        val url = start { ex -> reply(ex, 200, """{"intent":{"action":"unknown"}}""") }
        assertEquals(VoiceIntent.Unknown, ask(url))
    }

    @Test fun errorStatusesGiveNull() {
        for (code in listOf(400, 401, 429, 500, 502)) {
            val url = start { ex -> reply(ex, code, """{"error":"x"}""") }
            assertNull("status $code", ask(url))
            server?.stop(0)
        }
    }

    @Test fun brokenOrIncompleteBodyGivesNull() {
        val url = start { ex -> reply(ex, 200, "not json") }
        assertNull(ask(url))
        server?.stop(0)
        val url2 = start { ex -> reply(ex, 200, """{"something":"else"}""") }
        assertNull(ask(url2))
    }

    @Test fun offlineDoesNotTouchTheNetwork() {
        val hits = AtomicInteger()
        val url = start { ex -> hits.incrementAndGet(); reply(ex, 200, """{"intent":{"action":"query_total_balance"}}""") }
        assertNull(ask(url, online = false))
        assertEquals(0, hits.get())
    }

    @Test fun unreachableServerGivesNull() {
        val url = start { ex -> reply(ex, 200, "{}") }
        server?.stop(0)
        assertNull(ask(url))
    }

    @Test fun slowServerIsAbortedByTheTotalTimeout() {
        val url = start { ex ->
            try {
                Thread.sleep(4_000)
                reply(ex, 200, """{"intent":{"action":"query_total_balance"}}""")
            } catch (e: Exception) {
                // клиент уже оборвал соединение
            }
        }
        val t0 = System.nanoTime()
        val result = ask(url, timeoutMs = 300)
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000
        assertNull(result)
        assertTrue("took $elapsedMs ms, the 300 ms timeout was not enforced", elapsedMs < 2_000)
    }

    @Test fun noAccountsMeansNoRequest() {
        val hits = AtomicInteger()
        val url = start { ex -> hits.incrementAndGet(); reply(ex, 200, "{}") }
        val r = runBlocking { ProxyAssistant(url, "tok", { true }).interpret("x", "ru", today, emptyList()) }
        assertNull(r)
        assertFalse(hits.get() > 0)
    }
}
