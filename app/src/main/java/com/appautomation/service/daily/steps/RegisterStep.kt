package com.appautomation.service.daily.steps

import com.appautomation.domain.agent.AccountScreen
import com.appautomation.domain.agent.AgentGoal
import com.appautomation.domain.agent.DoneOutcome
import com.appautomation.domain.agent.RegisterDecision
import com.appautomation.domain.daily.LoginState
import com.appautomation.service.agent.ScreenAgent
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.StepContext
import com.appautomation.service.daily.StepResult
import kotlinx.coroutines.delay

/**
 * Task without credentials (owner rule, spec Fase 1 §2.1): open the app, skip onboarding, then
 * - no account wanted → done;
 * - a Google button → the screen agent signs in with the tester's Google account;
 * - an account wanted but no Google → done, marked "butuh akun", without any AI call.
 * Never signs up by email/username.
 */
class RegisterStep : PipelineStep {

    companion object {
        private const val ONBOARDING_TAPS = 3
        const val NEEDS_ACCOUNT_NOTE = "Terpasang · butuh akun (tanpa kredensial, tidak ada tombol Google)"
        fun agentReason(reason: String, steps: Int): String = "Masuk Google AI: $steps langkah, berhenti: $reason"
    }

    override suspend fun run(ctx: StepContext): StepResult {
        ctx.onStep("Membuka app")
        // An app that does not open was never checked: a retryable failure, not a silent "Selesai".
        bringAppToFront(ctx)?.let { reason -> return StepResult.Failed("register", reason) }

        var nodes = ctx.screen.snapshot().nodes
        repeat(ONBOARDING_TAPS) {
            if (AccountScreen.asksForAccount(nodes) || AccountScreen.offersGoogle(nodes)) return@repeat
            val next = AccountScreen.onboardingButton(nodes) ?: return@repeat
            ctx.onStep("Melewati layar pembuka")
            ctx.screen.click(ctx.screen.snapshot(), next)
            delay(DailyRunTimings.APP_SETTLE)
            nodes = ctx.screen.snapshot().nodes
        }

        return when (RegisterDecision.of(AccountScreen.asksForAccount(nodes), AccountScreen.offersGoogle(nodes))) {
            RegisterDecision.NO_ACCOUNT_NEEDED -> StepResult.Done()
            RegisterDecision.NEEDS_ACCOUNT -> StepResult.Done(LoginState.NEEDS_ACCOUNT, note = NEEDS_ACCOUNT_NOTE)
            RegisterDecision.GOOGLE -> signInWithGoogle(ctx)
        }
    }

    private suspend fun signInWithGoogle(ctx: StepContext): StepResult {
        val task = ctx.task
        val factory = ctx.agentFactory
            ?: return StepResult.NeedsManual("register", "Ada tombol Google, tapi AI tidak aktif", LoginState.NEEDS_MANUAL)
        ctx.onStep("Masuk Google AI: mulai")
        val outcome = factory().run(
            ScreenAgent.Request(
                goal = AgentGoal.REGISTER, appName = task.appName, packageName = task.packageName,
                availableRoles = emptySet(), filler = { null },
                googleAccountHint = ctx.registerProfile()?.email,
                onStep = ctx.onStep,
                onLog = { step -> ctx.onAgentStep(AgentGoal.REGISTER, step) }
            )
        )
        return when (outcome) {
            is ScreenAgent.Outcome.Success -> when (outcome.outcome) {
                DoneOutcome.NO_ACCOUNT_NEEDED -> StepResult.Done()
                else -> StepResult.Done(LoginState.DONE, outcome.googleAccount?.let { "$it (Google)" })
            }
            is ScreenAgent.Outcome.Failure ->
                StepResult.NeedsManual("register", agentReason(outcome.reason, outcome.steps), LoginState.NEEDS_MANUAL)
        }
    }
}
