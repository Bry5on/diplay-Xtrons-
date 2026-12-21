package com.shilapi.xcertplay.network

import android.content.Context
import android.net.ConnectivityManager
import android.os.IBinder
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method

/**
 * Stops Wi-Fi tethering through the same hidden connectivity service [PlatformTetheringStart] uses.
 * Android 11 moved this call into the tethering module, which an app cannot reach; the caller then
 * tries the local ADB shell.
 */
internal object PlatformTetheringStop {
    private const val TETHERING_WIFI = 0

    fun stop(context: Context, log: (String) -> Unit): Boolean {
        if (!PlatformTetheringStart.supported()) {
            log("car hotspot stop: app stopTethering is not offered on this Android version")
            return false
        }
        val failures = mutableListOf<String>()
        val service = connectivityService(context, failures) ?: run {
            log("car hotspot stop unavailable: ${failures.joinToString("; ")}")
            return false
        }
        val owners = listOfNotNull(
            runCatching { Class.forName("android.net.IConnectivityManager") }.getOrNull(),
            service.javaClass,
        )
        val candidates = listOf(
            arrayOf(Int::class.javaPrimitiveType!!, String::class.java) to arrayOf<Any?>(TETHERING_WIFI, context.packageName),
            arrayOf(Int::class.javaPrimitiveType!!) to arrayOf<Any?>(TETHERING_WIFI),
        )
        for (owner in owners) for ((types, args) in candidates) {
            val label = "${owner.name}.stopTethering/${types.size}"
            val method: Method = try {
                owner.getMethod("stopTethering", *types)
            } catch (_: ReflectiveOperationException) {
                continue
            } catch (_: SecurityException) {
                continue
            }
            for (force in listOf(false, true)) {
                try {
                    if (force) method.isAccessible = true
                    method.invoke(service, *args)
                    log("car hotspot stop: called $label${if (force) " (accessible)" else ""}")
                    return true
                } catch (error: InvocationTargetException) {
                    log("car hotspot stop: $label rejected: ${PlatformTetheringStart.describe(error.targetException ?: error)}")
                    return false
                } catch (_: IllegalAccessException) {
                } catch (_: SecurityException) {
                }
            }
        }
        log("car hotspot stop unavailable: no reachable stopTethering")
        return false
    }

    private fun connectivityService(context: Context, failures: MutableList<String>): Any? {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        try {
            val service = ConnectivityManager::class.java.getDeclaredField("mService")
                .apply { isAccessible = true }.get(manager)
            if (service == null) failures += "ConnectivityManager.mService: empty"
            return service
        } catch (error: ReflectiveOperationException) {
            failures += "ConnectivityManager.mService: ${PlatformTetheringStart.describe(error)}"
        } catch (error: SecurityException) {
            failures += "ConnectivityManager.mService: ${PlatformTetheringStart.describe(error)}"
        }
        return runCatching {
            val binder = Class.forName("android.os.ServiceManager")
                .getMethod("getService", String::class.java).invoke(null, Context.CONNECTIVITY_SERVICE) as IBinder
            Class.forName("android.net.IConnectivityManager\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        }.onFailure { failures += "ServiceManager connectivity: ${PlatformTetheringStart.describe(it)}" }.getOrNull()
    }
}
