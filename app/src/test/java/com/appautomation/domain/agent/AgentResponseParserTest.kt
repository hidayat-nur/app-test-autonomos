package com.appautomation.domain.agent

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentResponseParserTest {

    @Test
    fun `tap with node id`() {
        val a = AgentResponseParser.parse("""{"action":"tap","node":12,"why":"tombol Masuk"}""")
        assertEquals(AgentAction.Tap(12), a)
    }

    @Test
    fun `type with role`() {
        val a = AgentResponseParser.parse("""{"action":"type","node":5,"role":"password"}""")
        assertEquals(AgentAction.Type(5, FieldRole.PASSWORD), a)
    }

    @Test
    fun `role is case-insensitive and accepts aliases`() {
        assertEquals(AgentAction.Type(1, FieldRole.USERNAME), AgentResponseParser.parse("""{"action":"type","node":1,"role":"Username"}"""))
        assertEquals(AgentAction.Type(1, FieldRole.PHONE), AgentResponseParser.parse("""{"action":"type","node":1,"role":"phone_number"}"""))
        assertEquals(AgentAction.Type(1, FieldRole.PASSWORD_CONFIRM), AgentResponseParser.parse("""{"action":"type","node":1,"role":"confirm_password"}"""))
    }

    @Test
    fun `tap_xy with coordinates`() {
        assertEquals(AgentAction.TapXy(270, 900), AgentResponseParser.parse("""{"action":"tap_xy","x":270,"y":900}"""))
    }

    @Test
    fun `done with outcome`() {
        assertEquals(AgentAction.Done(DoneOutcome.LOGGED_IN), AgentResponseParser.parse("""{"action":"done","outcome":"logged_in"}"""))
        assertEquals(AgentAction.Done(DoneOutcome.REGISTERED), AgentResponseParser.parse("""{"action":"done","outcome":"registered"}"""))
    }

    @Test
    fun `scroll back google otp give_up`() {
        assertEquals(AgentAction.Scroll(ScrollDir.DOWN), AgentResponseParser.parse("""{"action":"scroll","direction":"down"}"""))
        assertEquals(AgentAction.Scroll(ScrollDir.UP), AgentResponseParser.parse("""{"action":"scroll","direction":"up"}"""))
        assertEquals(AgentAction.Back, AgentResponseParser.parse("""{"action":"back"}"""))
        assertEquals(AgentAction.ChooseGoogleAccount, AgentResponseParser.parse("""{"action":"choose_google_account"}"""))
        assertEquals(AgentAction.WaitOtp, AgentResponseParser.parse("""{"action":"wait_otp"}"""))
        assertEquals(AgentAction.GiveUp("tidak ada form"), AgentResponseParser.parse("""{"action":"give_up","reason":"tidak ada form"}"""))
    }

    @Test
    fun `json wrapped in prose or code fence still parses`() {
        val a = AgentResponseParser.parse("Baik, aksi berikutnya:\n```json\n{\"action\":\"tap\",\"node\":3}\n```\nselesai")
        assertEquals(AgentAction.Tap(3), a)
    }

    @Test
    fun `broken json becomes give_up with readable reason`() {
        val a = AgentResponseParser.parse("{action: tap node")
        assertTrue(a is AgentAction.GiveUp)
        assertEquals("jawaban model tidak terbaca", (a as AgentAction.GiveUp).reason)
    }

    @Test
    fun `unknown action or missing fields becomes give_up`() {
        assertTrue(AgentResponseParser.parse("""{"action":"buy","node":1}""") is AgentAction.GiveUp)
        assertTrue(AgentResponseParser.parse("""{"action":"tap"}""") is AgentAction.GiveUp)
        assertTrue(AgentResponseParser.parse("""{"action":"type","node":2}""") is AgentAction.GiveUp)
        assertTrue(AgentResponseParser.parse("""{"action":"type","node":2,"role":"credit_card"}""") is AgentAction.GiveUp)
        assertTrue(AgentResponseParser.parse("") is AgentAction.GiveUp)
    }

    @Test
    fun `type_text carries short literal text for captcha-like fields`() {
        assertEquals(AgentAction.TypeText(7, "12"), AgentResponseParser.parse("""{"action":"type_text","node":7,"text":"12"}"""))
        assertTrue(AgentResponseParser.parse("""{"action":"type_text","node":7}""") is AgentAction.GiveUp)
    }
}
