package com.shilapi.xcertplay.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.wifi.WifiManager
import android.os.IBinder
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Method
import java.util.function.Supplier

/**
 * Stops Wi-Fi tethering from the app process. The head unit may report API 29 while the live
 * services are the Android 11+ tethering module, so each call is probed and every miss or
 * rejection is logged. A true return means a call was accepted, not that the hotspot is off.
 */
internal object PlatformTetheringStop {
    private const val TETHERING_WIFI = 0

    fun stop(context: Context, log: (String) -> Unit): Boolean {
        val exempted = PlatformTetheringStart.exemptHiddenApis(PlatformTetheringStart.STOP_HIDDEN_API_EXEMPTIONS)
        log("car hotspot stop: hidden API exemption=$exempted")
        var accepted = false
        accepted = stopWithTetheringManager(context, log) || accepted
        accepted = stopWithConnectivity(context, log) || accepted
        accepted = stopWithSoftAp(context, log) || accepted
        if (!accepted) log("car hotspot stop unavailable: no stop call was accepted")
        return accepted
    }

    internal fun describe(error: Throwable): String {
        val target = (error as? InvocationTargetException)?.targetException ?: error
        val message = target.message?.take(160)
        return target.javaClass.name + if (message.isNullOrBlank()) "" else ": $message"
    }

    private fun stopWithTetheringManager(context: Context, log: (String) -> Unit): Boolean {
        val managerClass = try {
            Class.forName("android.net.TetheringManager")
        } catch (error: Throwable) {
            log("car hotspot stop: TetheringManager missing: ${describe(error)}")
            return false
        }
        val binder = serviceBinder("tethering")
        val manager = tetheringManager(context, managerClass, binder, log) ?: run {
            log("car hotspot stop: TetheringManager unavailable; tethering service=${binder != null}")
            return false
        }
        return invokeStop(manager, managerClass, "TetheringManager.stopTethering", log)
    }

    private fun tetheringManager(
        context: Context,
        managerClass: Class<*>,
        binder: IBinder?,
        log: (String) -> Unit,
    ): Any? {
        runCatching { context.getSystemService("tethering") }.onFailure {
            log("car hotspot stop: getSystemService(tethering): ${describe(it)}")
        }.getOrNull()?.let { return it }
        if (binder == null) return null
        return try {
            managerClass.getDeclaredConstructor(Context::class.java, Supplier::class.java)
                .apply { isAccessible = true }
                .newInstance(context, Supplier<IBinder> { binder })
        } catch (error: Throwable) {
            log("car hotspot stop: TetheringManager constructor: ${describe(error)}")
            null
        }
    }

    private fun invokeStop(target: Any, type: Class<*>, label: String, log: (String) -> Unit): Boolean {
        val method = try {
            type.methods.firstOrNull {
                it.name == "stopTethering" && it.parameterTypes.contentEquals(arrayOf(Int::class.javaPrimitiveType))
            } ?: type.getMethod("stopTethering", Int::class.javaPrimitiveType)
        } catch (error: Throwable) {
            log("car hotspot stop: $label missing: ${describe(error)}")
            return false
        }
        return invoke(method, target, arrayOf(TETHERING_WIFI), label, log)
    }

    private fun stopWithConnectivity(context: Context, log: (String) -> Unit): Boolean {
        val failures = mutableListOf<String>()
        val service = connectivityService(context, failures) ?: run {
            log("car hotspot stop: IConnectivityManager unavailable: ${failures.joinToString("; ")}")
            return false
        }
        val owners = listOfNotNull(
            runCatching { Class.forName("android.net.IConnectivityManager") }.onFailure {
                log("car hotspot stop: IConnectivityManager class: ${describe(it)}")
            }.getOrNull(),
            service.javaClass,
        )
        var accepted = false
        val withPackage = findStop(owners, arrayOf(Int::class.javaPrimitiveType!!, String::class.java), log,
            "IConnectivityManager.stopTethering(int, String)")
        if (withPackage != null) {
            accepted = invoke(withPackage, service, arrayOf(TETHERING_WIFI, context.packageName),
                "IConnectivityManager.stopTethering(int, String)", log) || accepted
        }
        val plain = findStop(owners, arrayOf(Int::class.javaPrimitiveType!!), log,
            "IConnectivityManager.stopTethering(int)")
        if (plain != null) {
            accepted = invoke(plain, service, arrayOf(TETHERING_WIFI),
                "IConnectivityManager.stopTethering(int)", log) || accepted
        }
        return accepted
    }

