package com.appautomation.domain.daily

/** Pure rules for the Play Store rating flow (verified on the A71, 28 Nov 2026). */
object RatingScreen {

    /** Tap the stars only when the whole bar is inside the app window (else the tap can land on the nav bar). */
    fun fullyOnScreen(b: Bounds, windowHeight: Int): Boolean =
        b.width > 0 && b.height > 0 && b.top >= 0 && b.bottom <= windowHeight

    /** Centre of the n-th of five equal star slots. */
    fun starX(bar: Bounds, stars: Int): Float {
        val slot = bar.width / 5f
        return bar.left + slot * (stars.coerceIn(1, 5) - 0.5f)
    }

    private val COUNTER = Regex("^(\\d+)\\s*/\\s*\\d+$")

    /** "54/500" → 54: the composer's character counter, the only reliable sign the text field took the review. */
    fun counterValue(text: String?): Int? = text?.trim()?.let { COUNTER.find(it)?.groupValues?.get(1)?.toIntOrNull() }

    /** This account already left feedback/a review: the page shows it with an Edit action. */
    fun alreadyRated(labels: List<String>): Boolean {
        val l = labels.map { NodeSnapshot.normalize(it) }
        val own = l.any { it == "masukan pribadi anda" || it == "ulasan anda" || it == "your review" || it == "your private feedback" }
        val edit = l.any { it.startsWith("edit masukan") || it.startsWith("edit ulasan") || it.startsWith("edit your") }
        return own && edit
    }

    fun isThanks(label: String?): Boolean {
        val l = NodeSnapshot.normalize(label)
        return l.startsWith("terima kasih telah berbagi") || l.startsWith("thanks for sharing") || l.startsWith("thank you for sharing")
    }

    private val POST = setOf("posting", "post", "kirim", "submit", "send", "publikasikan")

    /** The composer's submit button. Exact match: "Selesai" closes the thank-you dialog instead. */
    fun isPostLabel(label: String?): Boolean = NodeSnapshot.normalize(label) in POST
}
