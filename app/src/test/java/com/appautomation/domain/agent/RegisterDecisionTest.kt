package com.appautomation.domain.agent

import org.junit.Assert.assertEquals
import org.junit.Test

/** Owner rule (spec Fase 1 §2.1): no credentials → never sign up, except through Google. */
class RegisterDecisionTest {

    @Test fun `app that does not ask for an account is done`() =
        assertEquals(RegisterDecision.NO_ACCOUNT_NEEDED, RegisterDecision.of(asksForAccount = false, offersGoogle = false))

    @Test fun `account wanted and google offered - sign in with google`() =
        assertEquals(RegisterDecision.GOOGLE, RegisterDecision.of(asksForAccount = true, offersGoogle = true))

    @Test fun `account wanted without google - leave it, no AI`() =
        assertEquals(RegisterDecision.NEEDS_ACCOUNT, RegisterDecision.of(asksForAccount = true, offersGoogle = false))

    @Test fun `a google button alone means the app wants an account`() =
        assertEquals(RegisterDecision.GOOGLE, RegisterDecision.of(asksForAccount = false, offersGoogle = true))
}
