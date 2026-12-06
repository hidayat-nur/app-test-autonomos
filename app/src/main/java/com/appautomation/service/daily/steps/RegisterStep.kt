package com.appautomation.service.daily.steps

import android.util.Log
import com.appautomation.domain.agent.AccountScreen
import com.appautomation.domain.agent.AgentGoal
import com.appautomation.domain.agent.DoneOutcome
import com.appautomation.domain.agent.RegisterDecision
import com.appautomation.domain.daily.CardReason
import com.appautomation.domain.daily.LoginState
import com.appautomation.domain.daily.NodeSnapshot
import com.appautomation.domain.daily.SystemDialogs
import com.appautomation.service.agent.ScreenAgent
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.PipelineStep
import com.appautomation.service.daily.ScreenActions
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
        private const val TAG = "RegisterStep"
        private const val ONBOARDING_TAPS = 3
        private const val TWA_NOTE = "App web (tampil di Chrome) — akun tidak dicek otomatis"
        fun agentReason(reason: String, steps: Int): String = "Masuk Google AI: $steps langkah, berhenti: $reason"
    }

    override suspend fun run(ctx: StepContext): StepResult {
        // A web app (TWA) runs inside Chrome, so "is the app in front?" can never hold: installed is all
        // we can check, as before v1.9 (PPHTGD/AUFPOS, A71 29 Nov).
        if (ctx.launcher.isTrustedWebApp(ctx.task.packageName)) return StepResult.Done(note = TWA_NOTE)
        ctx.onStep("Membuka app")
        // An app that does not open was never checked: a retryable failure, not a silent "Selesai".
        bringAppToFront(ctx)?.let { reason -> return StepResult.Failed("register", reason) }

        var nodes = settledNodes(ctx) ?: return appGone(ctx)
        repeat(ONBOARDING_TAPS) {
            if (wantsAccount(nodes)) return@repeat
            val next = AccountScreen.onboardingButton(nodes) ?: return@repeat
            ctx.onStep("Melewati layar pembuka")
            ctx.screen.click(ctx.screen.snapshot(), next)
            delay(DailyRunTimings.AFTER_CLICK)
            nodes = settledNodes(ctx) ?: return appGone(ctx)
        }

        val decision = RegisterDecision.of(AccountScreen.asksForAccount(nodes), AccountScreen.offersGoogle(nodes))
        // Diagnostics only: button labels, never field contents.
        Log.d(TAG, "${ctx.task.packageName}: $decision (nodes=${nodes.size}, buttons=" +
            nodes.filter { it.isVisible && (it.isClickable || it.className?.endsWith("Button") == true) && it.label.isNotEmpty() && !it.isEditField }
                .joinToString { "'${it.label.take(25)}'" } + ")")
        return when (decision) {
            RegisterDecision.NO_ACCOUNT_NEEDED -> StepResult.Done()
            RegisterDecision.NEEDS_ACCOUNT -> StepResult.Done(LoginState.NEEDS_ACCOUNT, note = CardReason.NEEDS_ACCOUNT)
            RegisterDecision.GOOGLE -> signInWithGoogle(ctx)
        }
    }

    private fun wantsAccount(nodes: List<NodeSnapshot>) = AccountScreen.asksForAccount(nodes) || AccountScreen.offersGoogle(nodes)

    /**
     * The screen once something decisive shows (sign-in, Google, onboarding button), or after
     * [DailyRunTimings.ACCOUNT_SCREEN]: buttons often appear after the splash text (Play Store, 6 Des).
     */
    private suspend fun settledNodes(ctx: StepContext): List<NodeSnapshot>? {
        val pkg = ctx.task.packageName
        ctx.screen.await(DailyRunTimings.ACCOUNT_SCREEN, ScreenActions.app(pkg)) { s ->
            s.nodes.takeIf { wantsAccount(it) || AccountScreen.onboardingButton(it) != null }
        }?.let { return it }
        // A permission prompt at first launch: dismiss it (never grant) and look once more.
        if (SystemDialogs.isPermissionOrInstaller(ctx.screen.currentPackage())) {
            ctx.screen.pressBack()
            delay(DailyRunTimings.AFTER_CLICK)
        }
        // Never judge another app's screen: a crash leaves the launcher or "keeps stopping" in front (review Fase 1).
        if (ctx.screen.currentPackage() != pkg) return null
        return ctx.screen.snapshot().nodes
    }

    private fun appGone(ctx: StepContext): StepResult =
        StepResult.Failed("register", "App tertutup atau crash setelah dibuka (sekarang: ${ctx.screen.currentPackage() ?: "?"})")

    private suspend fun signInWithGoogle(ctx: StepContext): StepResult {
        val task = ctx.task
        val factory = ctx.agentFactory
            ?: return StepResult.NeedsManual("register", ctx.agentUnavailableReason ?: "Ada tombol Google, tapi AI tidak aktif", LoginState.NEEDS_MANUAL)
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
            is ScreenAgent.Outcome.Failure -> agentFailure("register", outcome.kind, agentReason(outcome.reason, outcome.steps))
        }
    }
}
