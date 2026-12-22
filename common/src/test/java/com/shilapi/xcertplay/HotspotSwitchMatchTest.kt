package com.shilapi.xcertplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HotspotSwitchMatchTest {
    private fun node(
        text: String,
        checked: Boolean,
        viewId: String? = null,
        checkable: Boolean = true,
    ) = HotspotSwitchMatch.Node(
        viewId = viewId,
        text = text,
        contentDescription = null,
        className = "android.widget.Switch",
        checkable = checkable,
        checked = checked,
        clickable = true,
        enabled = true,
        rowText = text,
    )

    @Test fun oneCheckedHotspotSwitchIsAccepted() {
        val match = HotspotSwitchMatch.uniqueChecked(listOf(
            node("Wi-Fi", checked = true),
            node("Wi‑Fi hotspot", checked = true, viewId = "com.android.settings:id/switch_widget"),
        ))
        assertEquals("Wi‑Fi hotspot", match?.text)
    }

    @Test fun twoCheckedHotspotSwitchesAreRejected() {
        assertNull(HotspotSwitchMatch.uniqueChecked(listOf(
            node("Portable hotspot", checked = true),
            node("Hotspot", checked = true),
        )))
    }

    @Test fun aParentWifiPageWithNoHotspotSwitchIsRejected() {
        assertNull(HotspotSwitchMatch.uniqueChecked(listOf(
            node("Wi-Fi", checked = true),
            node("Network & internet", checked = false, checkable = false),
        )))
    }

    @Test fun dumpStaysBoundedAndNamesTheWindow() {
        val nodes = (1..30).map { node("row $it", checked = false, checkable = false) }
        val dump = HotspotSwitchMatch.dump("com.android.settings", "com.android.settings.Settings", "Network", nodes)
        assertTrue(dump.contains("package=com.android.settings"))
        assertTrue(dump.contains("class=com.android.settings.Settings"))
        assertTrue(dump.contains("title=Network"))
        assertTrue(dump.contains("more"))
        assertTrue(dump.length < 2_500)
    }
}
