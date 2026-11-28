package com.appautomation.domain.agent

import java.security.SecureRandom
import kotlin.random.Random
import kotlin.random.asKotlinRandom

/**
 * The identity this phone uses when the agent signs up for an app (fase 2, simplified): name,
 * username and password are generated once per phone; [email] is optional and set by the operator.
 * Values never reach the model — it only names roles, [fill] supplies the value on the device.
 */
data class RegisterProfile(
    val name: String,
    val username: String,
    val password: String,
    val email: String?
) {
    val roles: Set<FieldRole>
        get() = buildSet {
            add(FieldRole.NAME); add(FieldRole.USERNAME); add(FieldRole.PASSWORD); add(FieldRole.PASSWORD_CONFIRM)
            if (!email.isNullOrBlank()) add(FieldRole.EMAIL)
        }

    fun fill(role: FieldRole): String? = when (role) {
        FieldRole.NAME -> name
        FieldRole.USERNAME -> username
        FieldRole.EMAIL -> email?.takeIf { it.isNotBlank() }
        FieldRole.PASSWORD, FieldRole.PASSWORD_CONFIRM -> password
        FieldRole.PHONE -> null
    }

    /**
     * What the operator needs to sign in again, in the same "user:pass" shape as Firestore
     * credentials; a Google sign-up has no password, so it reads "<account> (Google)".
     */
    fun loginAfterRegister(typedRoles: Set<FieldRole>, googleAccount: String?): String? = when {
        googleAccount != null -> "$googleAccount (Google)"
        FieldRole.EMAIL in typedRoles && !email.isNullOrBlank() -> "$email:$password"
        FieldRole.USERNAME in typedRoles -> "$username:$password"
        else -> null
    }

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
