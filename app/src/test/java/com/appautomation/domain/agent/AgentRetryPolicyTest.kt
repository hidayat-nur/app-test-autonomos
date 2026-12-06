package com.appautomation.domain.agent

import com.appautomation.domain.daily.RunStatus
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec Fase 1 §1.5: AI at most once per task per day; a network failure may still be retried. */
class AgentRetryPolicyTest {

    @Test fun `first try of the day uses AI`() {
        assertTrue(AgentRetryPolicy.allowed(previous = null, aiStepsToday = 0))
        assertTrue(AgentRetryPolicy.allowed(previous = RunStatus.PENDING, aiStepsToday = 0))
    }

    @Test fun `AI already tried and the task ended manual - no second AI run today`() =
        assertFalse(AgentRetryPolicy.allowed(previous = RunStatus.NEEDS_MANUAL, aiStepsToday = 8))

    @Test fun `manual without any AI call (heuristics only) may still use AI`() =
        assertTrue(AgentRetryPolicy.allowed(previous = RunStatus.NEEDS_MANUAL, aiStepsToday = 0))

    @Test fun `a network failure is retried with AI`() =
        assertTrue(AgentRetryPolicy.allowed(previous = RunStatus.FAILED, aiStepsToday = 3))

    // Review Fase 1: Blocked/Stop/a crash reset the row to PENDING — that must not buy a second AI run.
    @Test fun `a task reset to pending after an AI try today does not use AI again`() =
        assertFalse(AgentRetryPolicy.allowed(previous = RunStatus.PENDING, aiStepsToday = 5))
}
