package com.appautomation.domain.agent

/** Everything the model is told about the current step. Carries roles, never credential values. */
data class AgentContext(
    val goal: AgentGoal,
    val appName: String,
    val availableRoles: Set<FieldRole>,
    val stepNo: Int,
    val history: List<String>,
    val lastReject: String?,
    val digestLines: List<String>,
    val screenWidth: Int,
    val screenHeight: Int,
    val language: String = "id",
    /** Email of the tester's Google account (operator-set), picked on the account chooser; null = first account. */
    val googleAccountHint: String? = null
)

/** Cost estimate for the Riwayat screen. Prices: deepseek-flash, cache miss (spec fase 2 §2). */
object AgentCost {
    private const val USD_PER_M_INPUT = 0.15
    private const val USD_PER_M_OUTPUT = 0.60
    private const val IDR_PER_USD = 16_500.0

    fun idr(tokensIn: Int, tokensOut: Int): Int {
        val usd = tokensIn / 1_000_000.0 * USD_PER_M_INPUT + tokensOut / 1_000_000.0 * USD_PER_M_OUTPUT
        return Math.round(usd * IDR_PER_USD).toInt()
    }
}
