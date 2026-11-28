package com.appautomation.service

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.graphics.Path
import android.graphics.Rect
import android.util.DisplayMetrics
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import com.appautomation.domain.daily.Bounds
import com.appautomation.domain.daily.RatingScreen
import kotlinx.coroutines.*
import kotlin.random.Random

class AutomationAccessibilityService : AccessibilityService() {
    
    companion object {
        private const val TAG = "AccessibilityService"

        // Max wait per rating step (find star / edit field / post button).
        private const val RATING_STEP_TIMEOUT = 8000L
        
        @Volatile
        private var instance: AutomationAccessibilityService? = null
        
        fun getInstance(): AutomationAccessibilityService? = instance
        
        fun isServiceEnabled(): Boolean = instance != null
        
        // Browser and external app blacklist
        private val BROWSER_PACKAGES = setOf(
            "com.android.chrome",
            "com.chrome.beta",
            "com.chrome.dev",
            "org.mozilla.firefox",
            "com.opera.browser",
            "com.opera.mini.native",
            "com.brave.browser",
            "com.microsoft.emmx",
            "com.UCMobile.intl",
            "com.kiwibrowser.browser",
            "com.duckduckgo.mobile.android",
            "org.chromium.chrome",
            "com.sec.android.app.sbrowser", // Samsung Internet
            "mark.via.gp",
            "com.amazon.cloud9",
            "com.android.browser"
        )
    }
    
    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    // gestureJob is set on Main and its loop runs on Default; gestureCount is
    // incremented on Default and read on Main — @Volatile keeps them consistent.
    @Volatile private var gestureJob: Job? = null
    @Volatile private var gestureCount = 0

