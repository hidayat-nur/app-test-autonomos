package com.appautomation.domain.daily

import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    @Test fun `a server answer is reused for 10 minutes only`() {
        assertTrue(ActiveList.isFresh(now = 1_000L + 9 * 60_000L, fetchedAt = 1_000L))
        assertFalse(ActiveList.isFresh(now = 1_000L + 10 * 60_000L, fetchedAt = 1_000L))
        assertFalse("clock turned back", ActiveList.isFresh(now = 0L, fetchedAt = 1_000L))
    }
}
