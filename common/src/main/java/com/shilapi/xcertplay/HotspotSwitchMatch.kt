package com.shilapi.xcertplay

/**
 * Picks the AOSP Wi-Fi hotspot master switch. The SwitchBar itself is often labeled only
 * On or Off; the screen title carries "Wi-Fi hotspot". A parent menu, or more than one
 * master switch, is left untouched.
 */
internal object HotspotSwitchMatch {
    private val SCREEN_TITLES = listOf("wi-fi hotspot", "wifi hotspot", "portable hotspot")
    private val SWITCH_WIDGET_IDS = setOf(
        "com.android.settings:id/switch_widget",
        "android:id/switch_widget",
        "com.android.settings:id/switchWidget",
    )
    private val SWITCH_BAR_IDS = setOf(
        "com.android.settings:id/switch_bar",
        "android:id/switch_bar",
    )
    private val ON_OFF = setOf("on", "off")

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

    fun hotspotScreen(title: String?, nodes: List<Node>): Boolean {
        val haystack = normalize(
            listOfNotNull(title).plus(nodes.flatMap { listOfNotNull(it.text, it.contentDescription, it.rowText) })
                .joinToString(" "),
        )
        return SCREEN_TITLES.any { haystack.contains(it) }
    }

    fun uniqueChecked(title: String?, nodes: List<Node>): Node? = uniqueMaster(title, nodes, checked = true)

    fun uniqueUnchecked(title: String?, nodes: List<Node>): Node? = uniqueMaster(title, nodes, checked = false)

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

    private fun uniqueMaster(title: String?, nodes: List<Node>, checked: Boolean): Node? {
        if (!hotspotScreen(title, nodes)) return null
        val widgets = nodes.filter { it.viewId in SWITCH_WIDGET_IDS && it.enabled && it.checked == checked }
        if (widgets.size == 1) return widgets.single()
        if (widgets.size > 1) return null
        val bars = nodes.filter { it.viewId in SWITCH_BAR_IDS && it.enabled && switchState(it) == checked }
        if (bars.size == 1) return bars.single()
        if (bars.size > 1) return null
        val switches = nodes.filter { masterSwitch(it) && it.enabled && it.checked == checked }
        return switches.singleOrNull()
    }

    private fun masterSwitch(node: Node): Boolean {
        if (!node.checkable) return false
        val kind = node.className?.substringAfterLast('.').orEmpty()
        if (kind != "Switch" && kind != "SwitchBar" && kind != "ToggleSwitch") return false
        val label = normalize(listOfNotNull(node.text, node.contentDescription, node.rowText).joinToString(" "))
        return ON_OFF.any { label.split(' ').contains(it) } || SCREEN_TITLES.any { label.contains(it) }
    }

    private fun switchState(node: Node): Boolean? {
        if (node.checkable) return node.checked
        val label = normalize(listOfNotNull(node.text, node.contentDescription, node.rowText).joinToString(" "))
        return when {
            label.split(' ').contains("off") -> false
            label.split(' ').contains("on") -> true
            else -> null
        }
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
