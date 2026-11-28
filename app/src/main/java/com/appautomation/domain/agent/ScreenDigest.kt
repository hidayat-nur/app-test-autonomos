package com.appautomation.domain.agent

import com.appautomation.domain.daily.NodeSnapshot

/**
 * The screen as the model sees it: one short line per visible node that is clickable, editable
 * or carries a label. Password contents are masked. [hash] detects a screen that did not change.
 */
class ScreenDigest private constructor(val entries: List<Entry>) {

    /** A node worth mentioning to the model; [label] may come from a label-only child that was folded in. */
    data class Entry(val node: NodeSnapshot, val label: String) {
        val id: Int get() = node.id
        val clickable: Boolean get() = node.isClickable
        val editable: Boolean get() = node.isEditField
        val password: Boolean get() = node.isPassword
        val className: String get() = node.className?.substringAfterLast('.')?.ifEmpty { "View" } ?: "View"

        fun line(): String = buildString {
            append('[').append(id).append("] ").append(className)
            if (label.isNotEmpty()) append(" \"").append(label).append('"')
            if (clickable) append(" click")
            if (editable) append(" edit")
            if (password) append(" password")
            append(" @").append(node.bounds.centerX).append(',').append(node.bounds.centerY)
        }
    }

    val lines: List<String> = entries.map { it.line() }
    val hash: Int = lines.joinToString("\n").hashCode()
    val interactive: List<Entry> get() = entries.filter { it.clickable || it.editable }
    val hasVisiblePassword: Boolean get() = entries.any { it.editable && it.password }

    fun find(id: Int): Entry? = entries.firstOrNull { it.id == id }

    /** Same label, bounds and role on this (fresh) screen: node ids are positional, so they are not compared. */
    fun stillShows(target: Entry): Boolean = entries.any {
        it.label == target.label && it.node.bounds == target.node.bounds && it.clickable == target.clickable && it.editable == target.editable
    }

    companion object {
        const val MAX_LINES = 60
        private const val MAX_LABEL = 40
        private const val FOLD_HOPS = 2

        /** Value shown instead of anything typed into a field (review fase 2 #1). */
        const val FILLED = "(filled)"

        /** [inScope]: only nodes from these windows are shown (other apps, notifications never). */
        fun of(nodes: List<NodeSnapshot>, inScope: (String?) -> Boolean = { true }): ScreenDigest {
            val visible = nodes.filter { it.isVisible && inScope(it.packageName) }
            val byId = visible.associateBy { it.id }
            val folded = HashSet<Int>()
            val labelFor = HashMap<Int, String>()

            // "Daftar" TextView inside an unlabelled clickable ViewGroup → the ViewGroup is the button.
            for (n in visible) {
                if (n.isClickable || n.isEditField) continue
                val text = rawLabel(n)
                if (text.isEmpty()) continue
                val owner = clickableAncestor(n, byId) ?: continue
                val ownerLabel = labelFor[owner.id] ?: rawLabel(owner)
                if (ownerLabel.isEmpty()) { labelFor[owner.id] = text; folded.add(n.id) }
                else if (ownerLabel == text) folded.add(n.id)
            }

            val entries = ArrayList<Entry>()
            for (n in visible) {
                if (n.id in folded) continue
                val label = labelFor[n.id] ?: rawLabel(n)
                if (!n.isClickable && !n.isEditField && label.isEmpty()) continue
                entries.add(Entry(n, label))
                if (entries.size >= MAX_LINES) break
            }
            return ScreenDigest(entries)
        }

        /**
         * Trimmed text, else description. A field's own text is never sent: only its hint while empty,
         * else [FILLED] — covers typed emails/phones and passwords revealed by a "show" toggle.
         */
        private fun rawLabel(n: NodeSnapshot): String {
            val text = n.text?.trim().orEmpty()
            val label = when {
                n.isEditField && text.isNotEmpty() && !n.isShowingHint -> FILLED
                text.isNotEmpty() -> text
                else -> n.desc?.trim().orEmpty()
            }
            return label.replace(Regex("\\s+"), " ").take(MAX_LABEL)
        }

        private fun clickableAncestor(n: NodeSnapshot, byId: Map<Int, NodeSnapshot>): NodeSnapshot? {
            var cur = n.parentId?.let { byId[it] }
            var hops = 1
            while (cur != null && hops <= FOLD_HOPS) {
                if (cur.isClickable) return cur
                cur = cur.parentId?.let { byId[it] }
                hops++
            }
            return null
        }
    }
}
