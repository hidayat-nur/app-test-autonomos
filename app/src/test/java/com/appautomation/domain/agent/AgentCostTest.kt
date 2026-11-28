package com.appautomation.domain.agent

import org.junit.Assert.assertEquals
import org.junit.Test

class AgentCostTest {
    @Test
    fun `one typical step costs about half a rupiah of input and a few of output`() {
        // 1,100 in @ $0.15/M + 100 out @ $0.60/M = $0.000225 ≈ Rp 3.7 at 16,500
        assertEquals(4, AgentCost.idr(tokensIn = 1_100, tokensOut = 100))
        assertEquals(0, AgentCost.idr(0, 0))
    }

    @Test
    fun `twelve vision steps stay under the Rp 100 budget`() {
        // ~2,000 tokens per screenshot-bearing step
        assert(AgentCost.idr(tokensIn = 12 * 2_100, tokensOut = 12 * 100) < 100)
    }
}
