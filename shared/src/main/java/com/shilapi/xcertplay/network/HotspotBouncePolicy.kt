package com.shilapi.xcertplay.network

/**
 * One recovery for a MANUAL hotspot that Android reports on while wlan0 stays down.
 * A bounce is only for bring-up. A live CarPlay session is left alone.
 */
internal object HotspotBouncePolicy {
    fun wedged(snapshot: HotspotNetworkSnapshot, hotspotOn: Boolean?): Boolean {
        if (hotspotOn != true) return false
        if (snapshot.apInterfaces?.contains("wlan0") != true) return false
        val wlan = snapshot.interfaces.firstOrNull { it.name == "wlan0" } ?: return false
        return !wlan.up
    }

    fun shouldBounce(wedged: Boolean, alreadyBounced: Boolean, carPlayConnected: Boolean): Boolean =
        wedged && !alreadyBounced && !carPlayConnected
}
