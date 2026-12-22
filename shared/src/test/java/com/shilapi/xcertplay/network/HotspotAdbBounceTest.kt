package com.shilapi.xcertplay.network

import com.shilapi.xcertplay.adb.LocalAdb
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class HotspotAdbBounceTest {
    @Test fun stopCommandIsTheStartHelperWithAStopArgument() {
        val start = CarHotspotStartMain.command("/data/app/diplay/base.apk")
        val stop = CarHotspotStartMain.stopCommand("/data/app/diplay/base.apk")
        assertEquals("$start stop", stop)
        assertTrue(stop.contains("app_process /system/bin ${CarHotspotStartMain::class.java.name} stop"))
    }

    @Test fun stopReplyIgnoresLinkerNoiseAndRequiresTheStopHeader() {
        assertEquals("ok", CarHotspotStartMain.parseStop("WARNING: linker\n${CarHotspotStartMain.STOP_HEADER}|ok"))
        assertEquals("error SecurityException: denied",
            CarHotspotStartMain.parseStop("${CarHotspotStartMain.STOP_HEADER}|error SecurityException: denied"))
        assertEquals(null, CarHotspotStartMain.parseStop("${CarHotspotStartMain.HEADER}|result 0"))
        assertEquals(null, CarHotspotStartMain.parseStop(null))
        assertTrue(CarHotspotStartMain.stopAccepted("ok"))
        assertFalse(CarHotspotStartMain.stopAccepted("requested"))
        assertFalse(CarHotspotStartMain.stopAccepted(null))
    }

    @Test fun unreadiedAdbDoesNotStopOrStart() {
        val logs = mutableListOf<String>()
        var stopped = false
        var started = false
        assertFalse(HotspotAdbBounce.stopIfReady(
            access = LocalAdb.Access.NOT_APPROVED,
            stop = { stopped = true; "${CarHotspotStartMain.STOP_HEADER}|ok" },
            waitUntilOff = { true },
            log = { logs += it },
        ))
        assertFalse(stopped)
        assertEquals(listOf("hotspot bounce: ADB access=NOT_APPROVED"), logs)

        logs.clear()
        assertFalse(HotspotAdbBounce.restartIfOff(
            off = true,
            access = LocalAdb.Access.UNREACHABLE,
            start = { started = true; true },
            log = { logs += it },
        ))
        assertFalse(started)
        assertEquals(listOf("hotspot bounce: ADB access=UNREACHABLE"), logs)
    }

    @Test fun aHotspotThatStaysOnIsNotStarted() {
        val logs = mutableListOf<String>()
        var started = false
        assertFalse(HotspotAdbBounce.stopIfReady(
            access = LocalAdb.Access.READY,
            stop = { "${CarHotspotStartMain.STOP_HEADER}|ok" },
            waitUntilOff = { false },
            log = { logs += it },
        ))
        assertFalse(HotspotAdbBounce.restartIfOff(
            off = false,
            access = LocalAdb.Access.READY,
            start = { started = true; true },
            log = { logs += it },
        ))
        assertFalse(started)
        assertEquals(listOf(
            "hotspot bounce: ADB access=READY",
            "hotspot bounce: ADB stop reply=ok",
            "hotspot bounce: hotspot remained on; not starting",
        ), logs)
    }

    @Test fun onceOffTheAdbFallbackRestartsTethering() {
        val logs = mutableListOf<String>()
        assertTrue(HotspotAdbBounce.stopIfReady(
            access = LocalAdb.Access.READY,
            stop = { "noise\n${CarHotspotStartMain.STOP_HEADER}|ok" },
            waitUntilOff = { true },
            log = { logs += it },
        ))
        assertTrue(HotspotAdbBounce.restartIfOff(
            off = true,
            access = LocalAdb.Access.READY,
            start = { true },
            log = { logs += it },
        ))
        assertEquals(listOf(
            "hotspot bounce: ADB access=READY",
            "hotspot bounce: ADB stop reply=ok",
            "hotspot bounce: ADB access=READY",
            "hotspot bounce: ADB restart result=true",
        ), logs)
    }
}
