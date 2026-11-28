package com.appautomation.service.daily

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.graphics.Rect
import android.os.Bundle
import android.util.Log
import android.view.accessibility.AccessibilityNodeInfo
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

    companion object {
        private const val TAG = "ScreenActions"
        private const val MAX_DEPTH = 60
        private const val MAX_NODES = 800
        const val POLL_MS = 300L
    }

    /** One read of the screen: snapshots plus the live nodes they came from (for actions). */
    class Screen(val packageName: String?, val nodes: List<NodeSnapshot>, private val raw: Map<Int, AccessibilityNodeInfo>) {
        fun live(node: NodeSnapshot): AccessibilityNodeInfo? = raw[node.id]
    }

    fun currentPackage(): String? = try {
        service.rootInActiveWindow?.packageName?.toString()
    } catch (e: Exception) { null }

    /** Walk every interactive window (dialogs included), active window first. */
    fun snapshot(): Screen {
        val roots = mutableListOf<AccessibilityNodeInfo>()
        try {
            service.rootInActiveWindow?.let { roots.add(it) }
            service.windows?.forEach { w -> w.root?.let { r -> if (roots.none { it == r }) roots.add(r) } }
        } catch (e: Exception) {
            Log.w(TAG, "windows unavailable", e)
        }
        val nodes = ArrayList<NodeSnapshot>()
        val raw = HashMap<Int, AccessibilityNodeInfo>()
        var nextId = 0
        fun walk(n: AccessibilityNodeInfo, parent: Int?, depth: Int) {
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
                    bounds = Bounds(r.left, r.top, r.right, r.bottom)
                )
            )
            raw[id] = n
            for (i in 0 until n.childCount) {
                val c = try { n.getChild(i) } catch (e: Exception) { null } ?: continue
                walk(c, id, depth + 1)
            }
        }
        roots.forEach { walk(it, null, 0) }
        return Screen(currentPackage(), nodes, raw)
    }

    /** Semantic click, falling back to a tap at the node's centre (web content, Compose). */
    fun click(screen: Screen, node: NodeSnapshot): Boolean {
        if (ButtonText.isForbidden(node)) {
            Log.w(TAG, "Refusing to click forbidden label '${node.label}'")
            return false
        }
        val live = screen.live(node)
        if (live != null && live.isClickable && try { live.performAction(AccessibilityNodeInfo.ACTION_CLICK) } catch (e: Exception) { false }) {
            Log.d(TAG, "click(action) '${node.label}'")
            return true
        }
        Log.d(TAG, "click(tap) '${node.label}' @${node.bounds.centerX},${node.bounds.centerY}")
        return service.performClick(node.bounds.centerX.toFloat(), node.bounds.centerY.toFloat())
    }

    /** ACTION_SET_TEXT, then focus + clipboard paste as a fallback. */
    suspend fun setText(screen: Screen, node: NodeSnapshot, text: String): Boolean {
        val live = screen.live(node) ?: return false
        val args = Bundle().apply { putCharSequence(AccessibilityNodeInfo.ACTION_ARGUMENT_SET_TEXT_CHARSEQUENCE, text) }
        if (try { live.performAction(AccessibilityNodeInfo.ACTION_SET_TEXT, args) } catch (e: Exception) { false }) return true
        // Fallback: focus the field, paste from the clipboard.
        try {
            live.performAction(AccessibilityNodeInfo.ACTION_FOCUS)
            service.performClick(node.bounds.centerX.toFloat(), node.bounds.centerY.toFloat())
            delay(400)
            val cm = service.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
            cm.setPrimaryClip(ClipData.newPlainText("login", text))
            val focused = service.rootInActiveWindow?.findFocus(AccessibilityNodeInfo.FOCUS_INPUT) ?: live
            return focused.performAction(AccessibilityNodeInfo.ACTION_PASTE)
        } catch (e: Exception) {
            Log.e(TAG, "setText fallback failed", e)
            return false
        }
    }

    fun pressBack() = service.pressBack()

    fun scrollDown() = service.scrollDown()

    /** Poll [predicate] against fresh screens until it returns non-null or [timeoutMs] passes. */
    suspend fun <T> await(timeoutMs: Long, predicate: (Screen) -> T?): T? {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (System.currentTimeMillis() < deadline) {
            val s = snapshot()
            predicate(s)?.let { return it }
            delay(POLL_MS)
        }
        return null
    }

    /** Wait until a clickable node with one of [labels] shows, then click it. */
    suspend fun clickFirst(labels: Set<String>, timeoutMs: Long, contains: Boolean = false, scroll: Boolean = false): Boolean {
        val deadline = System.currentTimeMillis() + timeoutMs
        var scrolls = 0
        while (System.currentTimeMillis() < deadline) {
            val s = snapshot()
            ButtonText.findClickable(s.nodes, labels, contains)?.let { return click(s, it) }
            if (scroll && scrolls < 4) { scrollDown(); scrolls++; delay(700) } else delay(POLL_MS)
        }
        return false
    }

    suspend fun awaitVisible(labels: Set<String>, timeoutMs: Long, contains: Boolean = false): Boolean =
        await(timeoutMs) { s -> if (ButtonText.anyVisible(s.nodes, labels, contains)) true else null } ?: false

    suspend fun awaitPackage(packageName: String, timeoutMs: Long): Boolean =
        await(timeoutMs) { s -> if (s.packageName == packageName) true else null } ?: false
}
