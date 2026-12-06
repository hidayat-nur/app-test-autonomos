package com.appautomation.domain.agent

import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

/**
 * Per-phone profile. Since Fase 1 the agent never signs up by email/username (owner rule), so only
 * [email] is used: the tester's Google account to pick on the account chooser (operator-set, optional).
 * Name/username/password stay generated for older stored data; nothing reads them any more.
 */
data class RegisterProfile(
    val name: String,
    val username: String,
    val password: String,
    val email: String?
) {
    /** Never print the password (data-class toString would). */
    override fun toString(): String = "RegisterProfile(name=$name, username=$username, email=$email, password=***)"

    companion object {
        private val FIRST = listOf("Budi", "Siti", "Agus", "Dewi", "Rizky", "Putri", "Andi", "Rina", "Fajar", "Nur",
            "Dimas", "Ayu", "Hendra", "Lestari", "Yoga", "Wulan", "Arif", "Intan", "Bayu", "Maya")
        private val LAST = listOf("Santoso", "Wijaya", "Pratama", "Lestari", "Saputra", "Hidayat", "Kurniawan", "Rahmawati",
            "Nugroho", "Setiawan", "Permata", "Utami", "Firmansyah", "Anggraini", "Gunawan", "Susanti")
        private const val LOWER = "abcdefghijkmnpqrstuvwxyz"
        private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"

        fun generate(random: Random = SecureRandom().asKotlinRandom()): RegisterProfile {
            val first = FIRST.random(random)
            val last = LAST.random(random)
            val username = "${first.lowercase()}.${last.lowercase()}${random.nextInt(100, 1000)}"
            // Upper + lower + digits + symbol: passes the usual "strong password" rules of sign-up forms.
            val password = buildString {
                append(UPPER[random.nextInt(UPPER.length)])
                repeat(5) { append(LOWER[random.nextInt(LOWER.length)]) }
                append(random.nextInt(1000, 10000))
                append('!')
            }
            return RegisterProfile("$first $last", username, password, null)
        }
    }
}
