package com.shilapi.xcertplay.network

import com.shilapi.xcertplay.adb.LocalAdb

/**
 * The Local ADB half of the one-shot hotspot bounce. Bring-up never asks for ADB approval, and a
 * restart is attempted only after the hotspot is actually off.
 */
internal object HotspotAdbBounce {
    fun stopIfReady(
        access: LocalAdb.Access,
        stop: () -> String?,
        waitUntilOff: () -> Boolean,
        log: (String) -> Unit,
    ): Boolean {
        log("hotspot bounce: ADB access=$access")
        if (access != LocalAdb.Access.READY) return false
        val output = stop()
        val reply = CarHotspotStartMain.parseStop(output)
        val shown = reply
            ?: output?.lineSequence()?.map(String::trim)?.firstOrNull { it.isNotEmpty() }?.take(80)
            ?: "none"
        log("hotspot bounce: ADB stop reply=$shown")
        return waitUntilOff()
    }

    fun restartIfOff(
        off: Boolean,
        access: LocalAdb.Access,
        start: () -> Boolean,
        log: (String) -> Unit,
    ): Boolean {
        if (!off) {
            log("hotspot bounce: hotspot remained on; not starting")
            return false
        }
        log("hotspot bounce: ADB access=$access")
        if (access != LocalAdb.Access.READY) return false
        val started = start()
        log("hotspot bounce: ADB restart result=$started")
        return started
    }
}
