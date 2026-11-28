package com.appautomation.domain.daily

/**
 * Android-free copy of an accessibility node, so matching/heuristics can be unit-tested.
 * Built by the accessibility service from `AccessibilityNodeInfo` (one list per screen).
 */
data class NodeSnapshot(
    val id: Int,
    val parentId: Int?,
    val text: String? = null,
    val desc: String? = null,
    val className: String? = null,
    val viewId: String? = null,
    val isClickable: Boolean = false,
    val isEnabled: Boolean = true,
    val isVisible: Boolean = true,
    val isEditable: Boolean = false,
    val isPassword: Boolean = false,
    val isFocused: Boolean = false,
    val bounds: Bounds = Bounds.EMPTY,
    /** Field shows its hint (empty), so [text] is the hint, not a typed value. */
    val isShowingHint: Boolean = false,
    /** Package of the window this node belongs to (null in old tests = unknown). */
    val packageName: String? = null
) {
    /** Lower-cased, trimmed, whitespace-collapsed label (text first, then description). */
    val label: String get() = normalize(text).ifEmpty { normalize(desc) }

    val isEditField: Boolean get() = isEditable || (className?.contains("EditText") == true)

    companion object {
        fun normalize(s: String?): String = s?.trim()?.lowercase()?.replace(Regex("\\s+"), " ") ?: ""
    }
}

data class Bounds(val left: Int, val top: Int, val right: Int, val bottom: Int) {
    val centerX: Int get() = (left + right) / 2
    val centerY: Int get() = (top + bottom) / 2
    val width: Int get() = right - left
    val height: Int get() = bottom - top

    companion object { val EMPTY = Bounds(0, 0, 0, 0) }
}

/** Walk up [parentId] links to the first clickable node (including [node] itself). */
fun List<NodeSnapshot>.clickableAncestorOrSelf(node: NodeSnapshot, maxHops: Int = 12, allowDisabled: Boolean = false): NodeSnapshot? {
    val byId = associateBy { it.id }
    var cur: NodeSnapshot? = node
    var hops = 0
    while (cur != null && hops <= maxHops) {
        if (cur.isClickable && (cur.isEnabled || allowDisabled)) return cur
        cur = cur.parentId?.let { byId[it] }
        hops++
    }
    return null
}
