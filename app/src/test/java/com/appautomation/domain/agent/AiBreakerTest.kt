package com.appautomation.domain.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AiBreakerTest {

    @Test fun `three network failures in a row switch AI off for the run`() {
        val b = AiBreaker()
        repeat(2) { b.onFailure(quota = false) }
        assertFalse(b.isOpen)
        b.onFailure(quota = false)
        assertTrue(b.isOpen)
        assertEquals(AgentFailureKind.NETWORK, b.kind)
    }

    @Test fun `a success in between resets the count`() {
        val b = AiBreaker()
        repeat(2) { b.onFailure(quota = false) }
        b.onSuccess()
        repeat(2) { b.onFailure(quota = false) }
        assertFalse(b.isOpen)
        assertNull(b.reason)
    }

    @Test fun `quota used up switches AI off at once`() {
        val b = AiBreaker()
        b.onFailure(quota = true)
        assertTrue(b.isOpen)
        assertEquals(AgentFailureKind.QUOTA, b.kind)
        assertTrue(b.reason!!.contains("kuota"))
    }
}
