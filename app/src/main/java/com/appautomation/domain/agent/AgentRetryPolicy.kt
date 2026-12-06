package com.appautomation.domain.agent

import com.appautomation.domain.daily.RunStatus

/**
 * AI at most once per task per day (spec Fase 1 §1.5): once the agent made a call for a task today,
 * the next MULAI does not pay for it again — it was 14 calls a day on OREBITRA. Decided from the
 * agent log, not the status, since Blocked/Stop/a crash reset the status to PENDING (review Fase 1).
 * Only a task that FAILED (AI unreachable) may use the AI again.
 */
object AgentRetryPolicy {
    const val SKIPPED_REASON = "AI sudah mencoba app ini hari ini — selesaikan manual"

    fun allowed(previous: RunStatus?, aiStepsToday: Int): Boolean = aiStepsToday == 0 || previous == RunStatus.FAILED
}
