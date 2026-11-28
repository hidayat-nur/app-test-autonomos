package com.appautomation.domain.daily

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class RatingScreenTest {

    /** A71, Play "Akses Awal" sheet: the stars sat at y 2196..2322 on a 2183 px tall window → the tap hit the nav bar. */
    @Test fun `stars partly below the window are not tappable yet`() =
        assertFalse(RatingScreen.fullyOnScreen(Bounds(63, 2196, 1017, 2322), windowHeight = 2183))

    @Test fun `stars fully inside the window are tappable`() =
        assertTrue(RatingScreen.fullyOnScreen(Bounds(63, 1321, 1017, 1447), windowHeight = 2183))

    @Test fun `zero-size bounds (off screen) are not tappable`() =
        assertFalse(RatingScreen.fullyOnScreen(Bounds(0, 0, 0, 0), windowHeight = 2183))

    @Test fun `x for n stars lands inside the n-th fifth of the bar`() {
        val bar = Bounds(63, 1321, 1017, 1447)
        val w = bar.width / 5.0
        for (n in 1..5) {
            val x = RatingScreen.starX(bar, n)
            assertTrue("n=$n x=$x", x > bar.left + w * (n - 1) && x < bar.left + w * n)
        }
    }

    @Test fun `review counter tells whether the text was accepted`() {
        assertEquals(0, RatingScreen.counterValue("0/500"))
        assertEquals(54, RatingScreen.counterValue("54/500"))
        assertNull(RatingScreen.counterValue("Posting"))
    }

    /** A71 LoketPro after posting: the page lists "Masukan pribadi Anda" + "Edit masukan Anda". */
    @Test fun `already rated - private feedback or public review of this account`() {
        assertTrue(RatingScreen.alreadyRated(listOf("Masukan pribadi Anda", "Bordertech 0019", "Nilai bintang: 5.0", "Edit masukan Anda")))
        assertTrue(RatingScreen.alreadyRated(listOf("Ulasan Anda", "Edit ulasan Anda")))
        assertTrue(RatingScreen.alreadyRated(listOf("Your review", "Edit your review")))
        assertFalse(RatingScreen.alreadyRated(listOf("Masukan pribadi untuk developer", "Tulis masukan")))
        assertFalse(RatingScreen.alreadyRated(listOf("Beri rating aplikasi ini", "Tulis ulasan")))
    }

    @Test fun `thank-you dialog after posting`() {
        assertTrue(RatingScreen.isThanks("Terima kasih telah berbagi!"))
        assertTrue(RatingScreen.isThanks("Thanks for sharing!"))
        assertFalse(RatingScreen.isThanks("Selesai"))
    }

    /** "Selesai" is the thank-you dialog's button, not the composer's Post: it must not count as one. */
    @Test fun `post labels exclude selesai`() {
        assertTrue(RatingScreen.isPostLabel("Posting"))
        assertTrue(RatingScreen.isPostLabel("Post"))
        assertFalse(RatingScreen.isPostLabel("Selesai"))
        assertFalse(RatingScreen.isPostLabel("Posting ulasan lain"))
    }
}
