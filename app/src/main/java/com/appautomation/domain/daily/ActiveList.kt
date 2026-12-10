package com.appautomation.domain.daily

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Which web app list the phone may act on (v1.13.1). A Firestore listener answers from the phone's cache first; that
 * cache only refreshes while a screen keeps the listener up, so it can be weeks old (9 Des: new apps were installed
 * but never tested). Test and "app yang belum terpasang" therefore wait for the server's answer.
 */
object ActiveList {
    const val TIMEOUT_MS = 20_000L
    /** A server answer this young is reused without asking anything, so screens opened together read Firestore once. */
    const val MAX_AGE_MS = 2 * 60_000L
    /** Same for an answer without a fingerprint (index missing): re-checking it costs a full read, as in v1.13.1. */
    const val MAX_AGE_UNSTAMPED_MS = 10 * 60_000L
    /** After a silent server, callers get an answer at once for this long instead of each waiting [TIMEOUT_MS]. */
    const val FAIL_MS = 60_000L
    /** Server silent (a short drop): a server answer this young still beats stopping the night's run. */
    const val FALLBACK_MS = 6 * 60 * 60_000L

    /** First answer [fromServer] accepts; null when the server stays silent [timeoutMs] or the flow ends (error). */
    suspend fun <T> firstFromServer(answers: Flow<T>, timeoutMs: Long = TIMEOUT_MS, fromServer: (T) -> Boolean): T? =
        withTimeoutOrNull(timeoutMs) { answers.firstOrNull(fromServer) }
}

/**
 * Remembers server answers by [ActiveList]'s rules; [now] is a monotonic clock (elapsedRealtime).
 * [stampOf] = the answer's fingerprint (v1.14: count|sum(updatedAt) of the PUBLISHED masters). After
 * [ActiveList.MAX_AGE_MS] the server is first asked only for the fingerprint (1 read); unchanged = the answer is reused
 * instead of reading every document again (220 reads).
 */
class ServerMemo<T : Any>(private val now: () -> Long, private val stampOf: (T) -> String? = { null }) {
    private val lock = Mutex()
    @Volatile var last: T? = null
        private set
    private var gotAt = 0L
    private var failedAt: Long? = null

    private fun within(since: Long, ms: Long) = now() - since in 0 until ms

    /**
     * A server answer; null = no server answer usable. [stamp] asks the server for the current fingerprint, once per
     * call; null (no answer, query refused, no index yet) = read in full as before v1.14. [fetch] gets that same
     * fingerprint to keep with its answer. [retry] (the tester's "Coba lagi") asks the server even right after a failure.
     */
    suspend fun get(
        retry: Boolean = false,
        stamp: suspend () -> String? = { null },
        fetch: suspend (stamp: String?) -> T?
    ): T? = lock.withLock {
        val held = last
        val heldStamp = held?.let(stampOf)
        val maxAge = if (heldStamp != null) ActiveList.MAX_AGE_MS else ActiveList.MAX_AGE_UNSTAMPED_MS
        held?.takeIf { within(gotAt, maxAge) }?.let { return it }
        val failedRecently = !retry && failedAt?.let { within(it, ActiveList.FAIL_MS) } == true
        if (failedRecently) return fallback()
        val current = stamp()
        if (heldStamp != null && current == heldStamp) { gotAt = now(); failedAt = null; return held }
        val got = fetch(current)
        if (got == null) { failedAt = now(); return fallback() }
        last = got; gotAt = now(); failedAt = null
        got
    }

    private fun fallback(): T? = last?.takeIf { within(gotAt, ActiveList.FALLBACK_MS) }
}
