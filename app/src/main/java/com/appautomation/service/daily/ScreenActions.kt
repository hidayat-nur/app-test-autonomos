package com.appautomation.service.daily

import android.content.ClipData
import android.content.ClipDescription
import android.os.Build
import android.os.PersistableBundle
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
import android.view.accessibility.AccessibilityWindowInfo
import com.appautomation.domain.daily.Bounds
import com.appautomation.domain.daily.ButtonText
import com.appautomation.domain.daily.NodeSnapshot
import com.appautomation.service.AutomationAccessibilityService
import kotlinx.coroutines.delay

/**
 * The daily pipeline's only way to look at and touch the screen. Wraps the accessibility
 * service: every read becomes an Android-free [NodeSnapshot] list (so the heuristics are
 * testable) and every click is restricted to labels from [ButtonText].
 */
class ScreenActions(private val service: AutomationAccessibilityService) {

    private val TAG = "ScreenActions"
    private val MAX_DEPTH = 60
    private val MAX_NODES = 600
    private val POLL_MS = 300L

    /** One read of the screen: snapshots plus the live nodes they came from (for actions). */
    class Screen(val packageName: String?, val nodes: List<NodeSnapshot>, private val raw: Map<Int, AccessibilityNodeInfo>) {
        fun live(node: NodeSnapshot): AccessibilityNodeInfo? = raw[node.id]
    }

    fun currentPackage(): String? = try {
        service.rootInActiveWindow?.packageName?.toString()
    } catch (e: Exception) { null }

    /**
     * Walk every interactive window (dialogs included), active window first. Skipped: the keyboard
     * (its keys misled the agent on OREBITRA) and this app's own overlay windows (timer bubble).
     */
    fun snapshot(): Screen {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        try {
            val own = service.packageName
            service.rootInActiveWindow?.let { if (it.packageName?.toString() != own) roots.add(it) }
            service.windows?.forEach { w ->
                if (w.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD) return@forEach
                // Our own floating bubble (Jeda/Hentikan) must never be read or tapped: the agent once stopped the run with it (A71).
                w.root?.let { r -> if (r.packageName?.toString() != own && roots.none { it == r }) roots.add(r) }
            }
        } catch (e: Exception) {
            Log.w(TAG, "windows unavailable", e)
        }
        val nodes = ArrayList<NodeSnapshot>()
        val raw = HashMap<Int, AccessibilityNodeInfo>()
        var nextId = 0
        fun walk(n: AccessibilityNodeInfo, parent: Int?, depth: Int, pkg: String?) {
            if (depth > MAX_DEPTH || nodes.size >= MAX_NODES) return
            val id = nextId++
            val r = Rect().also { n.getBoundsInScreen(it) }
            nodes.add(
                NodeSnapshot(
                    id = id, parentId = parent,
                    text = n.text?.toString(), desc = n.contentDescription?.toString(),
                    className = n.className?.toString(), viewId = try { n.viewIdResourceName } catch (e: Exception) { null },
                    isClickable = n.isClickable, isEnabled = n.isEnabled, isVisible = n.isVisibleToUser,
                    isEditable = n.isEditable, isPassword = n.isPassword, isFocused = n.isFocused,
                    bounds = Bounds(r.left, r.top, r.right, r.bottom),
                    isShowingHint = try { n.isShowingHintText } catch (e: Exception) { false },
                    packageName = pkg
                )
            )
            raw[id] = n
            for (i in 0 until n.childCount) {
                val c = try { n.getChild(i) } catch (e: Exception) { null } ?: continue
                walk(c, id, depth + 1, pkg)
            }
        }
        roots.forEach { walk(it, null, 0, it.packageName?.toString()) }
        return Screen(currentPackage(), nodes, raw)
    }

    /** Labels for logcat: never a field's content, never an email (account chooser rows). */
    private fun logLabel(node: NodeSnapshot): String =
        if (node.isEditField) "<field>" else node.label.replace(Regex("[\\w.+-]+@[\\w.-]+"), "<email>").take(40)

    /** Semantic click, falling back to a tap at the node's centre (web content, Compose). */
    fun click(screen: Screen, node: NodeSnapshot): Boolean {
        if (ButtonText.isForbidden(node)) {
            Log.w(TAG, "Refusing to click forbidden label '${node.label}'")
            return false
        }
        val live = screen.live(node)
        if (live != null && live.isClickable && try { live.performAction(AccessibilityNodeInfo.ACTION_CLICK) } catch (e: Exception) { false }) {
            Log.d(TAG, "click(action) '${logLabel(node)}'")
            return true
        }
        Log.d(TAG, "click(tap) '${logLabel(node)}' @${node.bounds.centerX},${node.bounds.centerY}")
        return service.performClick(node.bounds.centerX.toFloat(), node.bounds.centerY.toFloat())
    }

