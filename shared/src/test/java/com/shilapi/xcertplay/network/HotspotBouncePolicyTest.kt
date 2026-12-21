package com.shilapi.xcertplay.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress

class HotspotBouncePolicyTest {
    private val address = InetAddress.getByName("192.168.43.1")

    private fun snapshot(up: Boolean, tethered: Set<String>? = setOf("wlan0")) = HotspotNetworkSnapshot(
        interfaces = listOf(HotspotInterfaceSnapshot("wlan0", 23, up, if (up) listOf(address) else emptyList(), true)),
        apInterfaces = tethered,
        wifiUpstreams = emptySet(),
        defaultInterface = null,
    )

    @Test fun wedgedOnlyWhenHotspotIsOnAndWlan0IsDown() {
        assertTrue(HotspotBouncePolicy.wedged(snapshot(up = false), hotspotOn = true))
        assertFalse(HotspotBouncePolicy.wedged(snapshot(up = true), hotspotOn = true))
        assertFalse(HotspotBouncePolicy.wedged(snapshot(up = false), hotspotOn = false))
        assertFalse(HotspotBouncePolicy.wedged(snapshot(up = false, tethered = emptySet()), hotspotOn = true))
    }

    @Test fun bounceOnceAndNeverDuringCarPlay() {
        assertTrue(HotspotBouncePolicy.shouldBounce(wedged = true, alreadyBounced = false, carPlayConnected = false))
        assertFalse(HotspotBouncePolicy.shouldBounce(wedged = true, alreadyBounced = true, carPlayConnected = false))
        assertFalse(HotspotBouncePolicy.shouldBounce(wedged = true, alreadyBounced = false, carPlayConnected = true))
        assertFalse(HotspotBouncePolicy.shouldBounce(wedged = false, alreadyBounced = false, carPlayConnected = false))
    }
}
