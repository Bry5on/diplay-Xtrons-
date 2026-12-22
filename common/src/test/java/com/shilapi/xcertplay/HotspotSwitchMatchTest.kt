package com.shilapi.xcertplay

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HotspotSwitchMatchTest {
    private fun node(
        text: String,
        checked: Boolean,
        viewId: String? = null,
        checkable: Boolean = true,
        className: String = "android.widget.Switch",
    ) = HotspotSwitchMatch.Node(
        viewId = viewId,
        text = text,
        contentDescription = null,
        className = className,
        checkable = checkable,
        checked = checked,
        clickable = true,
        enabled = true,
        rowText = text,
    )

    private fun aospHotspotScreen(checked: Boolean) = listOf(
        node("Wi-Fi hotspot", checked = false, checkable = false, className = "android.widget.TextView"),
        node(if (checked) "On" else "Off", checked = checked, checkable = false, className = "android.widget.TextView"),
        node(
            "",
            checked = checked,
            viewId = "com.android.settings:id/switch_widget",
        ),
        node("Hotspot name", checked = false, checkable = false, className = "android.widget.TextView"),
        node("AndroidAP_7854", checked = false, checkable = false, className = "android.widget.TextView"),
        node("Security", checked = false, checkable = false, className = "android.widget.TextView"),
        node("WPA2-Personal", checked = false, checkable = false, className = "android.widget.TextView"),
        node("Advanced", checked = false, checkable = false, className = "android.widget.TextView"),
    )

    @Test fun aospSwitchBarIsMatchedFromTheScreenTitleAlone() {
        val screen = aospHotspotScreen(checked = true)
        assertTrue(HotspotSwitchMatch.hotspotScreen("Wi-Fi hotspot", screen))
        val match = HotspotSwitchMatch.uniqueChecked("Wi-Fi hotspot", screen)
        assertEquals("com.android.settings:id/switch_widget", match?.viewId)
        assertEquals("", match?.text)
    }

    @Test fun theSameScreenFindsTheUncheckedMasterSwitch() {
        val match = HotspotSwitchMatch.uniqueUnchecked("Wi-Fi hotspot", aospHotspotScreen(checked = false))
        assertEquals("com.android.settings:id/switch_widget", match?.viewId)
        assertFalse(match!!.checked)
    }

    @Test fun aParentWifiPageIsNotAHotspotScreen() {
        val nodes = listOf(
            node("Wi-Fi", checked = true),
            node("Network & internet", checked = false, checkable = false, className = "android.widget.TextView"),
        )
        assertFalse(HotspotSwitchMatch.hotspotScreen("Network & internet", nodes))
        assertNull(HotspotSwitchMatch.uniqueChecked("Network & internet", nodes))
    }

    @Test fun twoMasterSwitchesAreRejected() {
        val nodes = aospHotspotScreen(checked = true) + node(
            "",
            checked = true,
            viewId = "android:id/switch_widget",
        )
        assertNull(HotspotSwitchMatch.uniqueChecked("Wi-Fi hotspot", nodes))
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
