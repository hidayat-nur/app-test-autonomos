package com.appautomation.domain.daily

/**
 * The Test tab works on the team's job list only: apps that are on the admin web (master_apps,
 * status PUBLISHED) AND installed on this phone. Personal apps (bank, chat) never appear, are never
 * tested and can never be uninstalled from there.
 */
object WebAppFilter {

    fun <T> onlyWebApps(items: List<T>, packageOf: (T) -> String, webPackages: Set<String>): List<T> =
        items.filter { packageOf(it) in webPackages }

    /** Saved selections from before the filter existed may hold personal apps: drop them. */
    fun <V> prune(selected: Map<String, V>, visiblePackages: Set<String>): Map<String, V> =
        selected.filterKeys { it in visiblePackages }
}
