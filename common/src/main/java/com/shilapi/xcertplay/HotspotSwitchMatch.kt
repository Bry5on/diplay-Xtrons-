package com.shilapi.xcertplay

/**
 * Picks at most one hotspot switch. A parent Wi-Fi page with no unique checked match is left
 * untouched so the bounce can log the layout instead of guessing.
 */
internal object HotspotSwitchMatch {
    private val LABELS = listOf("wi-fi hotspot", "wifi hotspot", "portable hotspot", "hotspot")
    private val PREFERRED_IDS = setOf(
        "com.android.settings:id/switch_widget",
        "android:id/switch_widget",
        "com.android.settings:id/switchWidget",
    )

    data class Node(
        val viewId: String?,
        val text: String?,
        val contentDescription: String?,
        val className: String?,
        val checkable: Boolean,
        val checked: Boolean,
        val clickable: Boolean,
        val enabled: Boolean,
        val rowText: String,
    )

    fun uniqueChecked(nodes: List<Node>): Node? = unique(nodes, checked = true)

    fun uniqueUnchecked(nodes: List<Node>): Node? = unique(nodes, checked = false)

    fun dump(packageName: String?, className: String?, title: String?, nodes: List<Node>, limit: Int = 24): String {
        val shown = nodes.take(limit).joinToString(" | ") { node ->
            listOf(
                node.viewId ?: "-",
                node.className?.substringAfterLast('.') ?: "-",
                compact(node.text),
                compact(node.contentDescription),
                compact(node.rowText),
                "checkable=${node.checkable}",
                "checked=${node.checked}",
            ).joinToString(",")
        }
        val extra = if (nodes.size > limit) " | …${nodes.size - limit} more" else ""
        return "hotspot bounce: settings window package=${packageName ?: "none"} class=${className ?: "none"} title=${compact(title)} nodes=$shown$extra"
    }

    private fun unique(nodes: List<Node>, checked: Boolean): Node? {
        val matches = nodes.filter { it.checkable && it.enabled && it.checked == checked && hotspotRow(it) }
        val preferred = matches.filter { it.viewId in PREFERRED_IDS }
        val chosen = if (preferred.size == 1) preferred else matches
        return chosen.singleOrNull()
    }

    private fun hotspotRow(node: Node): Boolean {
        val haystack = normalize(listOfNotNull(node.text, node.contentDescription, node.rowText).joinToString(" "))
        return LABELS.any { label -> haystack.contains(label) }
    }

    private fun normalize(value: String): String =
        value.lowercase()
            .replace('\u2011', '-')
            .replace('\u2010', '-')
            .replace('\u2013', '-')
            .replace("wi‑fi", "wi-fi")

    private fun compact(value: String?): String =
        value?.replace('\n', ' ')?.trim()?.take(40)?.ifEmpty { "-" } ?: "-"
}
