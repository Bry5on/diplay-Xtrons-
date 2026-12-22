package com.shilapi.xcertplay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class HotspotBounceTimeoutTest {
    @Test fun anArmedBounceThatNeverFindsAWindowTimesOutAndDisarms() {
        UsbAutoConfirmService.armHotspotBounce("com.android.settings")
        val logs = mutableListOf<String>()
        val started = System.nanoTime()
        val recovered = UsbAutoConfirmService.awaitHotspotBounce(
            deadline = started + 400_000_000L,
            cancelled = { false },
            hotspotOn = { true },
            log = { logs += it },
        )
        UsbAutoConfirmService.disarmHotspotBounce()
        assertFalse(recovered)
        assertTrue(logs.any { it.contains("accessibility timed out") })
        assertTrue(logs.any { it.contains("settings window never appeared") })
        assertFalse(UsbAutoConfirmService.bounceArmed())
        assertTrue(System.nanoTime() - started < 3_000_000_000L)
    }
}
