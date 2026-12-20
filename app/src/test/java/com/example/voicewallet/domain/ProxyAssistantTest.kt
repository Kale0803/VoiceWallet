package com.example.voicewallet.domain

import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.time.LocalDate
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.thread

/** Запрос, как его увидел сервер: заголовки (в нижнем регистре) и тело. */
private class SeenRequest(val headers: Map<String, String>, val body: String)

/** Ответ фальшивого прокси. [delayMs] — сколько «думать» перед ответом. */
private class FakeReply(val code: Int, val body: String, val delayMs: Long = 0)

/** Крошечный HTTP-сервер на сокетах (com.sun.net.httpserver в Android-тестах недоступен). */
private class FakeProxy(private val handler: (SeenRequest) -> FakeReply) {
    private val socket = ServerSocket(0, 10, InetAddress.getLoopbackAddress())
    val url = "http://127.0.0.1:${socket.localPort}/v1/assist"

    init {
        thread(isDaemon = true) {
            while (!socket.isClosed) {
                val client = try { socket.accept() } catch (e: Exception) { break }
                thread(isDaemon = true) { serve(client) }
            }
        }
    }

    private fun readLine(input: InputStream): String? {
        val buf = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b < 0) return if (buf.size() == 0) null else buf.toString(Charsets.ISO_8859_1)
            if (b == '\n'.code) return buf.toString(Charsets.ISO_8859_1).trimEnd('\r')
            buf.write(b)
        }
    }

    private fun serve(client: Socket) {
        client.use {
            try {
                val input = client.getInputStream()
                readLine(input) // строка запроса
                val headers = HashMap<String, String>()
                while (true) {
                    val line = readLine(input) ?: return
                    if (line.isEmpty()) break
                    val i = line.indexOf(':')
                    if (i > 0) headers[line.substring(0, i).trim().lowercase()] = line.substring(i + 1).trim()
                }
                val length = headers["content-length"]?.toIntOrNull() ?: 0
                val body = ByteArray(length)
                var read = 0
                while (read < length) {
                    val n = input.read(body, read, length - read)
                    if (n < 0) break
                    read += n
                }
                val reply = handler(SeenRequest(headers, body.toString(Charsets.UTF_8)))
                if (reply.delayMs > 0) Thread.sleep(reply.delayMs)
                val bytes = reply.body.toByteArray()
                client.getOutputStream().apply {
                    write("HTTP/1.1 ${reply.code} X\r\ncontent-type: application/json\r\ncontent-length: ${bytes.size}\r\nconnection: close\r\n\r\n".toByteArray())
                    write(bytes)
                    flush()
                }
            } catch (e: Exception) {
                // клиент оборвал соединение (например, по таймауту)
            }
        }
    }

    fun stop() = socket.close()
}

/**
 * Клиент ИИ-помощника на настоящем локальном HTTP-сервере: что уходит наружу, как разбирается ответ
 * и что происходит при сбоях. Любой сбой должен давать null (а не «ИИ не понял»), и быстро.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ProxyAssistantTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val accounts = listOf(AiAccount(1, listOf("Наличные")), AiAccount(2, listOf("MBank", "мбанк")))
    private val servers = ArrayList<FakeProxy>()

    @After fun stop() {
        servers.forEach { it.stop() }
    }

    private fun start(handler: (SeenRequest) -> FakeReply): FakeProxy = FakeProxy(handler).also { servers += it }

    private fun ask(url: String, online: Boolean = true, timeoutMs: Long = 5_000, text: String = "сколько на мбанке"): VoiceIntent? =
        runBlocking { ProxyAssistant(url, "tok", { online }, timeoutMs).interpret(text, "ru", today, accounts) }

    private fun okIntent(json: String) = FakeReply(200, """{"intent":$json}""")

    @Test fun answerIsMappedAndOnlyAllowedDataIsSent() {
        val seen = AtomicReference<SeenRequest>()
        val p = start { req -> seen.set(req); okIntent("""{"action":"query_account_balance","account_id":2}""") }
        assertEquals(VoiceIntent.QueryAccountBalance(AccountMatch.Found(2)), ask(p.url))
        assertEquals("tok", seen.get().headers["x-app-token"])
        val body = JSONObject(seen.get().body)
        assertEquals(setOf("text", "lang", "today", "accounts"), body.keys().asSequence().toSet())
        assertEquals("2026-12-20", body.getString("today"))
        assertEquals("сколько на мбанке", body.getString("text"))
        assertEquals(2, body.getJSONArray("accounts").length())
    }

    @Test fun modelSayingUnknownIsDifferentFromNoAnswer() {
        val p = start { okIntent("""{"action":"unknown"}""") }
        assertEquals(VoiceIntent.Unknown, ask(p.url))
    }

    @Test fun errorStatusesGiveNull() {
        for (code in listOf(400, 401, 429, 500, 502)) {
            val p = start { FakeReply(code, """{"error":"x"}""") }
            assertNull("status $code", ask(p.url))
        }
    }

    @Test fun brokenOrIncompleteBodyGivesNull() {
        assertNull(ask(start { FakeReply(200, "not json") }.url))
        assertNull(ask(start { FakeReply(200, """{"something":"else"}""") }.url))
    }

    @Test fun offlineDoesNotTouchTheNetwork() {
        val hits = AtomicInteger()
        val p = start { hits.incrementAndGet(); okIntent("""{"action":"query_total_balance"}""") }
        assertNull(ask(p.url, online = false))
        assertEquals(0, hits.get())
    }

    @Test fun noAccountsMeansNoRequest() {
        val hits = AtomicInteger()
        val p = start { hits.incrementAndGet(); FakeReply(200, "{}") }
        assertNull(runBlocking { ProxyAssistant(p.url, "tok", { true }).interpret("x", "ru", today, emptyList()) })
        assertEquals(0, hits.get())
    }

    @Test fun unreachableServerGivesNull() {
        val p = start { FakeReply(200, "{}") }
        p.stop()
        assertNull(ask(p.url))
    }

    @Test fun slowServerIsAbortedByTheTotalTimeout() {
        val p = start { FakeReply(200, """{"intent":{"action":"query_total_balance"}}""", delayMs = 4_000) }
        val t0 = System.nanoTime()
        val result = ask(p.url, timeoutMs = 300)
        val elapsedMs = (System.nanoTime() - t0) / 1_000_000
        assertNull(result)
        assertTrue("took $elapsedMs ms, the 300 ms timeout was not enforced", elapsedMs < 2_000)
    }
}
