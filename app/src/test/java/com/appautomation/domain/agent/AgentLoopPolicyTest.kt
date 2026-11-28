package com.appautomation.domain.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentLoopPolicyTest {

    private fun policy() = AgentLoopPolicy(goal = AgentGoal.LOGIN, availableRoles = setOf(FieldRole.USERNAME, FieldRole.PASSWORD), screenWidth = 1080, screenHeight = 2400)

    @Test
    fun `fresh policy may continue and starts at step 1`() {
        val p = policy()
        p.onScreen(hash = 1)
        assertNull(p.stopReason())
        assertEquals(1, p.guardState(hasScreenshot = true).stepNo)
    }

    @Test
    fun `budget - the 13th decision is refused`() {
        val p = policy()
        repeat(AgentGuard.MAX_STEPS) { i ->
            p.onScreen(hash = i)
            assertNull("step ${i + 1} should run", p.stopReason())
            p.recordExecuted(AgentAction.Scroll(ScrollDir.DOWN), "scroll")
        }
        p.onScreen(hash = 99)
        assertEquals("batas 12 langkah habis", p.stopReason())
    }

    @Test
    fun `screen unchanged after two executed actions stops the run`() {
        val p = policy()
        p.onScreen(1); p.recordExecuted(AgentAction.Tap(3), "tap[3] \"Masuk\"")
        p.onScreen(1); assertNull(p.stopReason()); p.recordExecuted(AgentAction.Tap(3), "tap[3] \"Masuk\"")
        p.onScreen(1)
        assertEquals("layar tidak berubah setelah 2 aksi", p.stopReason())
    }

    @Test
    fun `a changed screen resets the unchanged counter`() {
        val p = policy()
        p.onScreen(1); p.recordExecuted(AgentAction.Tap(3), "tap")
        p.onScreen(1); p.recordExecuted(AgentAction.Tap(4), "tap")
        p.onScreen(2); p.recordExecuted(AgentAction.Tap(5), "tap")
        p.onScreen(2)
        assertNull(p.stopReason())
    }

    @Test
    fun `rejected actions do not count as screen changes but three in a row stop`() {
        val p = policy()
        p.onScreen(1)
        p.recordRejected(AgentAction.Tap(9), "node 9 tidak ada di layar")
        p.onScreen(1); assertNull(p.stopReason())
        p.recordRejected(AgentAction.Tap(9), "node 9 tidak ada di layar")
        p.onScreen(1); assertNull(p.stopReason())
        p.recordRejected(AgentAction.Tap(9), "node 9 tidak ada di layar")
        p.onScreen(1)
        assertEquals("3 aksi berturut-turut ditolak", p.stopReason())
    }

    @Test
    fun `history lines are numbered and the last rejection is surfaced once`() {
        val p = policy()
        p.onScreen(1); p.recordExecuted(AgentAction.Type(2, FieldRole.USERNAME), "type[2] username")
        p.onScreen(2); p.recordRejected(AgentAction.Tap(9), "node 9 tidak ada di layar")
        val ctx = p.context(appName = "Liqaa", digestLines = listOf("[1] x"))
        assertEquals(listOf("1 type[2] username ok", "2 tap[9] REJECTED: node 9 tidak ada di layar"), ctx.history)
        assertEquals("node 9 tidak ada di layar", ctx.lastReject)
        assertEquals(3, ctx.stepNo)
        p.onScreen(2); p.recordExecuted(AgentAction.Back, "back")
        assertNull(p.context("Liqaa", emptyList()).lastReject)
        assertEquals(1, p.guardState(true).backsUsed)
    }

    @Test
    fun `guard state mirrors the counters`() {
        val p = policy()
        p.onScreen(1); p.recordExecuted(AgentAction.Back, "back")
        p.onScreen(1)
        val s = p.guardState(hasScreenshot = false)
        assertEquals(AgentGoal.LOGIN, s.goal)
        assertEquals(2, s.stepNo)
        assertEquals(1, s.sameDigestCount)
        assertEquals(1, s.backsUsed)
        assertTrue(!s.hasScreenshot)
    }

    /** Seen on the A71: tap(menu) → same hash once → rejected action → screen changed → tap(login) → slow page → stop at "2". */
    @Test
    fun `a screen change on a rejected iteration also resets the unchanged counter`() {
        val p = policy()
        p.onScreen(1); p.recordExecuted(AgentAction.Tap(10), "tap menu")
        p.onScreen(1); p.recordRejected(AgentAction.TapXy(1, 1), "pakai id node")
        p.onScreen(2); p.recordExecuted(AgentAction.Tap(36), "tap login")
        p.onScreen(2)
        assertNull(p.stopReason())
        assertEquals(1, p.guardState(true).sameDigestCount)
    }

    /** Seen on the A71 (Platinum): the model retyped the captcha 5x because an old error banner stayed on screen. */
    @Test
    fun `typing the same field again right after filling it is refused with a hint to submit`() {
        val p = policy()
        p.onScreen(1); p.recordExecuted(AgentAction.TypeText(27, "47WZ9"), "type_text[27]")
        p.onScreen(2)
        assertEquals("field [27] sudah diisi; tekan tombol kirim/masuk", p.repeatRejection(AgentAction.TypeText(27, "47WZ9")))
        assertEquals("field [27] sudah diisi; tekan tombol kirim/masuk", p.repeatRejection(AgentAction.TypeText(27, "48WZ9")))
        assertNull(p.repeatRejection(AgentAction.Tap(30)))
        assertNull(p.repeatRejection(AgentAction.TypeText(28, "x")))
    }

    @Test
    fun `retyping a field is allowed once something else happened in between`() {
        val p = policy()
        p.onScreen(1); p.recordExecuted(AgentAction.Type(2, FieldRole.USERNAME), "type[2] username")
        p.onScreen(2); p.recordExecuted(AgentAction.Tap(4), "tap[4]")
        p.onScreen(3)
        assertNull(p.repeatRejection(AgentAction.Type(2, FieldRole.USERNAME)))
    }
}
