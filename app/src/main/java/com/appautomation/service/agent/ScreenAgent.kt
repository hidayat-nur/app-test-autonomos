package com.appautomation.service.agent

import android.util.Log
import com.appautomation.domain.agent.AgentAction
import com.appautomation.domain.agent.AgentFailureKind
import com.appautomation.domain.agent.AiBreaker
import com.appautomation.domain.agent.AgentGoal
import com.appautomation.domain.agent.AgentGuard
import com.appautomation.domain.agent.AgentLoopPolicy
import com.appautomation.domain.agent.AgentRequestBuilder
import com.appautomation.domain.agent.AgentResponseParser
import com.appautomation.domain.agent.DoneOutcome
import com.appautomation.domain.agent.ScreenDigest
import com.appautomation.domain.daily.SystemDialogs
import com.appautomation.domain.agent.FieldRole
import com.appautomation.domain.agent.InputCommit
import com.appautomation.domain.agent.ScrollDir
import com.appautomation.service.AutomationAccessibilityService
import com.appautomation.service.daily.DailyRunTimings
import com.appautomation.service.daily.ScreenActions
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import java.io.IOException

/**
 * The observe → decide → guard → act loop (spec fase 2 §3). Only ever touches the target app
 * (plus the Google account chooser for Google sign-in). Values for fields come from [Request.filler];
 * the model only names roles. Every model call is reported through [Request.onLog] as it happens.
 */
