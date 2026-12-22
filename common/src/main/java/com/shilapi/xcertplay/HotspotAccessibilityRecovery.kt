package com.shilapi.xcertplay

import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import com.shilapi.xcertplay.network.CarHotspotStatus
import com.shilapi.xcertplay.network.HotspotAccessibilityBounce

/**
 * Opens the most specific hotspot settings screen and asks [UsbAutoConfirmService] to toggle the
 * hotspot switch once. The service inspects that settings package only while this attempt is armed.
 */
internal class HotspotAccessibilityRecovery(
    context: Context,
) : HotspotAccessibilityBounce {
    private val app = context.applicationContext

    override fun recover(timeoutMillis: Long, cancelled: () -> Boolean, log: (String) -> Unit): Boolean {
        if (!UsbAutoConfirmService.isEnabled(app)) {
            log("hotspot bounce: accessibility service is off")
            return false
        }
        val target = resolve(log) ?: run {
            log("hotspot bounce: no hotspot settings screen resolved")
            return false
        }
        val deadline = System.nanoTime() + timeoutMillis * 1_000_000L
        UsbAutoConfirmService.armHotspotBounce(target.packageName)
        try {
            val launched = runCatching {
                app.startActivity(Intent(target.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                true
            }.getOrElse {
                log("hotspot bounce: settings launch failed: ${it.javaClass.name}: ${it.message}")
                false
            }
            if (!launched) return false
            log("hotspot bounce: opened ${target.action} -> ${target.component}")
            val toggled = UsbAutoConfirmService.awaitHotspotBounce(
                deadline = deadline,
                cancelled = cancelled,
                hotspotOn = { CarHotspotStatus.isEnabled(app) },
                log = log,
            )
            return toggled
        } finally {
            UsbAutoConfirmService.disarmHotspotBounce()
            returnToDiPlay(log)
        }
    }

    private data class Target(val action: String, val packageName: String, val component: String)

    private fun resolve(log: (String) -> Unit): Target? {
        val actions = listOf(
            "com.android.settings.WIFI_TETHER_SETTINGS",
            "android.settings.TETHER_SETTINGS",
            "android.settings.WIRELESS_SETTINGS",
        )
        var chosen: Target? = null
        for (action in actions) {
            val resolved = app.packageManager.resolveActivity(Intent(action), PackageManager.MATCH_DEFAULT_ONLY)
            val info = resolved?.activityInfo
            if (info == null) {
                log("hotspot bounce: $action resolves to none")
                continue
            }
            val component = "${info.packageName}/${info.name}"
            log("hotspot bounce: $action resolves to $component")
            if (chosen == null) chosen = Target(action, info.packageName, component)
        }
        return chosen
    }

    private fun returnToDiPlay(log: (String) -> Unit) {
        val launch = app.packageManager.getLaunchIntentForPackage(app.packageName)
        if (launch == null) {
            log("hotspot bounce: could not return to DiPlay")
            return
        }
        launch.addFlags(
            Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_REORDER_TO_FRONT or
                Intent.FLAG_ACTIVITY_SINGLE_TOP,
        )
        val returned = runCatching { app.startActivity(launch); true }.getOrDefault(false)
        log("hotspot bounce: returned to DiPlay=$returned")
    }
}
