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
    /** A server answer this young is reused, so screens opened close together read Firestore once. */
    const val MAX_AGE_MS = 10 * 60_000L
    /** After a silent server, callers get an answer at once for this long instead of each waiting [TIMEOUT_MS]. */
    const val FAIL_MS = 60_000L
    /** Server silent (a short drop): a server answer this young still beats stopping the night's run. */
    const val FALLBACK_MS = 6 * 60 * 60_000L

    /** First answer [fromServer] accepts; null when the server stays silent [timeoutMs] or the flow ends (error). */
    suspend fun <T> firstFromServer(answers: Flow<T>, timeoutMs: Long = TIMEOUT_MS, fromServer: (T) -> Boolean): T? =
        withTimeoutOrNull(timeoutMs) { answers.firstOrNull(fromServer) }
}

/** Remembers server answers by [ActiveList]'s rules; [now] is a monotonic clock (elapsedRealtime). */
class ServerMemo<T : Any>(private val now: () -> Long) {
    private val lock = Mutex()
    @Volatile var last: T? = null
        private set
    private var gotAt = 0L
    private var failedAt: Long? = null

    private fun within(since: Long, ms: Long) = now() - since in 0 until ms

    /**
     * A server answer, fetched at most once per [ActiveList.MAX_AGE_MS]; null = no server answer usable.
     * [retry] (the tester's "Coba lagi") asks the server even right after a failure.
     */
    suspend fun get(retry: Boolean = false, fetch: suspend () -> T?): T? = lock.withLock {
        last?.takeIf { within(gotAt, ActiveList.MAX_AGE_MS) }?.let { return it }
        val failedRecently = !retry && failedAt?.let { within(it, ActiveList.FAIL_MS) } == true
        val got = if (failedRecently) null else fetch()
        if (got != null) {
            last = got; gotAt = now(); failedAt = null
            return got
        }
        if (!failedRecently) failedAt = now()
        last?.takeIf { within(gotAt, ActiveList.FALLBACK_MS) }
    }
}
