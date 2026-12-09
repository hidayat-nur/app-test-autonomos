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

    // Review Langkah 0: an address typed in the name field must not reach the open reports.
    @Test fun `a name never carries an email address or the label separator`() {
        assertEquals("border11", TesterIdentity.clean("border11@gmail.com"))
        assertEquals("Linda Sari", TesterIdentity.clean("Linda · Sari"))
        assertNull(TesterIdentity.clean("@gmail.com"))
        assertFalse(TesterIdentity.label(TesterIdentity.clean("a@b.com")!!, TesterIdentity.deviceName("x@y.z", "m", "n"), "e@f.g").contains('@'))
    }

    @Test fun `a long name is never cut through an emoji`() {
        val name = "a".repeat(TesterIdentity.MAX - 1) + "\uD83D\uDE00"
        val cleaned = TesterIdentity.clean(name)!!
        assertFalse(cleaned.last().isHighSurrogate())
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
