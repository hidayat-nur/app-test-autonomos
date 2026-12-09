package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

class TesterIdentityTest {

    @Test fun `names are trimmed, single-spaced and capped`() {
        assertEquals("Linda Sari", TesterIdentity.clean("  Linda   Sari "))
        assertNull(TesterIdentity.clean("   "))
        assertNull(TesterIdentity.clean(null))
        assertEquals(TesterIdentity.MAX, TesterIdentity.clean("a".repeat(40))!!.length)
        // A cut that ends on a space must not leave it dangling.
        assertEquals("a".repeat(23), TesterIdentity.clean("a".repeat(23) + " bcd"))
    }

    @Test fun `email needs a name, an at sign and a domain with a dot`() {
        assertEquals("border11@gmail.com", TesterIdentity.validEmail(" border11@gmail.com "))
        assertNull(TesterIdentity.validEmail("border11"))
        assertNull(TesterIdentity.validEmail("border11@gmail"))
        assertNull(TesterIdentity.validEmail("@gmail.com"))
        assertNull(TesterIdentity.validEmail("bor der@gmail.com"))
        assertNull(TesterIdentity.validEmail(null))
    }

    @Test fun `phone name prefers the name set in Android settings`() {
        assertEquals("Galaxy A71", TesterIdentity.deviceName(" Galaxy A71 ", "samsung", "SM-A715F"))
        assertEquals("Samsung SM-A715F", TesterIdentity.deviceName("", "samsung", "SM-A715F"))
        assertEquals("Samsung SM-A715F", TesterIdentity.deviceName(null, "samsung", "SM-A715F"))
        assertEquals("HP", TesterIdentity.deviceName(null, "", ""))
        assertEquals(TesterIdentity.MAX, TesterIdentity.deviceName("x".repeat(60), "a", "b").length)
    }

    // Firestore rules are still open: only the part before @ leaves the phone (owner, 9 Des).
    @Test fun `label shows name, phone and the email name only`() {
        val label = TesterIdentity.label("Linda", "Galaxy A71", "border11@gmail.com")
        assertEquals("Linda · Galaxy A71 · border11", label)
        assertFalse(label.contains('@'))
    }
}
