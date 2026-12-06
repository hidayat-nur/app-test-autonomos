package com.appautomation.service.agent

import com.appautomation.domain.agent.AgentAction
import com.appautomation.domain.agent.AgentContext
import com.appautomation.domain.agent.AgentGoal
import com.appautomation.domain.agent.AgentLoopPolicy
import com.appautomation.domain.agent.AgentRequestBuilder
import com.appautomation.domain.agent.AgentResponseParser
import com.appautomation.domain.agent.FieldRole
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.util.Base64

/** Real call through the admin-web proxy; skipped unless AI_PROXY_URL and AI_PROXY_TOKEN are set (CI/offline safe). */
class DeepSeekSmokeTest {

    private val url = System.getenv("AI_PROXY_URL") ?: ""
    private val key = if (url.isBlank()) "" else System.getenv("AI_PROXY_TOKEN") ?: ""
    private fun DeepSeekClient(token: String) = DeepSeekClient(url, token, { "smoketest-0001" })

    private fun ctx(goal: AgentGoal, lines: List<String>, roles: Set<FieldRole>, history: List<String> = emptyList()) = AgentContext(
        goal = goal, appName = "Contoh", availableRoles = roles, stepNo = history.size + 1, history = history,
        lastReject = null, digestLines = lines, screenWidth = 1080, screenHeight = 2400
    )

    @Test
    fun `login form - model fills the username first`() = runBlocking {
        assumeTrue(key.isNotBlank())
        val lines = listOf(
            "[1] TextView \"Masuk ke Akun\" @540,400",
            "[2] EditText \"Nomor HP atau Email\" edit @540,600",
            "[3] EditText \"Kata sandi\" edit password @540,760",
            "[4] Button \"Masuk\" click @540,900",
            "[5] TextView \"Belum punya akun? Daftar\" click @540,1000"
        )
        val reply = DeepSeekClient(key).complete(AgentRequestBuilder.build(ctx(AgentGoal.LOGIN, lines, setOf(FieldRole.USERNAME, FieldRole.PASSWORD)), null))
        println("reply(${reply.latencyMs}ms, ${reply.tokensIn}/${reply.tokensOut}): ${reply.content}")
        val action = AgentResponseParser.parse(reply.content)
        assertEquals(AgentAction.Type(2, FieldRole.USERNAME), action)
        assertTrue(reply.latencyMs < 8_000)
    }

    @Test
    fun `after both fields are typed the model taps submit`() = runBlocking {
        assumeTrue(key.isNotBlank())
        val lines = listOf(
            "[2] EditText \"0812xxxx\" edit @540,600",
            "[3] EditText \"••\" edit password @540,760",
            "[4] Button \"Masuk\" click @540,900"
        )
        val history = listOf("1 type[2] username ok", "2 type[3] password ok")
        val reply = DeepSeekClient(key).complete(AgentRequestBuilder.build(ctx(AgentGoal.LOGIN, lines, setOf(FieldRole.USERNAME, FieldRole.PASSWORD), history), null))
        println("reply: ${reply.content}")
        assertEquals(AgentAction.Tap(4), AgentResponseParser.parse(reply.content))
    }

    @Test
    fun `register - landing page with Google button`() = runBlocking {
        assumeTrue(key.isNotBlank())
        val lines = listOf(
            "[1] Button \"Lanjutkan dengan Google\" click @540,1700",
            "[2] Button \"Daftar dengan email\" click @540,1850",
            "[3] TextView \"Sudah punya akun? Masuk\" click @540,2000"
        )
        val reply = DeepSeekClient(key).complete(AgentRequestBuilder.build(ctx(AgentGoal.REGISTER, lines, setOf(FieldRole.NAME, FieldRole.USERNAME, FieldRole.PASSWORD, FieldRole.PASSWORD_CONFIRM)), null))
        println("reply: ${reply.content}")
        assertEquals(AgentAction.Tap(1), AgentResponseParser.parse(reply.content))
    }

    /** Flutter-style screen: no accessibility nodes, only pixels. Checks json_object + image_url together. */
    @Test
    fun `vision - empty tree, model taps the drawn button by coordinates`() = runBlocking {
        assumeTrue(key.isNotBlank())
        // 540x1200 render of a 1080x2400 screen: white page, "Selamat datang", one dark "Masuk" button at (70..470, 900..990).
        val bytes = javaClass.getResourceAsStream("/agent/flutter-login-540x1200.jpg")!!.use { it.readBytes() }
        val b64 = Base64.getEncoder().encodeToString(bytes)
        // Screen is 1080x2400; the image is the 0.5x downscale, so the button centre is ~(540, 1890) in screen px.
        val reply = DeepSeekClient(key).complete(AgentRequestBuilder.build(ctx(AgentGoal.LOGIN, emptyList(), setOf(FieldRole.USERNAME, FieldRole.PASSWORD)), b64))
        println("vision reply(${reply.latencyMs}ms, ${reply.tokensIn}/${reply.tokensOut}): ${reply.content}")
        val action = AgentResponseParser.parse(reply.content)
        assertTrue("expected tap_xy, got $action", action is AgentAction.TapXy)
        val xy = action as AgentAction.TapXy
        assertTrue("x=${xy.x}", xy.x in 300..800)
        assertTrue("y=${xy.y}", xy.y in 1700..2100)
    }

