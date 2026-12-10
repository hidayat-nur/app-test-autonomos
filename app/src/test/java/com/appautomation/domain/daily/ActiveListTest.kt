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

    @Test fun `a server answer is reused for 10 minutes, then fetched again`() = runTest {
        val clock = Clock(); val memo = ServerMemo<String>(clock::now)
        val (fetch, calls) = fetcher("v1", "v2")
        assertEquals("v1", memo.get(fetch = fetch))
        clock.t += 9 * 60_000L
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
}
