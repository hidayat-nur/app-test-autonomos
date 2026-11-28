package com.appautomation.service.agent

import android.util.Log
import com.appautomation.domain.agent.AgentAction
import com.appautomation.domain.agent.AgentGoal
import com.appautomation.domain.agent.AgentGuard
import com.appautomation.domain.agent.AgentLoopPolicy
import com.appautomation.domain.agent.AgentRequestBuilder
import com.appautomation.domain.agent.AgentResponseParser
import com.appautomation.domain.agent.DoneOutcome
import com.appautomation.domain.agent.ScreenDigest
import com.appautomation.domain.agent.FieldRole
import com.appautomation.domain.agent.InputCommit
import com.appautomation.domain.agent.ScrollDir
import com.appautomation.service.AutomationAccessibilityService
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.ScreenActions
import kotlinx.coroutines.delay
import java.io.IOException

/**
 * The observe → decide → guard → act loop (spec fase 2 §3). Only ever touches the target app
 * (plus the Google account chooser while registering). Values for fields come from [Request.filler];
 * the model only names roles. Every model call is reported through [Request.onLog] as it happens.
 */
class ScreenAgent(
    private val client: DeepSeekClient,
    private val service: AutomationAccessibilityService,
    private val screen: ScreenActions
) {
    companion object {
        private const val TAG = "ScreenAgent"
        const val GMS = "com.google.android.gms"
        private val SYSTEM_DIALOGS = setOf("com.google.android.permissioncontroller", "com.android.packageinstaller", "com.android.permissioncontroller")
        private const val MAX_SYSTEM_DIALOGS = 2
    }

    class Request(
        val goal: AgentGoal,
        val appName: String,
        val packageName: String,
        val availableRoles: Set<FieldRole>,
        /** Real value for a role, or null when this device has none. Never logged. */
        val filler: (FieldRole) -> String?,
        /** REGISTER: pick the profile's account on the Google chooser that is on screen. */
        val chooseGoogleAccount: (suspend (ScreenActions.Screen) -> Boolean)? = null,
        /** REGISTER: block until an SMS code arrives (or null on timeout). */
        val awaitOtp: (suspend () -> String?)? = null,
        val onStep: (String) -> Unit = {},
        val onLog: suspend (AgentStep) -> Unit = {}
    )

    /** One model call, for Room/Riwayat. [action] is the short description, never a field value. */
    data class AgentStep(val no: Int, val action: String, val verdict: String, val tokensIn: Int, val tokensOut: Int, val latencyMs: Long)

    sealed class Outcome {
        abstract val steps: Int
        abstract val tokensIn: Int
        abstract val tokensOut: Int
        data class Success(val outcome: DoneOutcome, override val steps: Int, override val tokensIn: Int, override val tokensOut: Int) : Outcome()
        data class Failure(val reason: String, override val steps: Int, override val tokensIn: Int, override val tokensOut: Int) : Outcome()
    }

    suspend fun run(req: Request): Outcome {
        val dm = service.resources.displayMetrics
        val policy = AgentLoopPolicy(req.goal, req.availableRoles, dm.widthPixels, dm.heightPixels)
        val scope = ScreenActions.Scope { it == req.packageName || (req.goal == AgentGoal.REGISTER && it == GMS) }
        val label = if (req.goal == AgentGoal.LOGIN) "Login AI" else "Daftar AI"
        var tokensIn = 0
        var tokensOut = 0
        var steps = 0
        var systemDialogs = 0
        var otp: String? = null
        fun fail(reason: String) = Outcome.Failure(reason, steps, tokensIn, tokensOut)

        while (true) {
            val current = screen.currentPackage()
            if (current in SYSTEM_DIALOGS && systemDialogs < MAX_SYSTEM_DIALOGS) {
                // Runtime-permission prompt: dismiss, never grant on the app's behalf (SPEC §8).
                systemDialogs++
                screen.pressBack(); delay(DailyRunTimings.AFTER_CLICK)
                continue
            }
            if (!scope.allows(current)) return fail("keluar dari app (sekarang: ${current ?: "?"})")

            val obs = Observer.capture(screen, service, withImage = true)
            if (!scope.allows(obs.screen.packageName)) return fail("keluar dari app (sekarang: ${obs.screen.packageName ?: "?"})")
            policy.onScreen(obs.digest.hash)
            policy.stopReason()?.let { return fail(it) }

            val ctx = policy.context(req.appName, obs.digest.lines)
            req.onStep("$label: langkah ${ctx.stepNo}/${AgentGuard.MAX_STEPS}")
            val reply = try {
                client.complete(AgentRequestBuilder.build(ctx, obs.imageJpegBase64))
            } catch (e: IOException) {
                Log.w(TAG, "model call failed", e)
                return fail("AI tidak terjangkau: ${e.message?.take(80) ?: "jaringan"}")
            }
            steps++
            tokensIn += reply.tokensIn
            tokensOut += reply.tokensOut

            val action = AgentResponseParser.parse(reply.content)
            val verdict = AgentGuard.check(action, obs.digest, policy.guardState(obs.imageJpegBase64 != null))
            val verdictText = when (verdict) { is AgentGuard.Verdict.Allow -> "ok"; is AgentGuard.Verdict.Reject -> "ditolak: ${verdict.reason}" }
            req.onLog(AgentStep(ctx.stepNo, policy.describe(action), verdictText, reply.tokensIn, reply.tokensOut, reply.latencyMs))
            Log.d(TAG, "step ${ctx.stepNo}: ${policy.describe(action)} -> $verdictText (${reply.latencyMs} ms, nodes=${obs.digest.lines.size}, img=${obs.imageJpegBase64 != null})")

            if (verdict is AgentGuard.Verdict.Reject) {
                if (verdict.fatal) return fail(verdict.reason)
                policy.recordRejected(action, verdict.reason)
                continue
            }
            val repeat = policy.repeatRejection(action)
            if (repeat != null) {
                req.onLog(AgentStep(ctx.stepNo, policy.describe(action), "ditolak: $repeat", 0, 0, 0))
                policy.recordRejected(action, repeat)
                continue
            }

            var executedLabel = policy.describe(action)
            when (action) {
                is AgentAction.GiveUp -> return fail(action.reason)
                is AgentAction.Done -> return Outcome.Success(action.outcome, steps, tokensIn, tokensOut)
                is AgentAction.Tap -> {
                    val e = obs.digest.find(action.node) ?: continue
                    executedLabel = "tap[${action.node}] \"${e.label.take(30)}\""
                    screen.click(obs.screen, e.node)
                }
                is AgentAction.TapXy -> service.performClick(action.x.toFloat(), action.y.toFloat())
                is AgentAction.Type -> {
                    val e = obs.digest.find(action.node) ?: continue
                    val value = (if (action.role == FieldRole.OTP) otp else null) ?: req.filler(action.role)
                    if (value.isNullOrEmpty()) { policy.recordRejected(action, "nilai ${action.role.name.lowercase()} tidak tersedia"); continue }
                    if (!screen.setText(obs.screen, e.node, value)) { policy.recordRejected(action, "field tidak bisa diisi"); continue }
                    if (InputCommit.commitWithEnter(obs.digest, e.id)) screen.commitInput(obs.screen, e.node)
                }
                is AgentAction.TypeText -> {
                    val e = obs.digest.find(action.node) ?: continue
                    if (!screen.setText(obs.screen, e.node, action.text)) { policy.recordRejected(action, "field tidak bisa diisi"); continue }
                    if (InputCommit.commitWithEnter(obs.digest, e.id)) screen.commitInput(obs.screen, e.node)
                }
                is AgentAction.Scroll -> if (action.dir == ScrollDir.DOWN) screen.scrollDown() else service.scrollUp()
                AgentAction.Back -> screen.pressBack()
                AgentAction.ChooseGoogleAccount -> {
                    val ok = req.chooseGoogleAccount?.invoke(obs.screen) ?: false
                    if (!ok) { policy.recordRejected(action, "akun Google profil tidak ada di pemilih"); continue }
                }
                AgentAction.WaitOtp -> {
                    req.onStep("$label: menunggu SMS OTP")
                    otp = req.awaitOtp?.invoke()
                    if (otp == null) { policy.recordRejected(action, "kode OTP tidak masuk"); continue }
                }
            }
            policy.recordExecuted(action, executedLabel)
            awaitScreenChange(obs.digest.hash)
        }
    }

    /**
     * Verify step of the loop: give the app up to [DailyRunTimings.AGENT_SETTLE_MAX] to react
     * (page loads, drawers), then a short pause for animations. Nodes only — no screenshot here.
     */
    private suspend fun awaitScreenChange(previousHash: Int) {
        val deadline = System.currentTimeMillis() + DailyRunTimings.AGENT_SETTLE_MAX
        while (System.currentTimeMillis() < deadline) {
            delay(DailyRunTimings.AGENT_SETTLE_POLL)
            val hash = ScreenDigest.of(screen.snapshot().nodes).hash
            if (hash != previousHash) break
        }
        delay(DailyRunTimings.AGENT_SETTLE)
    }
}