    private fun findStop(
        owners: List<Class<*>>,
        types: Array<Class<*>>,
        log: (String) -> Unit,
        label: String,
    ): Method? {
        var last: Throwable? = null
        for (owner in owners) {
            try {
                return owner.getMethod("stopTethering", *types)
            } catch (error: Throwable) {
                last = error
            }
        }
        log("car hotspot stop: $label missing: ${last?.let(::describe) ?: "no owner"}")
        return null
    }

    private fun stopWithSoftAp(context: Context, log: (String) -> Unit): Boolean {
        val wifi = context.applicationContext.getSystemService(WifiManager::class.java)
        if (wifi == null) {
            log("car hotspot stop: WifiManager.stopSoftAp missing: WifiManager unavailable")
            return false
        }
        val method = try {
            WifiManager::class.java.methods.firstOrNull {
                it.name == "stopSoftAp" && it.parameterTypes.isEmpty()
            } ?: WifiManager::class.java.getDeclaredMethod("stopSoftAp")
        } catch (error: Throwable) {
            log("car hotspot stop: WifiManager.stopSoftAp missing: ${describe(error)}")
            return false
        }
        return invoke(method, wifi, emptyArray(), "WifiManager.stopSoftAp", log)
    }

    private fun invoke(method: Method, target: Any, args: Array<Any?>, label: String, log: (String) -> Unit): Boolean {
        for (force in listOf(false, true)) {
            try {
                if (force) method.isAccessible = true
                val result = method.invoke(target, *args)
                if (result is Boolean && !result) {
                    log("car hotspot stop: $label returned false")
                    return false
                }
                log("car hotspot stop: called $label${if (force) " (accessible)" else ""}")
                return true
            } catch (error: InvocationTargetException) {
                log("car hotspot stop: $label rejected: ${describe(error)}")
                return false
            } catch (error: IllegalAccessException) {
                log("car hotspot stop: $label${if (force) " (accessible)" else ""}: ${describe(error)}")
            } catch (error: SecurityException) {
                log("car hotspot stop: $label${if (force) " (accessible)" else ""}: ${describe(error)}")
            } catch (error: Throwable) {
                log("car hotspot stop: $label: ${describe(error)}")
                return false
            }
        }
        return false
    }

    private fun connectivityService(context: Context, failures: MutableList<String>): Any? {
        val manager = context.getSystemService(ConnectivityManager::class.java)
        try {
            val service = ConnectivityManager::class.java.getDeclaredField("mService")
                .apply { isAccessible = true }.get(manager)
            if (service == null) failures += "ConnectivityManager.mService: empty"
            else return service
        } catch (error: Throwable) {
            failures += "ConnectivityManager.mService: ${describe(error)}"
        }
        return runCatching {
            val binder = serviceBinder(Context.CONNECTIVITY_SERVICE) ?: error("connectivity binder empty")
            Class.forName("android.net.IConnectivityManager\$Stub")
                .getMethod("asInterface", IBinder::class.java).invoke(null, binder)
        }.onFailure { failures += "ServiceManager connectivity: ${describe(it)}" }.getOrNull()
    }

    private fun serviceBinder(name: String): IBinder? = runCatching {
        Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java).invoke(null, name) as? IBinder
    }.getOrNull()
}
