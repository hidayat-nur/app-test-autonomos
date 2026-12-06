package com.appautomation.domain.agent

import com.appautomation.domain.daily.Bounds
import com.appautomation.domain.daily.NodeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentGuardTest {

    private fun node(id: Int, text: String? = null, cls: String = "android.widget.TextView", clickable: Boolean = false,
                     editable: Boolean = false, password: Boolean = false, top: Int = id * 100) =
        NodeSnapshot(id = id, parentId = 0, text = text, className = cls, isClickable = clickable, isEditable = editable,
            isPassword = password, bounds = Bounds(0, top, 1080, top + 80))

    private val loginScreen = ScreenDigest.of(listOf(
        node(1, text = "Email", cls = "android.widget.EditText", editable = true),
        node(2, cls = "android.widget.EditText", editable = true, password = true),
        node(3, text = "Masuk", cls = "android.widget.Button", clickable = true),
        node(4, text = "Beli Premium", cls = "android.widget.Button", clickable = true),
        node(5, text = "Lupa sandi?")
    ))
    private val emptyScreen = ScreenDigest.of(emptyList())

    private fun state(step: Int = 1, same: Int = 0, backs: Int = 0, shot: Boolean = true, goal: AgentGoal = AgentGoal.LOGIN,
                      roles: Set<FieldRole> = setOf(FieldRole.USERNAME, FieldRole.EMAIL, FieldRole.PASSWORD)) =
        AgentGuard.State(goal = goal, stepNo = step, sameDigestCount = same, backsUsed = backs, hasScreenshot = shot,
            availableRoles = roles, screenWidth = 1080, screenHeight = 2400)

    private fun allowed(a: AgentAction, d: ScreenDigest = loginScreen, s: AgentGuard.State = state()) =
        AgentGuard.check(a, d, s) is AgentGuard.Verdict.Allow

    private fun rejected(a: AgentAction, d: ScreenDigest = loginScreen, s: AgentGuard.State = state()): AgentGuard.Verdict.Reject {
        val v = AgentGuard.check(a, d, s)
        assertTrue("expected reject for $a, got $v", v is AgentGuard.Verdict.Reject)
        return v as AgentGuard.Verdict.Reject
    }

    // A71 29 Nov (Keliling): DeepSeek answered something unreadable at step 1 and the whole sign-up stopped.
    @Test fun `unreadable reply is rejected and asked again, not a give-up`() {
        val r = rejected(AgentResponseParser.parse(""))
        assertTrue(!r.fatal)
    }
    @Test fun `unknown action is rejected and asked again`() { rejected(AgentResponseParser.parse("""{"action":"swipe"}""")) }
    @Test fun `real give_up from the model is allowed`() = assertTrue(allowed(AgentResponseParser.parse("""{"action":"give_up","reason":"OTP"}""")))

    @Test fun `tap on clickable node allowed`() = assertTrue(allowed(AgentAction.Tap(3)))
    @Test fun `tap on forbidden label rejected`() = assertTrue(rejected(AgentAction.Tap(4)).reason.contains("terlarang"))
    @Test fun `tap on non-clickable node rejected`() { rejected(AgentAction.Tap(5)) }
    @Test fun `tap on unknown node rejected`() { rejected(AgentAction.Tap(99)) }

    @Test fun `type into editable with available role allowed`() = assertTrue(allowed(AgentAction.Type(1, FieldRole.EMAIL)))
    @Test fun `type into button rejected`() { rejected(AgentAction.Type(3, FieldRole.EMAIL)) }
    @Test fun `type with unavailable role rejected`() = assertTrue(rejected(AgentAction.Type(1, FieldRole.NAME)).reason.contains("name"))
    @Test fun `type password into non-password field rejected`() { rejected(AgentAction.Type(1, FieldRole.PASSWORD)) }

    @Test fun `tap_xy rejected when interactive nodes exist`() { rejected(AgentAction.TapXy(500, 500)) }
    @Test fun `tap_xy allowed on empty tree with screenshot`() = assertTrue(allowed(AgentAction.TapXy(500, 500), emptyScreen))
    @Test fun `tap_xy rejected without screenshot`() { rejected(AgentAction.TapXy(500, 500), emptyScreen, state(shot = false)) }
    @Test fun `tap_xy rejected outside screen`() { rejected(AgentAction.TapXy(2000, 500), emptyScreen) }

    @Test fun `back allowed twice then rejected`() {
        assertTrue(allowed(AgentAction.Back, s = state(backs = 1)))
        rejected(AgentAction.Back, s = state(backs = 2))
    }

    @Test fun `budget exhausted is fatal`() {
        val r = rejected(AgentAction.Tap(3), s = state(step = AgentGuard.MAX_STEPS + 1))
        assertTrue(r.fatal)
    }

    @Test fun `screen unchanged twice is fatal`() {
        assertTrue(rejected(AgentAction.Tap(3), s = state(same = 2)).fatal)
        assertTrue(allowed(AgentAction.Tap(3), s = state(same = 1)))
    }

    @Test fun `done logged_in rejected while password field visible`() {
        val r = rejected(AgentAction.Done(DoneOutcome.LOGGED_IN))
        assertTrue(r.reason.contains("password"))
    }

    @Test fun `done logged_in allowed on a home screen`() {
        val home = ScreenDigest.of(listOf(node(1, text = "Beranda", clickable = true), node(2, text = "Profil", clickable = true)))
        assertTrue(allowed(AgentAction.Done(DoneOutcome.LOGGED_IN), home))
    }

    @Test fun `done outcome must match goal`() {
        rejected(AgentAction.Done(DoneOutcome.REGISTERED), s = state(goal = AgentGoal.LOGIN))
        val home = ScreenDigest.of(listOf(node(1, text = "Beranda", clickable = true)))
        assertTrue(allowed(AgentAction.Done(DoneOutcome.REGISTERED), home, state(goal = AgentGoal.REGISTER)))
    }

    @Test fun `give_up and scroll always allowed`() {
        assertTrue(allowed(AgentAction.GiveUp("x")))
        assertTrue(allowed(AgentAction.Scroll(ScrollDir.DOWN), emptyScreen))
    }

    @Test fun `reject reason is operator-facing indonesian`() {
        val r = rejected(AgentAction.Tap(99))
        assertEquals("node 99 tidak ada di layar", r.reason)
    }

    @Test fun `type_text allowed into a plain edit field with short text`() = assertTrue(allowed(AgentAction.TypeText(1, "12")))
    @Test fun `type_text rejected into password field, long text, or a button`() {
        rejected(AgentAction.TypeText(2, "12"))
        rejected(AgentAction.TypeText(1, "a".repeat(AgentGuard.MAX_TYPE_TEXT + 1)))
        rejected(AgentAction.TypeText(3, "12"))
        rejected(AgentAction.TypeText(1, "rahasia@x.com"))   // looks like an email/credential, not a captcha answer
    }

    // Review Fase 1: the owner rule (no sign-up by typing) is enforced by the guard, not only the prompt.
    @Test fun `google sign-in may type_text only into a code or captcha field`() {
        val form = ScreenDigest.of(listOf(
            node(1, text = "Nama lengkap", cls = "android.widget.EditText", editable = true).copy(isShowingHint = true),
            node(2, text = "Kode captcha", cls = "android.widget.EditText", editable = true).copy(isShowingHint = true),
            node(3, text = "Lanjut", cls = "android.widget.Button", clickable = true)
        ))
        val register = state(goal = AgentGoal.REGISTER, roles = emptySet())
        rejected(AgentAction.TypeText(1, "Budi"), form, register)
        assertTrue(allowed(AgentAction.TypeText(2, "12"), form, register))
    }

    /** Review #2: revealing the password would put it on screen (and in the screenshot). */
    @Test fun `show password toggles are forbidden`() {
        val d = ScreenDigest.of(listOf(
            NodeSnapshot(1, 0, desc = "Lihat password", className = "android.widget.Button", isClickable = true, bounds = Bounds(800, 1260, 920, 1350)),
            NodeSnapshot(2, 0, desc = "Show password", className = "android.widget.ImageButton", isClickable = true, bounds = Bounds(800, 1400, 920, 1490)),
            NodeSnapshot(3, 0, desc = "Tampilkan sandi", isClickable = true, bounds = Bounds(800, 1500, 920, 1590))
        ))
        rejected(AgentAction.Tap(1), d); rejected(AgentAction.Tap(2), d); rejected(AgentAction.Tap(3), d)
    }
}
