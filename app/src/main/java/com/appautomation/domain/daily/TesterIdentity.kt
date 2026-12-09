package com.appautomation.domain.daily

/**
 * Who holds this phone (owner, 9 Des): the tester's name and the Google account signed in on it, asked once on
 * first start. The admin web and the Telegram messages name the phone "Linda · Galaxy A71 · border11".
 */
object TesterIdentity {
    const val MAX = 24
    private val SPACES = Regex("""\s+""")
    private val EMAIL = Regex("""[^\s@]+@[^\s@]+\.[^\s@]+""")

    /** "  linda   sari " → "linda sari"; blank → null; longer than [MAX] → cut. */
    fun clean(raw: String?): String? = raw?.trim()?.replace(SPACES, " ")?.take(MAX)?.trim()?.ifEmpty { null }

    fun validEmail(raw: String?): String? = raw?.trim()?.takeIf { EMAIL.matches(it) }

    /** The name in Android settings ("Galaxy A71") when set, else brand and model ("Samsung SM-A715F"). */
    fun deviceName(settingsName: String?, manufacturer: String, model: String): String =
        clean(settingsName) ?: clean(DailyReport.brandModel(manufacturer, model))!!

    /** Only the part before @ leaves the phone: the reports are readable while the Firestore rules stay open. */
    fun label(name: String, phone: String, email: String): String = "$name · $phone · ${email.substringBefore('@')}"
}
