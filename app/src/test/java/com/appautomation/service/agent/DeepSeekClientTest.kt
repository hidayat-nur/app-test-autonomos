package com.appautomation.service.agent

import com.google.gson.JsonObject
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.net.ServerSocket
import kotlin.concurrent.thread

/** The app talks to the admin-web proxy (spec Fase 1 §2.3): token + device id headers, 429 = our daily quota. */
class DeepSeekClientTest {

    private var server: ServerSocket? = null
    private val seen = java.util.concurrent.ConcurrentHashMap<String, String>()

    /** One-shot HTTP server: records the headers of the first request, answers [status] + [body]. */
    private fun serve(status: Int, body: String): String {
        val s = ServerSocket(0)
        server = s
        thread(isDaemon = true) {
            s.accept().use { c ->
                val input = c.getInputStream().bufferedReader()
                var length = 0
                while (true) {
                    val line = input.readLine() ?: break
                    if (line.isEmpty()) break
                    val (name, value) = line.split(":", limit = 2).let { it[0].trim().lowercase() to it.getOrElse(1) { "" }.trim() }
                    seen[name] = value
                    if (name == "content-length") length = value.toInt()
                }
                repeat(length) { input.read() }
                val bytes = body.toByteArray()
                c.getOutputStream().write("HTTP/1.1 $status X\r\nContent-Type: application/json\r\nContent-Length: ${bytes.size}\r\nConnection: close\r\n\r\n".toByteArray() + bytes)
            }
        }
        return "http://127.0.0.1:${s.localPort}/api/ai/chat"
    }

    @After fun stop() { server?.close() }

    @Test fun `sends the app token and the device id, reads the reply`() = runBlocking {
        val url = serve(200, """{"choices":[{"message":{"content":"{\"action\":\"back\"}"}}],"usage":{"prompt_tokens":10,"completion_tokens":3}}""")
        val reply = DeepSeekClient(url, "tok", { "dev-12345678" }).complete(JsonObject())
        assertEquals("Bearer tok", seen["authorization"])
        assertEquals("dev-12345678", seen["x-device-id"])
        assertEquals("{\"action\":\"back\"}", reply.content)
        assertEquals(10, reply.tokensIn)
    }

    @Test fun `429 from the proxy is the daily quota`() = runBlocking {
        val url = serve(429, """{"error":"quota","scope":"device"}""")
        try {
            DeepSeekClient(url, "tok", { "dev-12345678" }).complete(JsonObject())
            fail("expected QuotaException")
        } catch (e: DeepSeekClient.QuotaException) {
            assertTrue(e.message!!.contains("kuota"))
        }
    }

    @Test fun `not configured without url or token`() {
        assertEquals(false, DeepSeekClient("", "tok", { "d" }).isConfigured)
        assertEquals(false, DeepSeekClient("https://x", "", { "d" }).isConfigured)
        assertEquals(true, DeepSeekClient("https://x", "tok", { "d" }).isConfigured)
    }

    // Review Fase 1: a 5xx from the proxy already reached DeepSeek or was refused on purpose; retrying pays twice.
    @Test fun `a 5xx from the proxy is not retried`() = runBlocking {
        val url = serve(503, """{"error":"not configured"}""")   // one-shot server: a retry would hang/fail differently
        try {
            DeepSeekClient(url, "tok", { "dev-12345678" }).complete(JsonObject())
            fail("expected ApiException")
        } catch (e: DeepSeekClient.ApiException) {
            assertEquals(503, e.status)
        }
    }
}