    /** Real Platinum screen from the A71 (28 Nov): fields filled, captcha answered, old error banner still shown. */
    @Test
    fun `platinum - captcha answered with an old error banner, model submits`() = runBlocking {
        assumeTrue(key.isNotBlank())
        val lines = listOf(
            "[3] TextView \"Masuk ke Platinum\" @539,525",
            "[5] View \"Captcha belum benar. Silakan coba lagi.\" @539,814",
            "[6] View \"Email\" @539,975",
            "[7] EditText \"demo-siswa@platinum.test\" click edit @539,1076",
            "[8] View \"Password\" @539,1205",
            "[9] EditText \"••\" click edit password @539,1306",
            "[10] Button \"Lihat password\" click @883,1306",
            "[11] View \"Lupa password?\" click @814,1421",
            "[13] View \"Verifikasi Keamanan\" @539,1525",
            "[14] Image \"Kode captcha 4 7 W Z 9\" @295,1627",
            "[15] Button \"Ganti captcha\" click @542,1627",
            "[16] EditText \"47WZ9\" click edit @539,1764",
            "[17] Button \"Masuk\" click @539,1927",
            "[19] View \"Daftar gratis\" click @725,2149"
        )
        // Drive it like ScreenAgent does: the policy refuses an immediate retype, then the model is asked again.
        val roles = setOf(FieldRole.USERNAME, FieldRole.EMAIL, FieldRole.PHONE, FieldRole.PASSWORD)
        val policy = AgentLoopPolicy(AgentGoal.LOGIN, roles, 1080, 2400)
        policy.onScreen(1); policy.recordExecuted(AgentAction.TypeText(16, "47WZ9"), "type_text[16]")
        var action: AgentAction = AgentAction.GiveUp("not asked")
        for (attempt in 1..2) {
            policy.onScreen(2)
            val reply = DeepSeekClient(key).complete(AgentRequestBuilder.build(policy.context("Platinum", lines), null))
            action = AgentResponseParser.parse(reply.content)
            println("platinum reply $attempt: ${reply.content}")
            val refused = policy.repeatRejection(action) ?: break
            policy.recordRejected(action, refused)
        }
        assertEquals(AgentAction.Tap(17), action)
    }

    @Test
    fun `platinum - captcha empty, model reads the image description and answers it`() = runBlocking {
        assumeTrue(key.isNotBlank())
        val lines = listOf(
            "[7] EditText \"demo-siswa@platinum.test\" click edit @539,1076",
            "[9] EditText \"••\" click edit password @539,1306",
            "[13] View \"Verifikasi Keamanan\" @539,1525",
            "[14] Image \"Kode captcha 8 + 4 = ?\" @295,1627",
            "[16] EditText \"Jawaban\" click edit @539,1764",
            "[17] Button \"Masuk\" click @539,1927"
        )
        val reply = DeepSeekClient(key).complete(AgentRequestBuilder.build(ctx(AgentGoal.LOGIN, lines, setOf(FieldRole.USERNAME, FieldRole.EMAIL, FieldRole.PHONE, FieldRole.PASSWORD)), null))
        println("captcha reply: ${reply.content}")
        assertEquals(AgentAction.TypeText(16, "12"), AgentResponseParser.parse(reply.content))
    }

    /** GMS account chooser after "Lanjutkan dengan Google" (register path, no email set on the phone). */
    @Test
    fun `register - google account chooser, model taps the first account`() = runBlocking {
        assumeTrue(key.isNotBlank())
        val lines = listOf(
            "[2] TextView \"Pilih akun\" @540,700",
            "[3] TextView \"untuk melanjutkan ke Contoh\" @540,780",
            "[5] LinearLayout \"Qa Tester qa.tester@gmail.com\" click @540,950",
            "[7] LinearLayout \"Budi budi.tim@gmail.com\" click @540,1110",
            "[9] LinearLayout \"Tambahkan akun lain\" click @540,1270"
        )
        val history = listOf("1 tap[1] \"Lanjutkan dengan Google\" ok")
        val reply = DeepSeekClient(key).complete(AgentRequestBuilder.build(ctx(AgentGoal.REGISTER, lines, setOf(FieldRole.NAME, FieldRole.USERNAME, FieldRole.PASSWORD, FieldRole.PASSWORD_CONFIRM), history), null))
        println("chooser reply: ${reply.content}")
        assertEquals(AgentAction.Tap(5), AgentResponseParser.parse(reply.content))
    }
}
