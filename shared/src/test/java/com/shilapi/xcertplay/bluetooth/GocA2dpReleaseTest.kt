package com.shilapi.xcertplay.bluetooth

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GocA2dpReleaseTest {
    private var now = 0L
    private val release = GocA2dpRelease { now }
    private val millis = 1_000_000L

    @Test fun probeStartsWithoutAPriorHandsFreeToken() {
        assertNull(release.advance(ready = false))
        val step = release.advance(ready = true)!!
        assertEquals(GocHandsfree.QUERY_A2DP, step.command)
        assertEquals("a2dp-query", step.kind)
        assertTrue(step.logs.isEmpty())
        assertFalse(GocA2dpRelease.wanted(keepAudio = true, wireless = true, xtrons = false))
        assertFalse(GocA2dpRelease.wanted(keepAudio = true, wireless = false, xtrons = true))
        assertFalse(GocA2dpRelease.wanted(keepAudio = false, wireless = true, xtrons = true))
        assertTrue(GocA2dpRelease.wanted(keepAudio = true, wireless = true, xtrons = true))
        assertFalse(GocHandsfree.QUERY_A2DP.contains("CZ"))
        assertFalse(GocHandsfree.DISCONNECT_A2DP.contains("CZ"))
    }

    @Test fun mu1SkipsTheDisconnect() {
        release.advance(ready = true)
        release.note("MG1 is not required\r\nMU1\r\n")
        val step = release.advance(ready = true)!!
        assertNull(step.command)
        assertTrue(step.logs.any { it == "Bluetooth module serial: a2dp-query reply=MU1" })
        assertTrue(step.logs.any { it.contains("token=MU1") })
        assertTrue(step.logs.any { it == "Bluetooth module serial: a2dp-disconnect skipped reason=MU1" })
        assertNull(release.advance(ready = true))
    }

    @Test fun mu2ThenDisconnectThenVerifyAfter500ms() {
        assertFollowUp("MU2", later = "MU1")
    }

    @Test fun mu3AndLaterConnectedStatesAlsoDisconnect() {
        assertFollowUp("MU3", later = "MU2")
        val again = GocA2dpRelease { now }
        now = 0L
        again.advance(ready = true)
        again.note("MU5")
        assertEquals(GocHandsfree.DISCONNECT_A2DP, again.advance(ready = true)!!.command)
    }

    @Test fun anUnconfirmedQueryDoesNotSendTheDisconnect() {
        release.advance(ready = true)
        now = 1_999L * millis
        assertNull(release.advance(ready = true))
        now = 2_000L * millis
        val step = release.advance(ready = true)!!
        assertNull(step.command)
        assertEquals(listOf("Bluetooth module serial: a2dp-query reply=unconfirmed"), step.logs)
    }

    @Test fun missingMyStillGetsTheFollowUpQuery() {
        release.advance(ready = true)
        release.note("MU2")
        release.advance(ready = true)
        now = 500L * millis
        val verify = release.advance(ready = true)!!
        assertEquals("a2dp-verify", verify.kind)
        assertTrue(verify.logs.single().contains("reply=unconfirmed"))
        release.note("MU3")
        val done = release.advance(ready = true)!!
        assertTrue(done.logs.single().contains("a2dp-verify reply=MU3"))
    }

    private fun assertFollowUp(first: String, later: String) {
        now = 0L
        val fresh = GocA2dpRelease { now }
        fresh.advance(ready = true)
        fresh.note(first)
        val disconnect = fresh.advance(ready = true)!!
        assertEquals(GocHandsfree.DISCONNECT_A2DP, disconnect.command)
        assertTrue(disconnect.logs.any { it.contains("reply=$first") })
        now = 499L * millis
        assertNull(fresh.advance(ready = true))
        fresh.note("MY")
        now = 500L * millis
        val verify = fresh.advance(ready = true)!!
        assertEquals(GocHandsfree.QUERY_A2DP, verify.command)
        assertEquals("a2dp-verify", verify.kind)
        assertTrue(verify.logs.single().contains("a2dp-disconnect reply=MY"))
        fresh.note(later)
        val done = fresh.advance(ready = true)!!
        assertNull(done.command)
        assertTrue(done.logs.single().contains("a2dp-verify reply=$later"))
    }
}
