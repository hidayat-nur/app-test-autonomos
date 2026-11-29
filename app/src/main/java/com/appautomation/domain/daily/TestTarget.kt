package com.appautomation.domain.daily

/**
 * What counts as "the app is in front" during a Test. A web app built as a Trusted Web Activity
 * shows its content inside the phone's browser (Chrome Custom Tab), so for those the browser
 * that hosts it counts too; for every other app a browser in front means the test escaped.
 */
data class TestTarget(val packageName: String, val isWebApp: Boolean) {

    fun isInFront(front: String?): Boolean = when {
        front == null -> false
        front == packageName -> true
        // Android's runtime-permission dialog sits on top of the app that asked; the gesture loop
        // dismisses it with Back (never grants) and the app is back in front.
        front in PERMISSION_DIALOGS -> true
        else -> isWebApp && front in BROWSERS
    }

    companion object {
        val PERMISSION_DIALOGS = setOf("com.google.android.permissioncontroller", "com.android.permissioncontroller")
        val BROWSERS = setOf(
            "com.android.chrome", "com.chrome.beta", "com.chrome.dev", "org.chromium.chrome",
            "org.mozilla.firefox", "com.opera.browser", "com.opera.mini.native", "com.brave.browser",
            "com.microsoft.emmx", "com.UCMobile.intl", "com.kiwibrowser.browser", "com.duckduckgo.mobile.android",
            "com.sec.android.app.sbrowser", "mark.via.gp", "com.amazon.cloud9", "com.android.browser"
        )
    }
}