class ScreenAgent(
    private val client: DeepSeekClient,
    private val service: AutomationAccessibilityService,
    private val screen: ScreenActions,
    /** Shared by every agent of one run: once open, no more model calls this run. */
    private val breaker: AiBreaker = AiBreaker()
) {
    companion object {
        private const val TAG = "ScreenAgent"
        const val GMS = "com.google.android.gms"
        private const val MAX_SYSTEM_DIALOGS = 2
        private val EMAIL_IN = Regex("[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}")

        /** The target app, plus Google's account chooser (Google sign-in is allowed for login and sign-in alike). */
        fun inScope(current: String?, target: String): Boolean = current == target || current == GMS
    }

    class Request(
        val goal: AgentGoal,
        val appName: String,
        val packageName: String,
        val availableRoles: Set<FieldRole>,
        /** Real value for a role, or null when this device has none. Never logged. */
        val filler: (FieldRole) -> String?,
        /** Tester's Google account to pick on the chooser (operator-set), or null for the first one. */
        val googleAccountHint: String? = null,
        val onStep: (String) -> Unit = {},
        val onLog: suspend (AgentStep) -> Unit = {}
    )

    /** One model call, for Room/Riwayat. [action] is the short description, never a field value. */
    data class AgentStep(val no: Int, val action: String, val verdict: String, val tokensIn: Int, val tokensOut: Int, val latencyMs: Long)

    sealed class Outcome {
        abstract val steps: Int
        abstract val tokensIn: Int
        abstract val tokensOut: Int
        /** [typedRoles] and [googleAccount] tell the caller which login the app now knows (register). */
        data class Success(
            val outcome: DoneOutcome, override val steps: Int, override val tokensIn: Int, override val tokensOut: Int,
            val typedRoles: Set<FieldRole> = emptySet(), val googleAccount: String? = null
        ) : Outcome()
        data class Failure(
            val reason: String, override val steps: Int, override val tokensIn: Int, override val tokensOut: Int,
            val kind: AgentFailureKind = AgentFailureKind.GAVE_UP
        ) : Outcome()
    }

    suspend fun run(req: Request): Outcome {
        val dm = service.resources.displayMetrics
        val policy = AgentLoopPolicy(req.goal, req.availableRoles, dm.widthPixels, dm.heightPixels, req.googleAccountHint)
        val scope = ScreenActions.Scope { inScope(it, req.packageName) }
        val label = if (req.goal == AgentGoal.LOGIN) "Login AI" else "Daftar AI"
        var tokensIn = 0
        var tokensOut = 0
        var steps = 0
        var systemDialogs = 0
        val typedRoles = HashSet<FieldRole>()
        var googleAccount: String? = null
        fun fail(reason: String, kind: AgentFailureKind = AgentFailureKind.GAVE_UP) = Outcome.Failure(reason, steps, tokensIn, tokensOut, kind)

        while (true) {
            val current = screen.currentPackage()
            if (SystemDialogs.isPermissionOrInstaller(current) && systemDialogs < MAX_SYSTEM_DIALOGS) {
                // Runtime-permission prompt: dismiss, never grant on the app's behalf (SPEC §8).
                systemDialogs++
                screen.pressBack(); delay(DailyRunTimings.AFTER_CLICK)
                continue
            }
            if (!scope.allows(current)) return fail("keluar dari app (sekarang: ${current ?: "?"})")

            // Before the screenshot: no point capturing a screen no model will see.
            breaker.kind?.let { return fail(breaker.reason ?: "AI dimatikan", it) }
            val obs = Observer.capture(screen, service, withImage = policy::wantsImage, inScope = scope::allows)
            if (!scope.allows(obs.screen.packageName)) return fail("keluar dari app (sekarang: ${obs.screen.packageName ?: "?"})")
            policy.onScreen(obs.digest.hash)
            policy.stopReason()?.let { return fail(it) }

            val ctx = policy.context(req.appName, obs.digest.lines)
            req.onStep("$label: langkah ${ctx.stepNo}/${AgentGuard.MAX_STEPS}")
            val reply = try {
                client.complete(AgentRequestBuilder.build(ctx, obs.imageJpegBase64)).also { breaker.onSuccess() }
            } catch (e: DeepSeekClient.QuotaException) {
                breaker.onFailure(quota = true)
                return fail(breaker.reason ?: "kuota AI hari ini habis", AgentFailureKind.QUOTA)
            } catch (e: IOException) {
                Log.w(TAG, "model call failed", e)
                breaker.onFailure(quota = false)
                return fail("AI tidak terjangkau: ${e.message?.take(80) ?: "jaringan"}", AgentFailureKind.NETWORK)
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

            // The model call took time: act only on the screen it saw, in the app it saw (review fase 2 #4/#5).
            currentCoroutineContext().ensureActive()
            if (action !is AgentAction.GiveUp && action !is AgentAction.Done) {
                val now = screen.currentPackage()
                if (!scope.allows(now)) return fail("keluar dari app sebelum aksi (sekarang: ${now ?: "?"})")
                val fresh = ScreenDigest.of(screen.snapshot().nodes, scope::allows)
                val target = when (action) {
                    is AgentAction.Tap -> obs.digest.find(action.node)
                    is AgentAction.Type -> obs.digest.find(action.node)
                    is AgentAction.TypeText -> obs.digest.find(action.node)
                    else -> null
                }
                // Tap/type: the target must still be where the model saw it (a rotating banner elsewhere is fine).
                // Coordinates: nothing on screen may have changed.
                val stale = when {
                    target != null -> !fresh.stillShows(target)
                    action is AgentAction.TapXy -> fresh.hash != obs.digest.hash
                    else -> false
                }
                if (stale) {
                    policy.recordRejected(action, "layar berubah sebelum aksi; lihat lagi")
                    continue
                }
            }
            var executedLabel = policy.describe(action)
            when (action) {
                is AgentAction.GiveUp -> return fail(action.reason)
                is AgentAction.Done -> return Outcome.Success(action.outcome, steps, tokensIn, tokensOut, typedRoles.toSet(), googleAccount)
                is AgentAction.Tap -> {
                    val e = obs.digest.find(action.node) ?: continue
                    executedLabel = "tap[${action.node}] \"${e.label.take(30)}\""
                    // On the Google account chooser the tapped row names the account the app is now tied to.
                    if (obs.screen.packageName == GMS) EMAIL_IN.find(e.label)?.let { googleAccount = it.value }
                    screen.click(obs.screen, e.node)
                }
                is AgentAction.TapXy -> service.performClick(action.x.toFloat(), action.y.toFloat())
                is AgentAction.Type -> {
                    val e = obs.digest.find(action.node) ?: continue
                    val value = req.filler(action.role)
                    if (value.isNullOrEmpty()) { policy.recordRejected(action, "nilai ${action.role.name.lowercase()} tidak tersedia"); continue }
                    if (!screen.setText(obs.screen, e.node, value)) { policy.recordRejected(action, "field tidak bisa diisi"); continue }
                    typedRoles += action.role
                    if (InputCommit.commitWithEnter(obs.digest, e.id)) screen.commitInput(obs.screen, e.node)
                }
                is AgentAction.TypeText -> {
                    val e = obs.digest.find(action.node) ?: continue
                    if (!screen.setText(obs.screen, e.node, action.text)) { policy.recordRejected(action, "field tidak bisa diisi"); continue }
                    if (InputCommit.commitWithEnter(obs.digest, e.id)) screen.commitInput(obs.screen, e.node)
                }
                is AgentAction.Scroll -> if (action.dir == ScrollDir.DOWN) screen.scrollDown() else service.scrollUp()
                AgentAction.Back -> screen.pressBack()
            }
            policy.recordExecuted(action, executedLabel)
            awaitScreenChange(obs.digest.hash, scope::allows)
        }
    }

    /**
     * Verify step of the loop: give the app up to [DailyRunTimings.AGENT_SETTLE_MAX] to react
     * (page loads, drawers), then a short pause for animations. Nodes only — no screenshot here.
     */
    private suspend fun awaitScreenChange(previousHash: Int, inScope: (String?) -> Boolean) {
        val deadline = System.currentTimeMillis() + DailyRunTimings.AGENT_SETTLE_MAX
        while (System.currentTimeMillis() < deadline) {
            delay(DailyRunTimings.AGENT_SETTLE_POLL)
            val hash = ScreenDigest.of(screen.snapshot().nodes, inScope).hash
            if (hash != previousHash) break
        }
        delay(DailyRunTimings.AGENT_SETTLE)
    }
}
