package com.appautomation.domain.agent

import com.google.gson.JsonObject
import com.google.gson.JsonParser

/**
 * Turns the model's reply into an [AgentAction]. Tolerates prose or a code fence around the
 * JSON object. Anything unreadable or unknown becomes [AgentAction.GiveUp] — the loop never
 * guesses what the model meant.
 */
object AgentResponseParser {

    const val UNREADABLE = "jawaban model tidak terbaca"

    fun parse(content: String?): AgentAction {
        val json = extractObject(content) ?: return AgentAction.GiveUp(UNREADABLE)
        val action = json.str("action")?.lowercase() ?: return AgentAction.GiveUp(UNREADABLE)
        return when (action) {
            "tap" -> json.int("node")?.let { AgentAction.Tap(it) } ?: giveUp("tap tanpa node")
            "tap_xy" -> {
                val x = json.int("x"); val y = json.int("y")
                if (x != null && y != null) AgentAction.TapXy(x, y) else giveUp("tap_xy tanpa koordinat")
            }
            "type" -> {
                val node = json.int("node") ?: return giveUp("type tanpa node")
                val role = FieldRole.parse(json.str("role")) ?: return giveUp("peran field tidak dikenal: ${json.str("role")}")
                AgentAction.Type(node, role)
            }
            "type_text" -> {
                val node = json.int("node") ?: return giveUp("type_text tanpa node")
                val text = json.str("text")?.trim()?.takeIf { it.isNotEmpty() } ?: return giveUp("type_text tanpa teks")
                AgentAction.TypeText(node, text)
            }
            "scroll" -> AgentAction.Scroll(if (json.str("direction")?.lowercase() == "up") ScrollDir.UP else ScrollDir.DOWN)
            "back" -> AgentAction.Back
            "choose_google_account" -> AgentAction.ChooseGoogleAccount
            "wait_otp" -> AgentAction.WaitOtp
            "done" -> when (json.str("outcome")?.lowercase()) {
                "logged_in" -> AgentAction.Done(DoneOutcome.LOGGED_IN)
                "registered" -> AgentAction.Done(DoneOutcome.REGISTERED)
                "no_account_needed" -> AgentAction.Done(DoneOutcome.NO_ACCOUNT_NEEDED)
                else -> giveUp("done tanpa outcome yang dikenal")
            }
            "give_up" -> AgentAction.GiveUp(json.str("reason")?.takeIf { it.isNotBlank() } ?: "model menyerah")
            else -> giveUp("aksi tidak dikenal: $action")
        }
    }

    private fun giveUp(detail: String) = AgentAction.GiveUp("$UNREADABLE ($detail)")

    private fun extractObject(content: String?): JsonObject? {
        if (content.isNullOrBlank()) return null
        val start = content.indexOf('{')
        val end = content.lastIndexOf('}')
        if (start < 0 || end <= start) return null
        return try {
            JsonParser.parseString(content.substring(start, end + 1)).takeIf { it.isJsonObject }?.asJsonObject
        } catch (e: Exception) {
            null
        }
    }

    private fun JsonObject.str(key: String): String? = try { get(key)?.takeIf { it.isJsonPrimitive }?.asString } catch (e: Exception) { null }
    private fun JsonObject.int(key: String): Int? = try { get(key)?.takeIf { it.isJsonPrimitive }?.asDouble?.toInt() } catch (e: Exception) { null }
}
