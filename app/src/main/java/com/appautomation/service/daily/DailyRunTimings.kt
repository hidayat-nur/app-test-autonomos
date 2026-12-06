package com.appautomation.service.daily

/** Every wait in the daily pipeline, in one place (SPEC §6). Milliseconds. */
object DailyRunTimings {
    const val DIALOG_CONFIRM = 8_000L        // system uninstall dialog button
    const val UNINSTALL_GONE = 20_000L       // package disappears after confirm
    const val PAGE_LOAD = 15_000L            // Play Store / Chrome page renders
    const val OPT_IN_RESULT = 12_000L        // "You are a tester" after the click
    const val INSTALL_COMPLETE = 4 * 60_000L // download + install
    const val UPDATE_COMPLETE = 4 * 60_000L
    const val APP_LAUNCH = 10_000L           // app comes to the foreground
    const val APP_SETTLE = 3_000L            // splash / first frame
    const val ACCOUNT_SCREEN = 6_000L        // late sign-in/onboarding buttons after the splash (Play Store, 6 Des)
    const val LOGIN_SUBMIT = 10_000L         // password field disappears after submit
    const val RATING_PAGE_LOAD = 4_000L      // existing rating flow's wait
    const val BETWEEN_TASKS = 1_200L
    const val AFTER_CLICK = 1_000L
    const val BUTTON_APPEAR = 3_000L         // a button we just saw should be clickable within this
    const val TASK_MAX = 12 * 60_000L        // hard cap per task (install/update 4 min + login AI)
    const val CALL_WAIT = 120_000L          // a phone call usually ends: wait before pausing the run
    const val OFFLINE_WAIT = 60_000L         // wait this long for the network before pausing the run
    const val SCREEN_LOCK_MAX = 3 * 60 * 60_000L // screen kept on at most this long per run segment
    const val AGENT_SETTLE = 800L            // screen agent: animation pause once the screen has changed
    const val AGENT_SETTLE_MAX = 4_000L      // screen agent: longest wait for the screen to react to an action
    const val AGENT_SETTLE_POLL = 400L
    const val AGENT_SCREENSHOT = 3_000L      // screen agent: takeScreenshot callback
}
