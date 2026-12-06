package com.appautomation.domain.agent

import com.appautomation.domain.daily.RunStatus

/**
 * AI at most once per task per day (spec Fase 1 §1.5): a task the agent already tried and that ended
 * "Perlu manual" is not paid for again by the next MULAI — it was 14 calls a day on OREBITRA. A task
 * that FAILED (AI unreachable) may use the AI again.
 */
object AgentRetryPolicy {
    const val SKIPPED_REASON = "AI sudah mencoba app ini hari ini — selesaikan manual"

    fun allowed(previous: RunStatus?, aiStepsToday: Int): Boolean = !(previous == RunStatus.NEEDS_MANUAL && aiStepsToday > 0)
}
