package com.appautomation.domain.agent

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentPromptTest {

    private fun ctx(goal: AgentGoal, hint: String? = null) = AgentContext(
        goal = goal, appName = "Liqaa", availableRoles = emptySet(), stepNo = 1, history = emptyList(),
        lastReject = null, digestLines = emptyList(), screenWidth = 1080, screenHeight = 2400, googleAccountHint = hint
    )

    @Test fun `register goal is google only - no email or username sign up`() {
        val p = AgentPrompt.system(ctx(AgentGoal.REGISTER)).lowercase()
        assertTrue(p.contains("google"))
        assertFalse(p.contains("sign up with email"))
        assertFalse(p.contains("password_confirm"))
        assertTrue(p.contains("first account"))
    }

    @Test fun `register picks the tester account when the operator set one`() {
        val p = AgentPrompt.system(ctx(AgentGoal.REGISTER, hint = "tim.qa@gmail.com"))
        assertTrue(p.contains("tim.qa@gmail.com"))
    }

}
