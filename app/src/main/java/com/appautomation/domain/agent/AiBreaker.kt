package com.appautomation.domain.agent

/** Why a screen-agent run ended without success. */
enum class AgentFailureKind {
    NETWORK,   // AI unreachable (no internet, proxy/DeepSeek down): worth retrying later
    QUOTA,     // today's AI quota is used up: the operator finishes by hand
    GAVE_UP    // the model or the loop guard stopped: the operator finishes by hand
}

/**
 * Circuit breaker for one run (spec Fase 1 §1.5): three unreachable calls in a row, or a used-up
 * quota, switch the AI off until the run ends — the remaining tasks stop paying for timeouts.
 */
class AiBreaker(private val maxFailuresInRow: Int = 3) {
    private var failuresInRow = 0
    var kind: AgentFailureKind? = null
        private set

    val isOpen: Boolean get() = kind != null

    val reason: String? get() = when (kind) {
        AgentFailureKind.QUOTA -> "kuota AI hari ini habis"
        AgentFailureKind.NETWORK -> "AI dimatikan untuk run ini ($maxFailuresInRow kali tidak terjangkau berturut-turut)"
        else -> null
    }

    @Synchronized fun onSuccess() { failuresInRow = 0 }

    @Synchronized fun onFailure(quota: Boolean) {
        if (quota) { kind = AgentFailureKind.QUOTA; return }
        failuresInRow++
        if (failuresInRow >= maxFailuresInRow && kind == null) kind = AgentFailureKind.NETWORK
    }
}
