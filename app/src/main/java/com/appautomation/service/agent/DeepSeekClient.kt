package com.appautomation.service.agent

import com.google.gson.JsonObject
import com.google.gson.JsonParser
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL

/**
 * Minimal OpenAI-compatible chat client for DeepSeek (plain JVM, so it runs in unit tests). Since
 * Fase 1 it talks to the admin-web proxy ([endpoint]): the API key stays on the server, the app sends
 * its own [token] and this phone's id, and a 429 means the daily quota is used up.
 * One retry when the request never got an answer (network); any HTTP error — 5xx included — is
 * reported as-is, since the proxy may already have paid for it (review Fase 1).
 */
class DeepSeekClient(
    private val endpoint: String,
    private val token: String,
    private val deviceId: () -> String,
    /** Longer than the proxy's own 20 s upstream timeout: the phone never abandons a call the server pays for. */
    private val timeoutMs: Int = 30_000
) {
    data class Reply(val content: String, val tokensIn: Int, val tokensOut: Int, val latencyMs: Long)

    open class ApiException(val status: Int, message: String) : IOException("DeepSeek $status: $message")

    /** The proxy refused: this phone (or all phones) used today's AI quota. */
    class QuotaException(detail: String) : ApiException(429, "kuota AI hari ini habis ($detail)")

    val isConfigured: Boolean get() = endpoint.isNotBlank() && token.isNotBlank()

    suspend fun complete(body: JsonObject): Reply = withContext(Dispatchers.IO) {
        var last: IOException? = null
        repeat(2) { attempt ->
            try {
                return@withContext once(body)
            } catch (e: ApiException) {
                throw e
            } catch (e: IOException) {
                if (attempt == 1) throw e
                last = e
            }
        }
        throw last ?: IOException("DeepSeek: gagal tanpa detail")
    }

    private fun once(body: JsonObject): Reply {
        val started = System.currentTimeMillis()
        val conn = (URL(endpoint).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            doOutput = true
            setRequestProperty("Content-Type", "application/json")
            setRequestProperty("Authorization", "Bearer $token")
            setRequestProperty("X-Device-Id", deviceId())
        }
        try {
            conn.outputStream.use { it.write(body.toString().toByteArray(Charsets.UTF_8)) }
            val status = conn.responseCode
            val text = (if (status in 200..299) conn.inputStream else conn.errorStream)?.bufferedReader()?.use { it.readText() } ?: ""
            if (status == 429) throw QuotaException(text.take(80))
            if (status !in 200..299) throw ApiException(status, text.take(300))
            // A captive portal or proxy can answer 200 with HTML: treat any unreadable body as a network
            // problem (→ "Perlu manual"), never as a crash that marks the task red (review fase 2 #6).
            try {
                val json = JsonParser.parseString(text).asJsonObject
                val content = json.getAsJsonArray("choices")?.firstOrNull()?.asJsonObject
                    ?.getAsJsonObject("message")?.get("content")?.takeIf { !it.isJsonNull }?.asString ?: ""
                val usage = json.get("usage")?.takeIf { it.isJsonObject }?.asJsonObject
                return Reply(
                    content = content,
                    tokensIn = usage?.get("prompt_tokens")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                    tokensOut = usage?.get("completion_tokens")?.takeIf { !it.isJsonNull }?.asInt ?: 0,
                    latencyMs = System.currentTimeMillis() - started
                )
            } catch (e: Exception) {
                throw IOException("jawaban server tidak terbaca: ${text.take(80)}", e)
            }
        } finally {
            conn.disconnect()
        }
    }
}
