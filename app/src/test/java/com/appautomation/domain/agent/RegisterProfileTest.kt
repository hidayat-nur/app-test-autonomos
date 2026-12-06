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
}
