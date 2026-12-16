package com.shilapi.xcertplay.network

import com.shilapi.xcertplay.orchestration.ConnectionFailureCause
import java.io.IOException

object WirelessStartupPolicy {
    const val HOTSPOT_READY_MILLIS = 15_000L
    const val INTERFACE_POLL_MILLIS = 250L
    const val STABLE_SAMPLES = 3
    const val FIRST_TCP_MILLIS = 30_000L
    /**
     * After the phone's session SETUP (deviceID), a good connection renders a frame within
     * 0.2–0.5s. Five seconds is about ten times that headroom, so a handshake that never
     * reaches a session retries sooner. The 30s first-TCP budget only covers joining Wi-Fi
     * before any connection. TCP keepalive's 20s peer-health deadline does not fail bring-up.
     */
    const val SETUP_SESSION_WAIT_MILLIS = 5_000L

    /**
     * RFCOMM closed after CarPlayStartSession (0x4301) and before the phone's AirPlay TCP.
     * The phone often joins Wi-Fi and opens that TCP within a second. This wait is only for
     * that gap. A TCP that is already accepted still uses [SETUP_SESSION_WAIT_MILLIS].
     */
    const val START_SESSION_TCP_WAIT_MILLIS = 2_000L
    const val MAX_STARTUP_RETRIES = 5
    const val STABLE_SESSION_MILLIS = 60_000L
}

enum class WirelessStartupFailure {
    HOTSPOT_NOT_READY, FIRST_TCP_TIMEOUT, HOTSPOT_CONFIGURATION,

    /** The head unit's Android Bluetooth accepts connections that reach no phone. */
    BLUETOOTH_UNUSABLE,

    /** Android 13+ asked to turn the car hotspot off for Wi-Fi Direct, and the driver said no. */
    WIFI_DIRECT_BESIDE_HOTSPOT;

    /** False when no further attempt can change what went wrong. */
    val retryable: Boolean get() = this != HOTSPOT_CONFIGURATION && this != BLUETOOTH_UNUSABLE &&
        this != WIFI_DIRECT_BESIDE_HOTSPOT

    /**
     * A radio cycle DiPlay itself started makes the next connect look like Bluetooth can never
     * work. That verdict is also wrong after a session has already come up in this run.
     */
    fun suppressedByRadioCycle(sessionReached: Boolean, radioCycleSuspended: Boolean): Boolean =
        this == BLUETOOTH_UNUSABLE && (sessionReached || radioCycleSuspended)
}

class WirelessStartupException(
    val reason: WirelessStartupFailure,
    message: String,
    val knownCause: ConnectionFailureCause? = null,
) : IOException(message)
