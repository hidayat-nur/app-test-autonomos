package com.appautomation.service.daily

import com.appautomation.domain.agent.FieldRole
import com.appautomation.domain.daily.LoginState
import com.appautomation.service.daily.steps.LoginStep
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class LoginStepPolicyTest {

    private val unrecognised = StepResult.NeedsManual("login", "Form login tidak dikenali", LoginState.NEEDS_MANUAL)

    @Test
    fun `agent takes over when the form was not recognised and the app is in front`() =
        assertTrue(LoginStep.agentShouldTakeOver(unrecognised, appInFront = true, extraFields = false))

    @Test
    fun `agent takes over a google-only login screen`() {
        val googleOnly = StepResult.NeedsManual("login", "App hanya menyediakan login Google", LoginState.NEEDS_MANUAL)
        assertTrue(LoginStep.agentShouldTakeOver(googleOnly, appInFront = true, extraFields = false))
    }

    @Test
    fun `the agent may visit the google account chooser for login and sign-in`() {
        assertTrue(com.appautomation.service.agent.ScreenAgent.inScope("com.google.android.gms", "com.a"))
        assertTrue(com.appautomation.service.agent.ScreenAgent.inScope("com.a", "com.a"))
        assertFalse(com.appautomation.service.agent.ScreenAgent.inScope("com.whatsapp", "com.a"))
    }

    @Test
    fun `no agent when the app is not in front`() =
        assertFalse(LoginStep.agentShouldTakeOver(unrecognised, appInFront = false, extraFields = true))

    @Test
    fun `no agent when credentials were typed and refused on a plain two-field form`() {
        val refused = StepResult.NeedsManual("login", "Login dikirim tapi form masih tampil (cek kredensial)", LoginState.FAILED)
        assertFalse(LoginStep.agentShouldTakeOver(refused, appInFront = true, extraFields = false))
    }

    @Test
    fun `agent takes over a refused login when the form has extra fields such as a captcha`() {
        val refused = StepResult.NeedsManual("login", "Login dikirim tapi form masih tampil (cek kredensial)", LoginState.FAILED)
        assertTrue(LoginStep.agentShouldTakeOver(refused, appInFront = true, extraFields = true))
    }

    @Test
    fun `no agent after a heuristic success or an opt-in problem`() {
        assertFalse(LoginStep.agentShouldTakeOver(StepResult.Done(LoginState.DONE), appInFront = true, extraFields = true))
        assertFalse(LoginStep.agentShouldTakeOver(StepResult.NeedsManual("opt-in", "Chrome belum login"), appInFront = true, extraFields = true))
    }

    @Test
    fun `reason names the agent, the step count and why it stopped`() =
        assertEquals("Login AI: 7 langkah, berhenti: layar tidak berubah setelah 2 aksi", LoginStep.agentReason("layar tidak berubah setelah 2 aksi", 7))

    @Test
    fun `roles follow what the credential string provides`() {
        assertEquals(setOf(FieldRole.USERNAME, FieldRole.EMAIL, FieldRole.PHONE, FieldRole.PASSWORD), LoginStep.rolesFor("a@b.c", "x"))
        assertEquals(setOf(FieldRole.USERNAME, FieldRole.EMAIL, FieldRole.PHONE), LoginStep.rolesFor("0812", ""))
        assertTrue(LoginStep.rolesFor("", "").isEmpty())
    }
}