    // These are read/written from BOTH the Main thread (onAccessibilityEvent,
    // relaunch coroutines) and the Default thread (the gesture loop). They must be
    // @Volatile so a write on one thread is observed on the other — otherwise the
    // pause flag can get "stuck" and gestures keep firing in the wrong app.
    @Volatile private var currentTargetPackage: String? = null
    @Volatile private var currentActivePackage: String? = null
    @Volatile private var isGesturePaused = false
    @Volatile private var lastRelaunchTime = 0L
    @Volatile private var relaunchJob: Job? = null
    
    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
        Log.d(TAG, "Accessibility service connected")
    }
    
    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        event?.let {
            if (it.eventType == AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) {
                val packageName = it.packageName?.toString()
                currentActivePackage = packageName
                
                Log.d(TAG, "Window changed: $packageName (target: $currentTargetPackage)")
                
                // B1: only police the browser while a random-interaction session is
                // running. Outside a session (no target package) the user — or the
                // daily pipeline's opt-in step — may legitimately be in Chrome, and
                // pressing BACK on them closed the Play "Become a tester" page.
                val sessionActive = currentTargetPackage != null && gestureJob?.isActive == true
                if (sessionActive && packageName != null && BROWSER_PACKAGES.contains(packageName)) {
                    Log.e(TAG, "🚫 BROWSER DETECTED: $packageName - BLOCKING NOW!")
                    isGesturePaused = true
                    // Route through the shared debounced/single-flighted helper so this
                    // (Main) path and the gesture loop (Default) can't spawn overlapping
                    // BACK+relaunch coroutines.
                    scheduleExitAndRelaunch("browser")
                    return
                }
                
                // Check if we're in target app or not
                if (currentTargetPackage != null && packageName != null) {
                    if (packageName == currentTargetPackage) {
                        // Back in target app - resume gestures
                        if (isGesturePaused) {
                            isGesturePaused = false
                            relaunchJob?.cancel()
                            relaunchJob = null
                            Log.d(TAG, "✅ Back in target app - resuming gestures")
                        }
                    } else if (!packageName.startsWith("com.android.systemui")) {
                        // Switched to different app (not browser, handled above)
                        if (!isGesturePaused) {
                            isGesturePaused = true
                            Log.w(TAG, "⚠️ ESCAPED TO: $packageName")
                        }
                        // Same shared debounced/single-flighted relaunch as the gesture loop.
                        scheduleExitAndRelaunch("escaped:$packageName")
                    }
                }
            }
        }
    }
    
    override fun onInterrupt() {
        Log.d(TAG, "Service interrupted")
    }
    
    override fun onDestroy() {
        super.onDestroy()
        instance = null
        gestureJob?.cancel()
        serviceScope.cancel()
        Log.d(TAG, "Accessibility service destroyed")
    }
    
    /**
     * Perform a click gesture at specific coordinates
     */
    fun performClick(x: Float, y: Float, duration: Long = 100): Boolean {
        return try {
            val path = Path().apply { moveTo(x, y) }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
                .build()
            
            // Fire and forget - don't wait for callback
            dispatchGesture(gesture, null, null)
            Log.d(TAG, "✅ Click dispatched at ($x, $y)")
            true
        } catch (e: Exception) {
            Log.e(TAG, "❌ FAILED to perform click: ${e.message}", e)
            false
        }
    }
    
    /**
     * Perform a swipe gesture
     */
    fun performSwipe(
        startX: Float, startY: Float,
        endX: Float, endY: Float,
        duration: Long = 300
    ): Boolean {
        return try {
            val path = Path().apply {
                moveTo(startX, startY)
                lineTo(endX, endY)
            }
            val gesture = GestureDescription.Builder()
                .addStroke(GestureDescription.StrokeDescription(path, 0, duration))
                .build()
            
            // Fire and forget - don't wait for callback
            dispatchGesture(gesture, null, null)
            Log.d(TAG, "✅ Swipe dispatched")
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to perform swipe", e)
            false
        }
    }
    
    /**
     * Scroll down the screen
     */
    fun scrollDown() {
        val displayMetrics: DisplayMetrics = resources.displayMetrics
        val screenHeight = displayMetrics.heightPixels
        val screenWidth = displayMetrics.widthPixels
        
        performSwipe(
            screenWidth / 2f,
            screenHeight * 0.7f,
            screenWidth / 2f,
            screenHeight * 0.3f,
            duration = 400
        )
    }
    
    /**
     * Scroll up the screen
     */
    fun scrollUp() {
        val displayMetrics: DisplayMetrics = resources.displayMetrics
        val screenHeight = displayMetrics.heightPixels
        val screenWidth = displayMetrics.widthPixels
        
        performSwipe(
            screenWidth / 2f,
            screenHeight * 0.3f,
            screenWidth / 2f,
            screenHeight * 0.7f,
            duration = 400
        )
    }
    
    /**
     * Perform random interactions (clicks and scrolls)
     */
    fun startRandomInteractions(intervalMillis: Long = 500, targetPackage: String? = null) {
        stopRandomInteractions()
        
        currentTargetPackage = targetPackage
        Log.d(TAG, "🎮 Starting random interactions (interval: ${intervalMillis}ms)")
        Log.d(TAG, "📱 Target package: $targetPackage")
        Log.d(TAG, "📱 Service instance: ${if (instance != null) "ACTIVE" else "NULL"}")
        
        // B4: run the gesture loop (which walks the accessibility tree recursively)
        // on a background dispatcher so the main looper stays free. The underlying
        // AccessibilityService calls (rootInActiveWindow, dispatchGesture,
        // performGlobalAction) are safe to invoke from any thread.
        gestureJob = serviceScope.launch(Dispatchers.Default) {
            // First gesture immediately
            Log.d(TAG, "🔥 Performing FIRST gesture NOW...")
            performRandomGesture()

            // Then loop with interval
            while (isActive) {
                delay(intervalMillis)
                val startTime = System.currentTimeMillis()
                performRandomGesture()
                val elapsed = System.currentTimeMillis() - startTime
                Log.d(TAG, "⏱️ Gesture execution took ${elapsed}ms")
            }
        }
    }
    
    /**
     * Stop random interactions
     */
    fun stopRandomInteractions() {
        if (gestureJob != null) {
            Log.d(TAG, "🛑 Stopping random interactions (performed $gestureCount gestures)")
            gestureCount = 0
        }
        gestureJob?.cancel()
        gestureJob = null
        relaunchJob?.cancel()
        relaunchJob = null
        currentTargetPackage = null
        currentActivePackage = null
        isGesturePaused = false
        lastRelaunchTime = 0
    }
    
    /**
     * Exit the current (wrong) app and bring the target app back to the front.
     * Debounced (1s) and single-flighted via [relaunchJob] so the gesture loop —
     * which ticks every ~500ms — cannot spawn overlapping BACK+relaunch coroutines
     * (which previously caused a relaunch storm / flicker). Clears the pause flag
     * once the target is restored.
     */
    private fun scheduleExitAndRelaunch(reason: String) {
        val now = System.currentTimeMillis()
        if (now - lastRelaunchTime < 1000) return
        lastRelaunchTime = now
        relaunchJob?.cancel()
        relaunchJob = serviceScope.launch {
            Log.w(TAG, "🔄 Exit+relaunch ($reason) → $currentTargetPackage")
            performGlobalAction(GLOBAL_ACTION_BACK)
            delay(500)
            if (getCurrentPackageName() != currentTargetPackage) {
                relaunchtargetApp()
                delay(500)
            }
            isGesturePaused = false
            Log.d(TAG, "▶️ RESUME gestures after $reason")
        }
    }

    /**
     * Relaunch target app when user switches away
     */
    private fun relaunchtargetApp() {
        currentTargetPackage?.let { packageName ->
            try {
                val intent = packageManager.getLaunchIntentForPackage(packageName)
                if (intent != null) {
                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)
                    intent.addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP)
                    startActivity(intent)
                    Log.d(TAG, "🔄 Relaunched target app: $packageName")
                } else {
                    Log.e(TAG, "❌ Cannot relaunch: No launch intent for $packageName")
                }
            } catch (e: Exception) {
                Log.e(TAG, "❌ Failed to relaunch app", e)
            }
        }
    }
    
    /**
     * Get current active package from accessibility tree
     */
    private fun getCurrentPackageName(): String? {
        return try {
            rootInActiveWindow?.packageName?.toString()
        } catch (e: Exception) {
            null
        }
    }
    
    /**
     * Perform a random gesture (tap, scroll, swipe)
     */
    private fun performRandomGesture() {
        // CRITICAL CHECK 1: Don't perform if paused
        if (isGesturePaused) {
            Log.d(TAG, "⏸️ Gesture BLOCKED - paused flag")
            return
        }
        
        // CRITICAL CHECK 2: Real-time package verification
        val currentPkg = getCurrentPackageName()
        
        // Block if it's a browser
        if (currentPkg != null && BROWSER_PACKAGES.contains(currentPkg)) {
            Log.e(TAG, "🚫 GESTURE BLOCKED - Browser detected: $currentPkg")
            isGesturePaused = true
            scheduleExitAndRelaunch("browser")
            return
        }

        // Block if not in target app
        if (currentPkg != null && currentPkg != currentTargetPackage) {
            Log.w(TAG, "⚠️ GESTURE BLOCKED - Not in target app: $currentPkg vs $currentTargetPackage")
            isGesturePaused = true
            scheduleExitAndRelaunch("wrong-app")
            return
        }
        
        gestureCount++
        val displayMetrics: DisplayMetrics = resources.displayMetrics
        val screenHeight = displayMetrics.heightPixels
        val screenWidth = displayMetrics.widthPixels
        
        val random = Random.Default
        val actionType = random.nextInt(100)
        
        when {
            actionType < 15 -> {
                // 15% - Try bottom navigation tabs
                if (clickBottomNavigation(screenWidth, screenHeight)) {
                    Log.d(TAG, "📱 Gesture #$gestureCount: BOTTOM NAV")
                    return
                }
            }
            actionType < 25 -> {
                // 10% - Try floating action button (FAB)
                if (clickFloatingActionButton(screenWidth, screenHeight)) {
                    Log.d(TAG, "🔘 Gesture #$gestureCount: FAB BUTTON")
                    return
                }
            }
            actionType < 35 -> {
                // 10% - Try toolbar/action bar buttons
                if (clickToolbarButtons(screenWidth, screenHeight)) {
                    Log.d(TAG, "🔝 Gesture #$gestureCount: TOOLBAR BUTTON")
                    return
                }
            }
            actionType < 50 -> {
                // 15% - Try to click any UI element
                try {
                    if (clickRandomClickableElement()) {
                        Log.d(TAG, "✅ Gesture #$gestureCount: CLICKED UI ELEMENT")
                        return
                    }
                } catch (e: Exception) {
                    Log.e(TAG, "⚠️ UI click failed", e)
                }
            }
        }
        
        // Fallback to random gestures (50%)
        val gestureType = random.nextInt(10)
        
        when (gestureType) {
            0, 1, 2, 3 -> {
                // 40% - Tap random area (avoid top-right corner where bubble is)
                val safeX = random.nextInt((screenWidth * 0.2f).toInt(), (screenWidth * 0.7f).toInt()).toFloat()
                val safeY = random.nextInt((screenHeight * 0.25f).toInt(), (screenHeight * 0.8f).toInt()).toFloat()
                performClick(safeX, safeY)
                Log.d(TAG, "👆 Gesture #$gestureCount: TAP at (${safeX.toInt()}, ${safeY.toInt()})")
            }
            4, 5, 6 -> {
                // 30% - Scroll down
                scrollDown()
                Log.d(TAG, "👇 Gesture #$gestureCount: SCROLL DOWN")
            }
            7, 8 -> {
                // 20% - Scroll up
                scrollUp()
                Log.d(TAG, "👆 Gesture #$gestureCount: SCROLL UP")
            }
            9 -> {
                // 10% - Swipe left
                val startX = screenWidth * 0.7f
                val endX = screenWidth * 0.3f
                val y = screenHeight * 0.5f
                performSwipe(startX, y, endX, y, 200)
                Log.d(TAG, "👈 Gesture #$gestureCount: SWIPE LEFT")
            }
        }
    }
    
    /**
     * Try to click bottom navigation tabs
     */
    private fun clickBottomNavigation(screenWidth: Int, screenHeight: Int): Boolean {
        try {
            val rootNode = rootInActiveWindow ?: return false
            val bottomNodes = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
            
            // Find clickable elements in bottom 15% of screen
            findBottomElements(rootNode, bottomNodes, screenHeight)
            
            if (bottomNodes.isEmpty()) {
                return false
            }

            // Filter for likely navigation items
            val navNodes = bottomNodes.filter { node ->
                val className = node.className?.toString() ?: ""
                val desc = node.contentDescription?.toString()?.lowercase() ?: ""

                className.contains("Tab") ||
                className.contains("BottomNavigationItemView") ||
                desc.contains("tab") || desc.contains("navigation")
            }

            val targetNode = (if (navNodes.isNotEmpty()) navNodes else bottomNodes).randomOrNull()

            if (targetNode != null) {
                val bounds = Rect()
                targetNode.getBoundsInScreen(bounds)
                val text = targetNode.text?.toString() ?: targetNode.contentDescription?.toString() ?: "Nav"
                Log.d(TAG, "📱 Bottom nav: '$text'")

                // B5: do not recycle() manually — nodes overlap with the root tree and
                // double-recycling throws IllegalStateException on API < 33. GC handles cleanup.
                return performClick(bounds.centerX().toFloat(), bounds.centerY().toFloat())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error clicking bottom nav", e)
        }
        return false
    }
    
    /**
     * Try to click floating action button (FAB)
     */
    private fun clickFloatingActionButton(screenWidth: Int, screenHeight: Int): Boolean {
        try {
            val rootNode = rootInActiveWindow ?: return false
            val fabNodes = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
            
            findFabElements(rootNode, fabNodes)
            
            if (fabNodes.isEmpty()) {
                return false
            }

            val fabNode = fabNodes.firstOrNull()
            if (fabNode != null) {
                val bounds = Rect()
                fabNode.getBoundsInScreen(bounds)
                Log.d(TAG, "🔘 FAB found at (${bounds.centerX()}, ${bounds.centerY()})")

                // B5: no manual recycle() — see clickBottomNavigation.
                return performClick(bounds.centerX().toFloat(), bounds.centerY().toFloat())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error clicking FAB", e)
        }
        return false
    }
    
    /**
     * Try to click toolbar/action bar buttons
     */
    private fun clickToolbarButtons(screenWidth: Int, screenHeight: Int): Boolean {
        try {
            val rootNode = rootInActiveWindow ?: return false
            val toolbarNodes = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
            
            // Find clickable elements in top 15% of screen
            findTopElements(rootNode, toolbarNodes, screenHeight)
            
            if (toolbarNodes.isEmpty()) {
                return false
            }

            // Filter out back/close buttons, prefer action buttons
            val actionNodes = toolbarNodes.filter { node ->
                val text = node.text?.toString()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.lowercase() ?: ""

                !text.contains("back") && !text.contains("close") &&
                !desc.contains("back") && !desc.contains("navigate up") &&
                !desc.contains("close")
            }

            val targetNode = (if (actionNodes.isNotEmpty()) actionNodes else toolbarNodes).randomOrNull()

            if (targetNode != null) {
                val bounds = Rect()
                targetNode.getBoundsInScreen(bounds)
                val text = targetNode.text?.toString() ?: targetNode.contentDescription?.toString() ?: "Action"
                Log.d(TAG, "🔝 Toolbar: '$text'")

                // B5: no manual recycle() — see clickBottomNavigation.
                return performClick(bounds.centerX().toFloat(), bounds.centerY().toFloat())
            }
        } catch (e: Exception) {
            Log.e(TAG, "Error clicking toolbar", e)
        }
        return false
    }
    
    /**
     * Find elements in bottom area of screen
     */
    private fun findBottomElements(
        node: android.view.accessibility.AccessibilityNodeInfo,
        result: MutableList<android.view.accessibility.AccessibilityNodeInfo>,
        screenHeight: Int
    ) {
        try {
            if (result.size > 20) return
            
            if (node.isClickable && node.isVisibleToUser && node.isEnabled) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                
                // Bottom 15% of screen
                if (bounds.centerY() > screenHeight * 0.85) {
                    result.add(node)
                }
            }
            
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                findBottomElements(child, result, screenHeight)
            }
        } catch (e: Exception) {
            // Silent fail
        }
    }
    
    /**
     * Find floating action button elements
     */
    private fun findFabElements(
        node: android.view.accessibility.AccessibilityNodeInfo,
        result: MutableList<android.view.accessibility.AccessibilityNodeInfo>
    ) {
        try {
            if (result.size > 5) return
            
            val className = node.className?.toString() ?: ""
            
            if (node.isClickable && node.isVisibleToUser && node.isEnabled &&
                (className.contains("FloatingActionButton") || className.contains("FAB"))) {
                result.add(node)
            }
            
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                findFabElements(child, result)
            }
        } catch (e: Exception) {
            // Silent fail
        }
    }
    
    /**
     * Find elements in top area of screen (toolbar)
     */
    private fun findTopElements(
        node: android.view.accessibility.AccessibilityNodeInfo,
        result: MutableList<android.view.accessibility.AccessibilityNodeInfo>,
        screenHeight: Int
    ) {
        try {
            if (result.size > 15) return
            
            if (node.isClickable && node.isVisibleToUser && node.isEnabled) {
                val bounds = Rect()
                node.getBoundsInScreen(bounds)
                
                // Top 15% of screen
                if (bounds.centerY() < screenHeight * 0.15) {
                    result.add(node)
                }
            }
            
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                findTopElements(child, result, screenHeight)
            }
        } catch (e: Exception) {
            // Silent fail
        }
    }
    
    /**
     * Find and click a random clickable UI element
     */
    private fun clickRandomClickableElement(): Boolean {
        try {
            val rootNode = rootInActiveWindow ?: return false
            val clickableNodes = mutableListOf<android.view.accessibility.AccessibilityNodeInfo>()
            
            // Recursively find all clickable nodes (with limit to avoid slowness)
            findClickableNodes(rootNode, clickableNodes, maxDepth = 15)
            
            if (clickableNodes.isEmpty()) {
                Log.d(TAG, "⚠️ No clickable elements found")
                return false
            }
            
            Log.d(TAG, "📊 Found ${clickableNodes.size} clickable elements")
            
            // Simple filter - just avoid back/close buttons
            val safeNodes = clickableNodes.filter { node ->
                val text = node.text?.toString()?.lowercase() ?: ""
                val desc = node.contentDescription?.toString()?.lowercase() ?: ""
                
                val isDangerous = text.contains("back") || text.contains("close") || 
                                 text.contains("exit") || desc.contains("back") || 
                                 desc.contains("close") || desc.contains("navigate up")
                
                !isDangerous && node.isVisibleToUser
            }
            
            val targetNodes = if (safeNodes.isNotEmpty()) safeNodes else clickableNodes.take(10)

            if (targetNodes.isEmpty()) {
                return false
            }

            // Pick random element and click it
            val randomNode = targetNodes.random()
            val bounds = Rect()
            randomNode.getBoundsInScreen(bounds)

            val centerX = bounds.centerX().toFloat()
            val centerY = bounds.centerY().toFloat()

            val text = randomNode.text?.toString() ?: randomNode.contentDescription?.toString() ?: "Unknown"
            Log.d(TAG, "🎯 Clicking UI: '$text' at ($centerX, $centerY)")

            // B5: no manual recycle() — see clickBottomNavigation.
            return performClick(centerX, centerY)
        } catch (e: Exception) {
            Log.e(TAG, "❌ Error finding clickable: ${e.message}")
            return false
        }
    }
    
    /**
     * Recursively find all clickable nodes in the view hierarchy
     */
    private fun findClickableNodes(
        node: android.view.accessibility.AccessibilityNodeInfo,
        result: MutableList<android.view.accessibility.AccessibilityNodeInfo>,
        maxDepth: Int = 15,
        currentDepth: Int = 0
    ) {
        try {
            if (currentDepth > maxDepth) return
            if (result.size > 50) return // Max 50 elements for speed
            
            if (node.isClickable && node.isVisibleToUser && node.isEnabled) {
                result.add(node)
            }
            
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                findClickableNodes(child, result, maxDepth, currentDepth + 1)
            }
        } catch (e: Exception) {
            // Silent fail untuk speed
        }
    }
    
    // ----------------------------------------------------------------------
    // Auto-rating (T3 helpers + T4 flow). Operates on the CURRENTLY visible
    // Play Store details page (AutomationManager opens it first). Best-effort:
    // each step has a timeout; a miss returns false so the caller can skip.
    // ----------------------------------------------------------------------

    /** Generic depth-limited search for the first node matching [predicate]. */
    private fun findNode(predicate: (android.view.accessibility.AccessibilityNodeInfo) -> Boolean): android.view.accessibility.AccessibilityNodeInfo? {
        val root = try { rootInActiveWindow } catch (e: Exception) { null } ?: return null
        return findNodeRecursive(root, predicate, 0)
    }

    private fun findNodeRecursive(
        node: android.view.accessibility.AccessibilityNodeInfo,
        predicate: (android.view.accessibility.AccessibilityNodeInfo) -> Boolean,
        depth: Int
    ): android.view.accessibility.AccessibilityNodeInfo? {
        if (depth > 40) return null
        try {
            if (predicate(node)) return node
            for (i in 0 until node.childCount) {
                val child = node.getChild(i) ?: continue
                findNodeRecursive(child, predicate, depth + 1)?.let { return it }
            }
        } catch (e: Exception) {
            // Silent fail
        }
        return null
    }

    /** Find the rating star with the given value on the Play Store page. */
    fun findStarNode(stars: Int): android.view.accessibility.AccessibilityNodeInfo? {
        val labels = listOf(
            "rate $stars star", "rate $stars stars", "$stars star",
            "beri rating $stars bintang", "$stars bintang", "rating $stars"
        )
        return findNode { node ->
            val desc = node.contentDescription?.toString()?.lowercase() ?: ""
            val text = node.text?.toString()?.lowercase() ?: ""
            node.isVisibleToUser && node.isClickable &&
                labels.any { desc.contains(it) || text.contains(it) }
        }
    }

    /** Find the rating control. Modern Play Store renders it as a SeekBar /
     *  RatingBar with no per-star content-desc, so we tap it by position. */
    private fun findRatingBar(): android.view.accessibility.AccessibilityNodeInfo? = findNode { node ->
        val cls = node.className?.toString() ?: ""
        node.isVisibleToUser && node.isClickable && (cls.contains("SeekBar") || cls.contains("RatingBar"))
    }

    /** Find the review text field (EditText) in the composer. */
    private fun findEditText(): android.view.accessibility.AccessibilityNodeInfo? = findNode { node ->
        val cls = node.className?.toString() ?: ""
        node.isVisibleToUser && (node.isEditable || cls.contains("EditText"))
    }

    /** Return the node that currently holds input focus, if it is editable.
     *  This reaches Compose text fields that a tree walk can miss. */
    private fun focusedEditable(): android.view.accessibility.AccessibilityNodeInfo? = try {
        rootInActiveWindow
            ?.findFocus(android.view.accessibility.AccessibilityNodeInfo.FOCUS_INPUT)
            ?.takeIf { it.isEditable }
    } catch (e: Exception) {
        null
    }

    /** Find the Post/Submit button in the review composer. The label usually
     *  lives on a (non-clickable) TextView wrapped by a clickable parent, so we
     *  match the label exactly and let clickNode() tap its bounds. */
    fun findPostButton(): android.view.accessibility.AccessibilityNodeInfo? {
        val labels = listOf("posting", "post", "kirim", "submit", "send", "publikasikan", "selesai")
        return findNode { node ->
            val desc = node.contentDescription?.toString()?.lowercase()?.trim() ?: ""
            val text = node.text?.toString()?.lowercase()?.trim() ?: ""
            node.isVisibleToUser && labels.any { it == desc || it == text }
        }
    }

    /** Set text on an editable node via ACTION_SET_TEXT. */
    fun setTextOnNode(node: android.view.accessibility.AccessibilityNodeInfo, text: String): Boolean {
        return try {
            val args = android.os.Bundle().apply {
                putCharSequence(
                    android.view.accessibility.AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE,
                    text
                )
            }
            node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_SET_TEXT, args)
        } catch (e: Exception) {
            Log.e(TAG, "setTextOnNode failed", e)
            false
        }
    }

    /** Click a node semantically, falling back to a gesture at its center. */
    private fun clickNode(node: android.view.accessibility.AccessibilityNodeInfo): Boolean {
        if (node.isClickable &&
            node.performAction(android.view.accessibility.AccessibilityNodeInfo.ACTION_CLICK)
        ) {
            return true
        }
        val bounds = Rect()
        node.getBoundsInScreen(bounds)
        return performClick(bounds.centerX().toFloat(), bounds.centerY().toFloat())
    }

    /** Poll for a node until found or [timeoutMs] elapses. */
    private suspend fun awaitNode(
        timeoutMs: Long,
        finder: () -> android.view.accessibility.AccessibilityNodeInfo?
    ): android.view.accessibility.AccessibilityNodeInfo? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            finder()?.let { return it }
            delay(200)
        }
        return null
    }

    /**
     * Rating flow on the Play Store page that is in front (public "Beri rating" or, for testing
     * tracks, "Masukan pribadi untuk developer"). Verified on the A71 (28 Nov 2026):
     * 1) scroll until the whole star bar is inside the window, tap the n-th star;
     * 2) the composer MUST open (its "Posting" button) — otherwise stop: never tap blind on the
     *    store page, where "Uninstal" sits right there;
     * 3) type the review into the field just below the composer's stars, confirmed by the "x/500" counter;
     * 4) tap Posting and wait for the composer to close.
     */
    suspend fun performRatingOnCurrentScreen(stars: Int, reviewText: String): Boolean {
        return try {
            if (pageAlreadyRated()) {
                Log.d(TAG, "⭐ Already rated by this account: nothing to post")
                return true
            }
            // Tap the stars once they are fully visible AND the page stopped moving (a swipe keeps the
            // Play sheet flinging: on the A71 the bounds read mid-fling were 1 100 px off). Two tries.
            var opened = false
            for (attempt in 1..2) {
                val b = settledRatingBar()
                if (b != null) {
                    Log.d(TAG, "⭐ Tapping $stars stars on bar ${b.left}..${b.right} y=${b.centerY} (try $attempt)")
                    performClick(RatingScreen.starX(b, stars), b.centerY.toFloat())
                } else {
                    val star = findStarNode(stars)
                    if (star == null) { Log.w(TAG, "⭐ Rating: star bar not reachable"); return false }
                    clickNode(star)
                }
                if (awaitNode(RATING_STEP_TIMEOUT / 2) { findComposerPost() } != null) { opened = true; break }
            }
            if (!opened) {
                Log.w(TAG, "📮 Rating: composer did not open")
                return false
            }
            delay(600)

            if (reviewText.isNotBlank() && !typeReview(reviewText)) {
                Log.w(TAG, "📝 Review text not accepted")
                return false
            }

            val post = findComposerPost() ?: return false
            clickNode(post)
            // Posted = the thank-you dialog shows or the composer is gone; close the dialog with its "Selesai".
            val deadline = System.currentTimeMillis() + RATING_STEP_TIMEOUT
            var posted = false
            while (System.currentTimeMillis() < deadline) {
                delay(400)
                if (findNode { RatingScreen.isThanks(it.text?.toString()) } != null) {
                    posted = true
                    delay(400)
                    findNode { val l = (it.text ?: it.contentDescription)?.toString()?.trim()?.lowercase(); l == "selesai" || l == "done" }
                        ?.let { clickNode(it) }
                    break
                }
                if (findComposerPost() == null) { posted = true; break }
            }
            Log.d(TAG, if (posted) "✅ Rating posted ($stars stars)" else "📮 Composer still open after Posting")
            posted
        } catch (e: Exception) {
            Log.e(TAG, "performRatingOnCurrentScreen failed", e)
            false
        }
    }

    private fun findComposerPost(): android.view.accessibility.AccessibilityNodeInfo? = findNode { n ->
        n.isVisibleToUser && (RatingScreen.isPostLabel(n.text?.toString()) || RatingScreen.isPostLabel(n.contentDescription?.toString()))
    }

    /** Labels of every visible node in the active window, for page-level checks. */
    private fun visibleLabels(): List<String> {
        val out = ArrayList<String>()
        fun walk(n: android.view.accessibility.AccessibilityNodeInfo?, depth: Int) {
            if (n == null || depth > 40 || out.size > 400) return
            if (n.isVisibleToUser) (n.text ?: n.contentDescription)?.toString()?.let { if (it.isNotBlank()) out += it }
            for (i in 0 until n.childCount) walk(try { n.getChild(i) } catch (e: Exception) { null }, depth + 1)
        }
        walk(try { rootInActiveWindow } catch (e: Exception) { null }, 0)
        return out
    }

    /** The account's own feedback/review sits further down the page: look, scrolling a little, before rating. */
    private suspend fun pageAlreadyRated(): Boolean {
        repeat(4) {
            if (RatingScreen.alreadyRated(visibleLabels())) return true
            if (findRatingBar()?.let { RatingScreen.fullyOnScreen(boundsOf(it), resources.displayMetrics.heightPixels) } == true) return false
            val m = resources.displayMetrics
            performSwipe(m.widthPixels / 2f, m.heightPixels * 0.65f, m.widthPixels / 2f, m.heightPixels * 0.40f, duration = 700)
            delay(1_000)
        }
        return RatingScreen.alreadyRated(visibleLabels())
    }

    /** Scroll until the star bar is fully inside the window, then wait until its position stops changing. */
    private suspend fun settledRatingBar(): Bounds? {
        val windowH = resources.displayMetrics.heightPixels
        var scrolls = 0
        while (scrolls <= 6) {
            val bar = findRatingBar()
            if (bar != null && RatingScreen.fullyOnScreen(boundsOf(bar), windowH)) {
                var last = boundsOf(bar)
                repeat(6) {
                    delay(400)
                    val now = findRatingBar()?.let { boundsOf(it) } ?: return null
                    if (now == last && RatingScreen.fullyOnScreen(now, windowH)) return now
                    last = now
                }
            }
            if (scrolls == 6) break
            // Short, slow swipe: less fling than scrollDown().
            val m = resources.displayMetrics
            performSwipe(m.widthPixels / 2f, m.heightPixels * 0.65f, m.widthPixels / 2f, m.heightPixels * 0.40f, duration = 700)
            delay(1_000)
            scrolls++
        }
        return null
    }

    /** The composer's text field is Compose and often missing from the tree: focus it just below the stars. */
    private suspend fun typeReview(text: String): Boolean {
        var edit = focusedEditable() ?: findEditText()
        if (edit == null) {
            val bar = findRatingBar()
            val density = resources.displayMetrics.density
            val (x, y) = if (bar != null) {
                val b = boundsOf(bar)
                resources.displayMetrics.widthPixels / 2f to b.bottom + 45 * density
            } else {
                resources.displayMetrics.widthPixels / 2f to resources.displayMetrics.heightPixels * 0.4f
            }
            performClick(x, y)
            delay(800)
            edit = focusedEditable() ?: findEditText()
        }
        if (edit == null) return false
        setTextOnNode(edit, text)
        // The "x/500" counter recomposes a moment after the text lands (A71: read at 0.7 s it still said
        // 0 while the text was in). Poll up to 3 s; no counter on screen at all → trust the action.
        val deadline = System.currentTimeMillis() + 3_000
        var sawCounter = false
        while (System.currentTimeMillis() < deadline) {
            delay(300)
            val value = findNode { RatingScreen.counterValue(it.text?.toString()) != null }
                ?.let { RatingScreen.counterValue(it.text?.toString()) }
            if (value != null) sawCounter = true
            if ((value ?: 0) > 0) return true
        }
        return !sawCounter
    }

    private fun boundsOf(node: android.view.accessibility.AccessibilityNodeInfo): Bounds {
        val r = Rect().also { node.getBoundsInScreen(it) }
        return Bounds(r.left, r.top, r.right, r.bottom)
    }

    private suspend fun awaitGone(timeoutMs: Long, finder: () -> android.view.accessibility.AccessibilityNodeInfo?): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (finder() == null) return true
            delay(300)
        }
        return finder() == null
    }

    /**
     * Press back button
     */
    fun pressBack(): Boolean {
        return try {
            performGlobalAction(GLOBAL_ACTION_BACK)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to press back", e)
            false
        }
    }
    
    /**
     * Press home button
     */
    fun pressHome(): Boolean {
        return try {
            performGlobalAction(GLOBAL_ACTION_HOME)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to press home", e)
            false
        }
    }
    
    /**
     * Press recent apps button
     */
    fun pressRecents(): Boolean {
        return try {
            performGlobalAction(GLOBAL_ACTION_RECENTS)
            true
        } catch (e: Exception) {
            Log.e(TAG, "Failed to press recents", e)
            false
        }
    }
}
