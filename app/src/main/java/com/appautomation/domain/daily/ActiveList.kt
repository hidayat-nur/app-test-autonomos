package com.appautomation.domain.daily

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.firstOrNull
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

    /** First answer [fromServer] accepts; null when the server stays silent [timeoutMs] or the flow ends (error). */
    suspend fun <T> firstFromServer(answers: Flow<T>, timeoutMs: Long = TIMEOUT_MS, fromServer: (T) -> Boolean): T? =
        withTimeoutOrNull(timeoutMs) { answers.firstOrNull(fromServer) }

    fun isFresh(now: Long, fetchedAt: Long, maxAgeMs: Long = MAX_AGE_MS): Boolean = now - fetchedAt in 0 until maxAgeMs
}
