package com.appautomation.domain.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentRequestBuilderTest {

    private val ctx = AgentContext(
        goal = AgentGoal.LOGIN, appName = "Liqaa", availableRoles = setOf(FieldRole.USERNAME, FieldRole.PASSWORD),
        stepNo = 3, history = listOf("1 tap[4] \"Masuk\" ok", "2 type[1] username ok"), lastReject = "node 9 bukan tombol",
        digestLines = listOf("[1] EditText \"Email\" edit @540,600", "[2] EditText edit password @540,760", "[3] Button \"Masuk\" click @540,900"),
        screenWidth = 1080, screenHeight = 2400
    )

    @Test
    fun `body targets deepseek-flash with thinking disabled and json output`() {
        val body = AgentRequestBuilder.build(ctx, imageJpegBase64 = null).toString()
        assertTrue(body.contains("\"model\":\"deepseek-flash\""))
        assertTrue(body.contains("\"thinking\":{\"type\":\"disabled\"}"))
        assertTrue(body.contains("\"response_format\":{\"type\":\"json_object\"}"))
        assertTrue(body.contains("\"max_tokens\":200"))
        assertFalse(body.contains("\"stream\":true"))
    }

    @Test
    fun `user message carries digest history rejection and step budget`() {
        val body = AgentRequestBuilder.build(ctx, null).toString()
        assertTrue(body.contains("[3] Button"))
        assertTrue(body.contains("2 type[1] username ok"))
        assertTrue(body.contains("node 9 bukan tombol"))
        assertTrue(body.contains("3/${AgentGuard.MAX_STEPS}"))
        assertTrue(body.contains("1080"))
    }

    @Test
    fun `image goes in as data url only when present`() {
        val without = AgentRequestBuilder.build(ctx, null).toString()
        assertFalse(without.contains("image_url"))
        val with = AgentRequestBuilder.build(ctx, "QUJD").toString()
        assertTrue(with.contains("\"type\":\"image_url\""))
        assertTrue(with.contains("data:image/jpeg;base64,QUJD"))
    }

    @Test
    fun `system prompt lists only the roles that are available`() {
        val login = AgentPrompt.system(ctx)
        assertTrue(login.contains("username"))
        assertTrue(login.contains("password"))
        assertFalse(login.contains("password_confirm"))
        val register = AgentPrompt.system(ctx.copy(goal = AgentGoal.REGISTER, availableRoles = setOf(FieldRole.NAME, FieldRole.USERNAME, FieldRole.PASSWORD, FieldRole.PASSWORD_CONFIRM)))
        assertTrue(register.contains("Continue with Google"))
        assertFalse(register.contains("sign up with email"))
        assertTrue(register.contains("give_up"))
        // Owner rule (Fase 1): never an email sign-up, whatever roles the caller passes; no roles → no typing at all.
        val withEmail = AgentPrompt.system(ctx.copy(goal = AgentGoal.REGISTER, availableRoles = setOf(FieldRole.EMAIL, FieldRole.NAME, FieldRole.PASSWORD)))
        assertFalse(withEmail.contains("sign up with email"))
        assertTrue(AgentPrompt.system(ctx.copy(goal = AgentGoal.REGISTER, availableRoles = emptySet())).contains("never use type"))
    }

    @Test
    fun `builder has no channel for credential values`() {
        // The context carries roles, never values: whatever the caller knows stays on the device.
        val body = AgentRequestBuilder.build(ctx, null).toString()
        assertFalse(body.contains("Rahasia#1"))
        assertEquals(2, body.split("\"role\":\"").size - 1) // exactly system + user messages
    }
}
