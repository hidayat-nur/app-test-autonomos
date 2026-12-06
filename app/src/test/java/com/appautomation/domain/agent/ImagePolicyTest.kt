package com.appautomation.domain.agent

import com.appautomation.domain.daily.Bounds
import com.appautomation.domain.daily.NodeSnapshot
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec Fase 1 §1.5: the screenshot (most of a step's tokens) is sent only when the nodes are not enough. */
class ImagePolicyTest {

    private fun field(id: Int, hint: String) = NodeSnapshot(id, 0, text = hint, className = "android.widget.EditText", isEditable = true, isShowingHint = true, bounds = Bounds(0, id * 200, 1080, id * 200 + 120))
    private fun button(id: Int, text: String) = NodeSnapshot(id, 0, text = text, isClickable = true, bounds = Bounds(0, id * 200, 1080, id * 200 + 120))
    private val loginForm = ScreenDigest.of(listOf(field(1, "Email"), field(2, "Kata sandi"), button(3, "Masuk")))

    private fun policy() = AgentLoopPolicy(AgentGoal.LOGIN, setOf(FieldRole.USERNAME, FieldRole.PASSWORD), 1080, 2400)

    @Test fun `a readable form needs no screenshot`() = assertFalse(policy().wantsImage(loginForm))

    @Test fun `few interactive nodes - send the screenshot`() =
        assertTrue(policy().wantsImage(ScreenDigest.of(listOf(button(1, "Lanjut")))))

    @Test fun `a captcha or code field - send the screenshot`() =
        assertTrue(policy().wantsImage(ScreenDigest.of(listOf(field(1, "Email"), field(2, "Kata sandi"), field(3, "Kode captcha"), button(4, "Masuk")))))

    @Test fun `after an action that changed nothing - send the screenshot`() {
        val p = policy()
        p.onScreen(loginForm.hash)
        p.recordExecuted(AgentAction.Tap(3), "tap[3]")
        p.onScreen(loginForm.hash)
        assertTrue(p.wantsImage(loginForm))
    }

    @Test fun `after a rejected action - send the screenshot`() {
        val p = policy()
        p.onScreen(loginForm.hash)
        p.recordRejected(AgentAction.Tap(9), "node 9 tidak ada di layar")
        assertTrue(p.wantsImage(loginForm))
    }
}
