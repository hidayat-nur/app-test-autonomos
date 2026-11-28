package com.appautomation.domain.agent

import com.appautomation.domain.daily.Bounds
import com.appautomation.domain.daily.NodeSnapshot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class RegisterProfileTest {

    @Test
    fun `generated profile has a name, a username and a strong password`() {
        val p = RegisterProfile.generate(Random(7))
        assertTrue(p.name.contains(' '))
        assertTrue(p.username.matches(Regex("[a-z]+\\.[a-z]+\\d{3}")))
        assertTrue(p.password.length >= 10)
        assertTrue(p.password.any { it.isUpperCase() } && p.password.any { it.isLowerCase() } && p.password.any { it.isDigit() })
        assertTrue(p.password.any { !it.isLetterOrDigit() })
        assertNull(p.email)
    }

    @Test
    fun `generation is random per phone`() =
        assertFalse(RegisterProfile.generate(Random(1)) == RegisterProfile.generate(Random(2)))

    @Test
    fun `roles include email only when the operator set one`() {
        val p = RegisterProfile("Budi Santoso", "budi.santoso123", "Qa-abcd123!", null)
        assertEquals(setOf(FieldRole.NAME, FieldRole.USERNAME, FieldRole.PASSWORD, FieldRole.PASSWORD_CONFIRM), p.roles)
        assertTrue(FieldRole.EMAIL in p.copy(email = "tim@x.com").roles)
    }

    @Test
    fun `filler maps roles to profile values`() {
        val p = RegisterProfile("Budi Santoso", "budi.santoso123", "Qa-abcd123!", "tim@x.com")
        assertEquals("Budi Santoso", p.fill(FieldRole.NAME))
        assertEquals("budi.santoso123", p.fill(FieldRole.USERNAME))
        assertEquals("tim@x.com", p.fill(FieldRole.EMAIL))
        assertEquals("Qa-abcd123!", p.fill(FieldRole.PASSWORD))
        assertEquals("Qa-abcd123!", p.fill(FieldRole.PASSWORD_CONFIRM))
        assertNull(p.fill(FieldRole.PHONE))
    }

    @Test
    fun `resulting login - google account, then email, then username`() {
        val p = RegisterProfile("Budi Santoso", "budi.santoso123", "Qa-abcd123!", "tim@x.com")
        assertEquals("qa.tester@gmail.com (Google)", p.loginAfterRegister(setOf(FieldRole.NAME), "qa.tester@gmail.com"))
        assertEquals("tim@x.com:Qa-abcd123!", p.loginAfterRegister(setOf(FieldRole.EMAIL, FieldRole.PASSWORD), null))
        assertEquals("budi.santoso123:Qa-abcd123!", p.loginAfterRegister(setOf(FieldRole.USERNAME, FieldRole.PASSWORD), null))
        assertNull(p.loginAfterRegister(setOf(FieldRole.NAME), null))
    }
}
