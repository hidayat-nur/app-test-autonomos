package com.appautomation.domain.daily

/**
 * Android's own dialogs that pop over the app under test: runtime permissions and the package
 * installer. Every step dismisses them with Back (never grants). One list for the whole app:
 * Google builds, AOSP/OEM builds (OPPO, Xiaomi …) all name them "…permissioncontroller"/"…packageinstaller".
 */
object SystemDialogs {
    fun isPermission(pkg: String?): Boolean = pkg != null && pkg.endsWith(".permissioncontroller")
    fun isPermissionOrInstaller(pkg: String?): Boolean = isPermission(pkg) || (pkg != null && pkg.endsWith(".packageinstaller"))
}