    /**
     * ACTION_SET_TEXT, verified by re-reading the field (React Native / Flutter fields can
     * accept the action yet keep their own state empty), then focus + clipboard paste as a fallback.
     */
    suspend fun setText(screen: Screen, node: NodeSnapshot, text: String): Boolean {
        val live = screen.live(node) ?: return false
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        val accepted = try { live.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) } catch (e: Exception) { false }
        if (accepted) {
            delay(350)
            if (fieldHasText(node)) return true
            Log.d(TAG, "SET_TEXT accepted but field still empty; pasting instead")
        }
        // Fallback: focus the field, paste from the clipboard.
        try {
            live.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            service.performClick(node.bounds.centerX.toFloat(), node.bounds.centerY.toFloat())
            delay(400)
            val cm = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            val clip = ClipData.newPlainText("login", text)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                clip.description.extras = PersistableBundle().apply { putBoolean(ClipDescription.EXTRA_IS_SENSITIVE, true) }
            }
            cm.setPrimaryClip(clip)
            val focused = service.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: live
            val pasted = focused.performAction(AccessibilityNodeInfo.ACTION_PASTE)
            // Never leave a credential in the clipboard history.
            delay(300)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) cm.clearPrimaryClip() else cm.setPrimaryClip(ClipData.newPlainText("", ""))
            return pasted && fieldHasText(node)
        } catch (e: Exception) {
            Log.e(TAG, "setText fallback failed", e)
            return false
        }
    }

    /** Re-read the field at the same bounds: non-empty text (masked dots count) means the app took it. */
    private fun fieldHasText(node: NodeSnapshot): Boolean {
        val fresh = snapshot()
        val same = fresh.nodes.firstOrNull { it.bounds == node.bounds && it.isEditField }
            ?: fresh.nodes.firstOrNull { it.isEditField && it.isFocused }
            ?: return true // cannot verify; trust the action
        return !same.text.isNullOrEmpty()
    }

    fun pressBack() = service.pressBack()

    fun isKeyboardShown(): Boolean = try {
        service.windows?.any { it.type == AccessibilityWindowInfo.TYPE_INPUT_METHOD } == true
    } catch (e: Exception) { false }

    /**
     * Confirm typed text with the keyboard's Enter (API 30+ ACTION_IME_ENTER), for game-engine input
     * overlays. Falls back to Back, which at least closes the keyboard so the screen can be seen.
     */
    suspend fun commitInput(screen: Screen, node: NodeSnapshot) {
        val live = screen.live(node)
        val entered = Build.VERSION.SDK_INT >= Build.VERSION_CODES.R && live != null &&
            try { live.performAction(AccessibilityNodeInfo.AccessibilityAction.ACTION_IME_ENTER.id) } catch (e: Exception) { false }
        delay(500)
        if (isKeyboardShown()) pressBack()
        Log.d(TAG, "commitInput enter=$entered keyboard=${isKeyboardShown()}")
    }

    fun scrollDown() = service.scrollDown()

    /** Which foreground package a step is allowed to look at / tap in. Null = any (avoid). */
    fun interface Scope { fun allows(packageName: String?): Boolean }

    companion object {
        val PLAY_STORE = Scope { it == "com.android.vending" }
        val CHROME = Scope { it == "com.android.chrome" }
        /** AOSP, Google, Samsung, Xiaomi, OPPO … all name their installer "…packageinstaller…". */
        val PACKAGE_INSTALLER = Scope { it != null && it.contains("packageinstaller") }
        fun app(packageName: String) = Scope { it == packageName }
        val ANY = Scope { true }
    }

    /**
     * Poll [predicate] against fresh screens until it returns non-null or [timeoutMs] passes.
     * Screens from a package outside [scope] are never handed to the predicate, so a stray
     * system dialog cannot satisfy it (SPEC §8).
     */
    suspend fun <T> await(timeoutMs: Long, scope: Scope, predicate: (Screen) -> T?): T? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val pkg = currentPackage()
            if (scope.allows(pkg)) {
                val s = snapshot()
                if (scope.allows(s.packageName)) predicate(s)?.let { return it }
            }
            delay(POLL_MS)
        }
        return null
    }

    /** Cheap wait that never touches the accessibility tree (e.g. "package installed yet?"). */
    suspend fun awaitUntil(timeoutMs: Long, pollMs: Long = 1_000L, condition: () -> Boolean): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            if (condition()) return true
            delay(pollMs)
        }
        return condition()
    }

    /** Wait until a clickable node with one of [labels] shows inside [scope], then click it. */
    suspend fun clickFirst(labels: Set<String>, timeoutMs: Long, scope: Scope, contains: Boolean = false, scroll: Boolean = false): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        var scrolls = 0
        while (System.currentTimeMillis() < deadline) {
            if (scope.allows(currentPackage())) {
                val s = snapshot()
                if (scope.allows(s.packageName)) {
                    ButtonText.findClickable(s.nodes, labels, contains)?.let { return click(s, it) }
                    if (scroll && scrolls < 4) { scrollDown(); scrolls++; delay(700); continue }
                }
            }
            delay(POLL_MS)
        }
        return false
    }

    suspend fun awaitVisible(labels: Set<String>, timeoutMs: Long, scope: Scope, contains: Boolean = false): Boolean =
        await(timeoutMs, scope) { s -> if (ButtonText.anyVisible(s.nodes, labels, contains)) true else null } ?: false

    suspend fun awaitPackage(packageName: String, timeoutMs: Long): Boolean =
        awaitUntil(timeoutMs, POLL_MS) { currentPackage() == packageName }
}
