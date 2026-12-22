package com.shilapi.xcertplay.network

/**
 * One UI recovery for a wedged hotspot. [ManualHotspotManager] calls this only after the silent
 * stop fails, and only inside the existing one-shot bounce gate.
 */
fun interface HotspotAccessibilityBounce {
    fun recover(
        timeoutMillis: Long,
        cancelled: () -> Boolean,
        log: (String) -> Unit,
    ): Boolean
}
