package com.appautomation.service.daily.steps

import android.util.Log
import com.appautomation.domain.agent.AccountScreen
import com.appautomation.domain.agent.AgentGoal
import com.appautomation.domain.agent.DoneOutcome
import com.appautomation.domain.daily.LoginState
import com.appautomation.service.agent.ScreenAgent
import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult

/**
 * Task without credentials (fase 2, simplified): open the app; if it asks for an account, let the
 * screen agent sign up (Google first, then email if the phone has one); if that gets stuck, the task
 * becomes "Perlu manual". An app that does not ask for an account is done at no cost.
 */
class RegisterStep : PipelineStep {

    companion object {
        private const val TAG = "RegisterStep"
        fun agentReason(reason: String, steps: Int): String = "Daftar AI: $steps langkah, berhenti: $reason"
    }

    override suspend fun run(ctx: StepContext): StepResult {
        val factory = ctx.agentFactory ?: return StepResult.Done()
        val profile = ctx.registerProfile() ?: return StepResult.Done()
        val task = ctx.task
        ctx.onStep("Membuka app")
        bringAppToFront(ctx)?.let { reason ->
            // Installed is what the task needs; a launch hiccup is not worth a red card here.
            Log.w(TAG, "skip register for ${task.packageName}: $reason")
            return StepResult.Done()
        }
        if (!AccountScreen.asksForAccount(ctx.screen.snapshot().nodes)) return StepResult.Done()

        ctx.onStep("Daftar AI: mulai")
        val outcome = factory().run(
            ScreenAgent.Request(
                goal = AgentGoal.REGISTER, appName = task.appName, packageName = task.packageName,
                availableRoles = profile.roles, filler = profile::fill,
                onStep = ctx.onStep,
                onLog = { step -> ctx.onAgentStep(AgentGoal.REGISTER, step) }
            )
        )
        return when (outcome) {
            is ScreenAgent.Outcome.Success -> when (outcome.outcome) {
                DoneOutcome.NO_ACCOUNT_NEEDED -> StepResult.Done()
                else -> StepResult.Done(LoginState.DONE, profile.loginAfterRegister(outcome.typedRoles, outcome.googleAccount))
            }
            is ScreenAgent.Outcome.Failure ->
                StepResult.NeedsManual("register", agentReason(outcome.reason, outcome.steps), LoginState.NEEDS_MANUAL)
        }
    }
}
