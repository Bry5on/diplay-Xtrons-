package com.shilapi.xcertplay.network

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.lang.reflect.InvocationTargetException

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PlatformTetheringStopTest {
    @Test fun stopLogsTheLiveProbesAndTheExactRejection() {
        val logs = mutableListOf<String>()
        PlatformTetheringStop.stop(RuntimeEnvironment.getApplication(), logs::add)
        val text = logs.joinToString("\n")
        assertTrue(text.contains("hidden API exemption="))
        assertTrue(PlatformTetheringStart.STOP_HIDDEN_API_EXEMPTIONS.contains("Landroid/net/TetheringManager"))
        assertTrue(PlatformTetheringStart.STOP_HIDDEN_API_EXEMPTIONS.contains("Landroid/net/wifi/WifiManager;->stopSoftAp"))
        assertTrue(
            text.contains("TetheringManager") ||
                text.contains("IConnectivityManager") ||
                text.contains("WifiManager.stopSoftAp"),
        )
        assertTrue(logs.any { line ->
            line.contains("missing:") || line.contains("rejected:") || line.contains("unavailable") || line.contains("called ")
        })
    }

    @Test fun describeKeepsTheExceptionClassAndMessage() {
        val described = PlatformTetheringStop.describe(
            InvocationTargetException(SecurityException("stopTethering not allowed")),
        )
        assertTrue(described.contains("java.lang.SecurityException"))
        assertTrue(described.contains("stopTethering not allowed"))
    }

    @Test fun aMissingStopMethodIsDescribed() {
        val described = PlatformTetheringStop.describe(NoSuchMethodException("stopSoftAp"))
        assertTrue(described.startsWith("java.lang.NoSuchMethodException"))
        assertFalse(described.contains("InvocationTargetException"))
    }
}
