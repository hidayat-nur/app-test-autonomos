package com.appautomation.domain.daily

/** What an app's Play Store page says. Pure, so every phrasing is unit-tested. */
enum class PlayPageVerdict {
    INSTALL, OPEN, MISSING, INCOMPATIBLE;

    companion object {
        private val INCOMPATIBLE_TEXT = setOf("isn't compatible", "is not compatible", "tidak kompatibel", "not compatible with",
            "isn't available for your device", "tidak tersedia untuk perangkat")
        private val MISSING_TEXT = setOf("item not found", "not available", "tidak tersedia", "tidak ditemukan", "isn't available", "can't find")

        /** Null while the page is still loading. Install wins over any text; incompatible over "not available". */
        fun of(nodes: List<NodeSnapshot>): PlayPageVerdict? = when {
            ButtonText.findClickable(nodes, ButtonText.INSTALL) != null -> INSTALL
            ButtonText.anyVisible(nodes, INCOMPATIBLE_TEXT, contains = true) -> INCOMPATIBLE
            ButtonText.anyVisible(nodes, MISSING_TEXT, contains = true) -> MISSING
            ButtonText.findClickable(nodes, ButtonText.OPEN) != null -> OPEN
            else -> null
        }
    }
}
