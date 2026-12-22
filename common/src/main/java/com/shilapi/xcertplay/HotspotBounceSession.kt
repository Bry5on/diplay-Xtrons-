package com.shilapi.xcertplay

import android.os.SystemClock
import android.view.accessibility.AccessibilityNodeInfo
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicBoolean

/** One armed settings visit. Clicks only a single matching hotspot switch. */
internal class HotspotBounceSession(
    val settingsPackage: String,
) {
    val finished = AtomicBoolean(false)
    val succeeded = AtomicBoolean(false)
    val latch = CountDownLatch(1)
    var log: (String) -> Unit = {}
    var hotspotOn: () -> Boolean? = { null }
    private var phase = Phase.FIND_OFF
    private var firstSeenAt = 0L
    private var clickedOffAt = 0L
    private var clickedOnAt = 0L
    private var lastDump: String? = null
    private var sawSettings = false

    fun onWindow(root: AccessibilityNodeInfo) {
        if (finished.get()) return
        sawSettings = true
        val nodes = mutableListOf<Pair<HotspotSwitchMatch.Node, AccessibilityNodeInfo>>()
        collect(root, parentText = "", nodes)
        val snapshots = nodes.map { it.first }
        val title = screenTitle(root, snapshots)
        lastDump = HotspotSwitchMatch.dump(
            root.packageName?.toString(),
            root.className?.toString(),
            title,
            snapshots,
        )
        when (phase) {
            Phase.FIND_OFF -> {
                val match = HotspotSwitchMatch.uniqueChecked(title, snapshots)
                if (match == null) {
                    // Give the settings window a moment to finish drawing before deciding.
                    if (firstSeenAt == 0L) firstSeenAt = SystemClock.uptimeMillis()
                    if (SystemClock.uptimeMillis() - firstSeenAt < 1_500L) return
                    log(lastDump ?: "hotspot bounce: settings window had no nodes")
                    log("hotspot bounce: hotspot screen or unique master switch missing; clicked nothing")
                    finish(false)
                    return
                }
                val target = nodes.first { it.first == match }.second
                if (!click(target)) {
                    log("hotspot bounce: hotspot switch click OFF failed")
                    finish(false)
                    return
                }
                log("hotspot bounce: clicked hotspot switch OFF")
                phase = Phase.WAIT_OFF
                clickedOffAt = SystemClock.uptimeMillis()
            }
            Phase.WAIT_OFF -> {
                if (hotspotOn() == false) {
                    phase = Phase.FIND_ON
                } else if (SystemClock.uptimeMillis() - clickedOffAt > 4_000L) {
                    log("hotspot bounce: hotspot stayed on after the OFF click")
                    finish(false)
                }
            }
            Phase.FIND_ON -> {
                if (hotspotOn() == true) {
                    finish(true)
                    return
                }
                val match = HotspotSwitchMatch.uniqueUnchecked(title, snapshots) ?: return
                val target = nodes.first { it.first == match }.second
                if (!click(target)) {
                    log("hotspot bounce: hotspot switch click ON failed")
                    finish(false)
                    return
                }
                log("hotspot bounce: clicked hotspot switch ON")
                phase = Phase.WAIT_ON
                clickedOnAt = SystemClock.uptimeMillis()
            }
            Phase.WAIT_ON -> {
                if (hotspotOn() == true) {
                    log("hotspot bounce: hotspot reported on after the ON click")
                    finish(true)
                } else if (SystemClock.uptimeMillis() - clickedOnAt > 4_000L) {
                    log("hotspot bounce: hotspot did not turn back on")
                    finish(false)
                }
            }
        }
    }

    fun dumpIfNeeded(log: (String) -> Unit) {
        if (succeeded.get()) return
        if (!sawSettings) log("hotspot bounce: settings window never appeared")
        lastDump?.let(log)
    }

    private fun screenTitle(root: AccessibilityNodeInfo, nodes: List<HotspotSwitchMatch.Node>): String? {
        val rootTitle = root.text?.toString() ?: root.contentDescription?.toString()
        if (!rootTitle.isNullOrBlank()) return rootTitle
        return nodes.mapNotNull { it.text ?: it.contentDescription }
            .firstOrNull { text ->
                val normalized = text.lowercase().replace('\u2011', '-')
                normalized.contains("wi-fi hotspot") || normalized.contains("wifi hotspot") ||
                    normalized.contains("portable hotspot")
            }
    }

    private fun finish(ok: Boolean) {
        succeeded.set(ok)
        finished.set(true)
        latch.countDown()
    }

    private fun click(node: AccessibilityNodeInfo): Boolean {
        if (node.isEnabled && node.performAction(AccessibilityNodeInfo.ACTION_CLICK)) return true
        val parent = node.parent ?: return false
        return try {
            parent.isEnabled && parent.performAction(AccessibilityNodeInfo.ACTION_CLICK)
        } finally {
            @Suppress("DEPRECATION")
            parent.recycle()
        }
    }

    private fun collect(
        node: AccessibilityNodeInfo,
        parentText: String,
        out: MutableList<Pair<HotspotSwitchMatch.Node, AccessibilityNodeInfo>>,
        depth: Int = 0,
    ) {
        if (depth > 32 || out.size >= 80) return
        val text = node.text?.toString()
        val description = node.contentDescription?.toString()
        val row = listOf(parentText, text, description).filter { !it.isNullOrBlank() }.joinToString(" ")
        out += HotspotSwitchMatch.Node(
            viewId = node.viewIdResourceName,
            text = text,
            contentDescription = description,
            className = node.className?.toString(),
            checkable = node.isCheckable,
            checked = node.isChecked,
            clickable = node.isClickable,
            enabled = node.isEnabled,
            rowText = row,
        ) to node
        for (i in 0 until node.childCount) {
            val child = runCatching { node.getChild(i) }.getOrNull() ?: continue
            collect(child, row, out, depth + 1)
        }
    }

    private enum class Phase { FIND_OFF, WAIT_OFF, FIND_ON, WAIT_ON }
}
