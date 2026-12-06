package com.appautomation.domain.agent

/**
 * Bookkeeping of one agent run, kept pure so the stop rules are unit-tested: step budget,
 * "screen did not change" counter, Back budget, reject streak, and the history shown to the model.
 */
class AgentLoopPolicy(
    private val goal: AgentGoal,
    private val availableRoles: Set<FieldRole>,
    private val screenWidth: Int,
    private val screenHeight: Int,
    private val googleAccountHint: String? = null
) {
    companion object {
        const val MAX_REJECTS_IN_ROW = 3
        private val CODE_FIELD = Regex("captcha|kode|code|verif|otp|=")
    }

    private var stepNo = 1
    private var sameDigestCount = 0
    private var backsUsed = 0
    private var rejectsInRow = 0
    private var lastHash: Int? = null
    private var lastExecuted = false
    private var lastReject: String? = null
    private var lastExecutedAction: AgentAction? = null
    private val history = ArrayList<String>()

    /** Call once per loop iteration with the digest hash of the freshly observed screen. */
    fun onScreen(hash: Int) {
        when {
            hash != lastHash -> sameDigestCount = 0          // any change counts, even after a rejected action
            lastExecuted -> sameDigestCount++               // we acted and nothing moved
        }
        lastHash = hash
        lastExecuted = false
    }

    /** Why the run must stop before asking the model again, or null to continue. */
    fun stopReason(): String? = when {
        stepNo > AgentGuard.MAX_STEPS -> "batas ${AgentGuard.MAX_STEPS} langkah habis"
        sameDigestCount >= 2 -> "layar tidak berubah setelah 2 aksi"
        rejectsInRow >= MAX_REJECTS_IN_ROW -> "$MAX_REJECTS_IN_ROW aksi berturut-turut ditolak"
        else -> null
    }

    /**
     * Send the screenshot only when the nodes are not enough (spec Fase 1 §1.5): few interactive nodes,
     * a captcha/code field, the last action changed nothing, or the last action was refused.
     */
    fun wantsImage(digest: ScreenDigest): Boolean =
        digest.interactive.size < 3 ||
            (lastExecuted && digest.hash == lastHash) || sameDigestCount >= 1 ||
            lastReject != null ||
            digest.entries.any { it.editable && CODE_FIELD.containsMatchIn(it.label.lowercase()) }

    fun guardState(hasScreenshot: Boolean) = AgentGuard.State(
        goal = goal, stepNo = stepNo, sameDigestCount = sameDigestCount, backsUsed = backsUsed,
        hasScreenshot = hasScreenshot, availableRoles = availableRoles, screenWidth = screenWidth, screenHeight = screenHeight
    )

    fun context(appName: String, digestLines: List<String>) = AgentContext(
        goal = goal, appName = appName, availableRoles = availableRoles, stepNo = stepNo,
        history = history.toList(), lastReject = lastReject, digestLines = digestLines,
        screenWidth = screenWidth, screenHeight = screenHeight, googleAccountHint = googleAccountHint
    )

    /**
     * Filling the field that was filled by the very previous action is never progress: an old
     * error banner or a slow page makes models retype instead of submitting.
     */
    fun repeatRejection(action: AgentAction): String? {
        val node = fieldOf(action) ?: return null
        return if (fieldOf(lastExecutedAction) == node) "field [$node] sudah diisi; tekan tombol kirim/masuk" else null
    }

    private fun fieldOf(a: AgentAction?): Int? = when (a) {
        is AgentAction.Type -> a.node
        is AgentAction.TypeText -> a.node
        else -> null
    }

    /** The action passed the guard and was performed on the screen. */
    fun recordExecuted(action: AgentAction, label: String) {
        lastExecutedAction = action
        history += "$stepNo $label ok"
        if (action is AgentAction.Back) backsUsed++
        lastExecuted = true
        lastReject = null
        rejectsInRow = 0
        stepNo++
    }

    /** The guard refused the action; nothing touched the screen. */
    fun recordRejected(action: AgentAction, reason: String) {
        lastExecutedAction = null
        history += "$stepNo ${describe(action)} REJECTED: $reason"
        lastReject = reason
        rejectsInRow++
        stepNo++
    }

    fun describe(action: AgentAction): String = when (action) {
        is AgentAction.Tap -> "tap[${action.node}]"
        is AgentAction.TapXy -> "tap_xy(${action.x},${action.y})"
        is AgentAction.Type -> "type[${action.node}] ${action.role.name.lowercase()}"
        is AgentAction.TypeText -> "type_text[${action.node}]"
        is AgentAction.Scroll -> "scroll ${action.dir.name.lowercase()}"
        AgentAction.Back -> "back"
        is AgentAction.Done -> "done ${action.outcome.name.lowercase()}"
        is AgentAction.GiveUp -> "give_up"
    }
}
