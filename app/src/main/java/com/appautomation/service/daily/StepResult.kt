package com.appautomation.service.daily

import com.appautomation.data.model.DailyTask
import com.appautomation.domain.agent.AgentGoal
import com.appautomation.domain.agent.RegisterProfile
import com.appautomation.domain.daily.LoginState
import com.appautomation.service.agent.ScreenAgent

/** Outcome of one pipeline step. Reasons are operator-facing Indonesian sentences. */
sealed class StepResult {
    /**
     * [generatedCredentials]: login created by the register agent, "user:pass" or "<account> (Google)".
     * [note]: shown on the card although the task is done (e.g. "butuh akun").
     */
    data class Done(val loginState: LoginState? = null, val generatedCredentials: String? = null, val note: String? = null) : StepResult()
    /** [permanent]: will not change today (incompatible phone, app not on Play) — not retried by MULAI or the sweep. */
    data class Failed(val step: String, val reason: String, val permanent: Boolean = false) : StepResult()
    /** A phone/account problem that would hit every app (age check, Chrome signed out, storage full): pause the run once. */
    data class Blocked(val reason: String) : StepResult()
    data class NeedsManual(val step: String, val reason: String, val loginState: LoginState? = null) : StepResult()
}

/** What every step gets to work with. */
class StepContext(
    val task: DailyTask,
    val screen: ScreenActions,
    val launcher: com.appautomation.service.AppLauncher,
    val isInstalled: (String) -> Boolean,
    val openUrlInChrome: (String) -> Boolean,
    /** Called when the step moves to a new sub-step, for the progress UI/notification. */
    val onStep: (String) -> Unit,
    /** Screen agent (fase 2) for this run, or null when the AI is not available for this task. */
    val agentFactory: (() -> ScreenAgent)? = null,
    /** Why [agentFactory] is null, for the operator (e.g. AI already tried today); null = not configured. */
    val agentUnavailableReason: String? = null,
    /** Persists one agent step as it happens. */
    val onAgentStep: suspend (AgentGoal, ScreenAgent.AgentStep) -> Unit = { _, _ -> },
    /** This phone's sign-up identity (created on first use), or null to skip registering. */
    val registerProfile: suspend () -> RegisterProfile? = { null },
    /** Login the register agent created earlier for this package ("user:pass"), if any. */
    val previousLogin: suspend (String) -> String? = { null }
)

interface PipelineStep {
    suspend fun run(ctx: StepContext): StepResult
}
