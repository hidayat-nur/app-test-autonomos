package com.appautomation.domain.daily

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ActiveListTest {

    /** Stand-in for MasterAppRepository.ActivePackages: null packages = the listener's error. */
    private data class Answer(val packages: Set<String>?, val fromCache: Boolean)
    private val fromServer: (Answer) -> Boolean = { it.packages != null && !it.fromCache }

    @Test fun `the stale cache is skipped for the server answer`() = runTest {
        val cache = Answer(setOf("old.app"), fromCache = true)
        val server = Answer(setOf("old.app", "new.app"), fromCache = false)
        assertEquals(server, ActiveList.firstFromServer(flowOf(cache, server), fromServer = fromServer))
    }

    @Test fun `only the cache answers - nothing, not the cache`() = runTest {
        val silent = flow { emit(Answer(setOf("old.app"), fromCache = true)); awaitCancellation() }
        assertNull(ActiveList.firstFromServer(silent, fromServer = fromServer))
    }

    @Test fun `an empty list from the server is a real answer`() = runTest {
        val empty = Answer(emptySet(), fromCache = false)
        assertEquals(empty, ActiveList.firstFromServer(flowOf(empty), fromServer = fromServer))
    }

    @Test fun `a listener error ends with nothing`() = runTest {
        assertNull(ActiveList.firstFromServer(flowOf(Answer(null, fromCache = false)), fromServer = fromServer))
    }

    private class Clock(var t: Long = 1_000L) { fun now() = t }
    private fun fetcher(vararg answers: String?): Pair<suspend () -> String?, () -> Int> {
        var calls = 0
        return Pair({ answers.getOrNull(calls++) }, { calls })
    }

    @Test fun `a server answer is reused for 2 minutes, then fetched again`() = runTest {
        val clock = Clock(); val memo = ServerMemo<String>(clock::now)
        val (fetch, calls) = fetcher("v1", "v2")
        assertEquals("v1", memo.get(fetch = fetch))
        clock.t += 60_000L
        assertEquals("v1", memo.get(fetch = fetch))
        assertEquals(1, calls())
        clock.t += 60_000L
        assertEquals("v2", memo.get(fetch = fetch))
        assertEquals("v2", memo.last)
    }

    @Test fun `a silent server is not asked again for a minute`() = runTest {
        val clock = Clock(); val memo = ServerMemo<String>(clock::now)
        val (fetch, calls) = fetcher(null, null, "v1")
        assertNull(memo.get(fetch = fetch))
        assertNull(memo.get(fetch = fetch))
        assertEquals("callers do not each wait 20 s", 1, calls())
        clock.t += 60_000L
        assertNull(memo.get(fetch = fetch))
        clock.t += 60_000L
        assertEquals("v1", memo.get(fetch = fetch))
    }

    @Test fun `Coba lagi asks the server even right after a failure`() = runTest {
        val memo = ServerMemo<String>(Clock()::now)
        val (fetch, calls) = fetcher(null, "v1")
        assertNull(memo.get(fetch = fetch))
        assertEquals("v1", memo.get(retry = true, fetch = fetch))
        assertEquals(2, calls())
    }

    @Test fun `a short drop falls back to a server answer under 6 hours old, never older`() = runTest {
        val clock = Clock(); val memo = ServerMemo<String>(clock::now)
        val (fetch, _) = fetcher("v1", null, null)
        memo.get(fetch = fetch)
        clock.t += 60 * 60_000L
        assertEquals("v1", memo.get(fetch = fetch))
        clock.t += 5 * 60 * 60_000L
        assertNull(memo.get(fetch = fetch))
    }

    /** Answers "list@stamp": the stamp is what the server's fingerprint query would say for that list. */
    private fun stamped(clock: Clock) = ServerMemo<String>(clock::now) { it.substringAfter('@') }

    @Test fun `an unchanged fingerprint reuses the list without reading every document`() = runTest {
        val clock = Clock(); val memo = stamped(clock)
        val (fetch, calls) = fetcher("a,b@2|10", "a,b,c@3|15")
        var stamps = 0
        assertEquals("a,b@2|10", memo.get(stamp = { stamps++; "2|10" }, fetch = fetch))
        clock.t += 3 * 60 * 60_000L
        assertEquals("a,b@2|10", memo.get(stamp = { stamps++; "2|10" }, fetch = fetch))
        assertEquals("1 full read, 1 fingerprint", Pair(1, 1), Pair(calls(), stamps))
        clock.t += 60 * 60_000L
        assertEquals("confirmed again: the 6 h fallback restarts", "a,b@2|10", memo.get(stamp = { null }, fetch = fetch))
    }

    @Test fun `a changed fingerprint reads the list again`() = runTest {
        val clock = Clock(); val memo = stamped(clock)
        val (fetch, calls) = fetcher("a,b@2|10", "a,b,c@3|15")
        memo.get(stamp = { "2|10" }, fetch = fetch)
        clock.t += 5 * 60_000L
        assertEquals("a,b,c@3|15", memo.get(stamp = { "3|15" }, fetch = fetch))
        assertEquals(2, calls())
    }

    @Test fun `a silent fingerprint counts as a failure, without waiting for the full read too`() = runTest {
        val clock = Clock(); val memo = stamped(clock)
        val (fetch, calls) = fetcher("a@1|1", "b@1|2")
        memo.get(fetch = fetch)
        clock.t += 5 * 60_000L
        assertEquals("fallback: the held server answer", "a@1|1", memo.get(stamp = { null }, fetch = fetch))
        assertEquals(1, calls())
        var stamps = 0
        assertEquals("a@1|1", memo.get(stamp = { stamps++; "9|9" }, fetch = fetch))
        assertEquals("not asked again for a minute", 0, stamps)
    }

    @Test fun `an answer without a fingerprint is always read in full`() = runTest {
        val clock = Clock(); val memo = ServerMemo<String>(clock::now) { null }
        val (fetch, calls) = fetcher("v1", "v2")
        memo.get(stamp = { "x" }, fetch = fetch)
        clock.t += 5 * 60_000L
        assertEquals("v2", memo.get(stamp = { "x" }, fetch = fetch))
        assertEquals(2, calls())
    }
}
