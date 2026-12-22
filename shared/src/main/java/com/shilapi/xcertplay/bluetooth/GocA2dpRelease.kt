package com.shilapi.xcertplay.bluetooth

/**
 * One A2DP probe on BT_serial after the radio cycle. It does not wait for an unsolicited
 * hands-free token. AT#MV that answers MU identifies the node. MU1 means A2DP is already down,
 * so AT#MJ is not sent. Any other MU is followed by one AT#MJ and a second AT#MV.
 */
internal class GocA2dpRelease(
    private val nowNanos: () -> Long = System::nanoTime,
) {
    data class Step(val command: String?, val kind: String, val logs: List<String>)

    private var phase = 0
    private var sentAt = -1L
    private var reply: String? = null

    fun note(sample: String) {
        GocHandsfree.a2dpStatus(sample)?.let { reply = it }
        if (GocHandsfree.a2dpDisconnected(sample)) reply = "MY"
    }

    /** Null while this step should keep waiting. [Step.command] is null when the sequence ends. */
    fun advance(ready: Boolean): Step? {
        if (phase == DONE || !ready) return null
        val waited = if (sentAt < 0L) 0L else (nowNanos() - sentAt) / 1_000_000L
        return when (phase) {
            QUERY -> {
                if (!ready) return null
                begin(QUERY_WAIT)
                Step(GocHandsfree.QUERY_A2DP, "a2dp-query", emptyList())
            }
            QUERY_WAIT -> when {
                reply == "MU1" -> finish(
                    "Bluetooth module serial: a2dp-query reply=MU1",
                    "Bluetooth module serial: command-node=$PROBE_NODE reason=a2dp-query token=MU1",
                    "Bluetooth module serial: a2dp-disconnect skipped reason=MU1",
                )
                reply?.startsWith("MU") == true -> {
                    val status = reply!!
                    begin(DISCONNECT_WAIT)
                    Step(
                        GocHandsfree.DISCONNECT_A2DP,
                        "a2dp-disconnect",
                        listOf(
                            "Bluetooth module serial: a2dp-query reply=$status",
                            "Bluetooth module serial: command-node=$PROBE_NODE reason=a2dp-query token=$status",
                        ),
                    )
                }
                waited >= REPLY_WAIT_MILLIS -> finish("Bluetooth module serial: a2dp-query reply=unconfirmed")
                else -> null
            }
            DISCONNECT_WAIT -> {
                if (waited < FOLLOW_UP_MILLIS) return null
                val shown = when {
                    reply == "MY" -> "MY"
                    reply?.startsWith("MU") == true -> reply
                    else -> "unconfirmed"
                }
                begin(VERIFY_WAIT)
                Step(
                    GocHandsfree.QUERY_A2DP,
                    "a2dp-verify",
                    listOf("Bluetooth module serial: a2dp-disconnect reply=$shown"),
                )
            }
            VERIFY_WAIT -> {
                val status = reply?.takeIf { it.startsWith("MU") }
                if (status == null && waited < REPLY_WAIT_MILLIS) return null
                finish("Bluetooth module serial: a2dp-verify reply=${status ?: "unconfirmed"}")
            }
            else -> null
        }
    }

    private fun begin(next: Int) {
        phase = next
        sentAt = nowNanos()
        reply = null
    }

    /** The write did not leave the process. Stop instead of waiting for a reply that cannot come. */
    fun abandon(kind: String): List<String> {
        phase = DONE
        return listOf("Bluetooth module serial: $kind reply=unconfirmed")
    }

    private fun finish(vararg logs: String): Step {
        phase = DONE
        return Step(null, "done", logs.toList())
    }

    companion object {
        const val PROBE_NODE = "BT_serial"
        const val FOLLOW_UP_MILLIS = 500L
        const val REPLY_WAIT_MILLIS = 2_000L
        private const val QUERY = 0
        private const val QUERY_WAIT = 1
        private const val DISCONNECT_WAIT = 2
        private const val VERIFY_WAIT = 3
        private const val DONE = 4

        fun wanted(keepAudio: Boolean, wireless: Boolean, xtrons: Boolean): Boolean =
            keepAudio && wireless && xtrons
    }
}
