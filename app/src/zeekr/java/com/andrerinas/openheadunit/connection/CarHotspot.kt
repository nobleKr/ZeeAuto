package com.andrerinas.openheadunit.connection

import android.app.Activity
import android.content.Context
import android.net.wifi.WifiManager
import android.os.IBinder
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.aap.NativeTransport
import com.andrerinas.openheadunit.aap.SoftApCredentials
import com.andrerinas.openheadunit.aap.WirelessScopePolicy
import com.andrerinas.openheadunit.main.OnboardingActivity
import com.andrerinas.openheadunit.utils.AppLog
import com.andrerinas.openheadunit.utils.HotspotManager
import com.andrerinas.openheadunit.utils.Settings
import java.lang.reflect.InvocationTargetException

/**
 * The Zeekr's own hotspot, handled as in ZeePlay: switched on when the app opens, its name and key read
 * from the car, and asked of the driver only when the car does not let the app read them.
 *
 * The app reads the hotspot and switches it on. It never changes, stops or restarts it.
 */
internal object CarHotspot {
    const val MANAGED = true

    /** The car's internal networks. They are always up, some with a private address, and no phone can join them. */
    val OTHER_INTERFACES = listOf("vlan", "lxcbr")

    @Volatile private var lastRead = "not attempted"
    @Volatile private var lastStart = "not attempted"
    /** The dialog opens by itself once per run; after that the connect button asks. */
    @Volatile private var askedByItself = false
    private var dialogOpen = false

    fun describe(): String? = "read=$lastRead; start=$lastStart; car service=${App.instance?.let(VehicleHotspotStart::available)}"

    /** The name and key saved in the car, or null when the car does not let this build read them. */
    fun read(context: Context): SoftApCredentials? {
        val outcome = StringBuilder()
        // The binder first: on the 001 the public wrapper returned nothing where the binder answered.
        val found = attempt("binder", outcome) { binderConfiguration() } ?: attempt("manager", outcome) {
            val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as WifiManager
            WifiManager::class.java.getMethod("getSoftApConfiguration").invoke(wifi)
        }
        if (outcome.toString() != lastRead) {
            lastRead = outcome.toString()
            AppLog.i("CarHotspot: reading the car's hotspot: $lastRead")
        }
        return found
    }

    private fun attempt(route: String, outcome: StringBuilder, configuration: () -> Any?): SoftApCredentials? {
        if (outcome.isNotEmpty()) outcome.append(", ")
        return try {
            configuration()?.let(::credentialsOf)
                .also { outcome.append(route).append(if (it != null) " ok" else " returned nothing usable") }
        } catch (error: Throwable) {
            // By class name only: a vendor's message may quote the hotspot's details.
            val cause = (error as? InvocationTargetException)?.targetException ?: error
            outcome.append(route).append(" refused (").append(cause.javaClass.simpleName).append(")")
            null
        }
    }

    private fun binderConfiguration(): Any? {
        val binder = Class.forName("android.os.ServiceManager")
            .getMethod("getService", String::class.java).invoke(null, "wifi") as? IBinder ?: return null
        val wifi = Class.forName("android.net.wifi.IWifiManager\$Stub")
            .getMethod("asInterface", IBinder::class.java).invoke(null, binder) ?: return null
        // Without the platform signature Android hides the method instead of refusing the call.
        return wifi.javaClass.methods
            .firstOrNull { it.name == "getSoftApConfiguration" && it.parameterTypes.isEmpty() }?.invoke(wifi)
    }

    /** Takes a SoftApConfiguration apart; null when it has no name, or is protected but hides its key. */
    internal fun credentialsOf(config: Any): SoftApCredentials? {
        fun get(name: String): Any? =
            config.javaClass.methods.firstOrNull { it.name == name && it.parameterTypes.isEmpty() }?.invoke(config)
        val ssid = (get("getSsid") as? String)?.removeSurrounding("\"").orEmpty()
        val key = (get("getPassphrase") as? String).orEmpty()
        val security = get("getSecurityType") as? Int
        if (ssid.isBlank() || (security != SECURITY_OPEN && key.isBlank())) return null
        if (security == SECURITY_WPA3_ONLY) {
            AppLog.w("CarHotspot: the car's hotspot is WPA3 only; Android Auto is told WPA2, so the phone may refuse it.")
        }
        return SoftApCredentials(ssid, key)
    }

    fun requestStart(context: Context): CarHotspotStart =
        VehicleHotspotStart.request(context).also { lastStart = it.name }

    /** Called whenever the home screen comes to the front. */
    fun onAppResumed(activity: Activity) {
        com.andrerinas.openheadunit.vehicle.ZeekrMusicLink.restoreIfIdle(activity)
        val settings = Settings(activity)
        if (!used(settings)) return
        val app = activity.applicationContext
        Thread({
            refreshSaved(app, settings)
            activity.runOnUiThread { if (mayAsk(activity, settings)) { askedByItself = true; ask(activity) {} } }
            if (settings.autoEnableHotspot) HotspotManager.setHotspotEnabled(app, true)
        }, "zeeauto-car-hotspot").start()
    }

    /** Runs [next] once the hotspot's details are known, asking for them first when nobody has them. */
    fun withDetails(activity: Activity, next: () -> Unit) {
        val settings = Settings(activity)
        if (!used(settings) || settings.hotspotSsid.isNotEmpty()) { next(); return }
        Thread({
            refreshSaved(activity.applicationContext, settings)
            activity.runOnUiThread {
                if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                if (settings.hotspotSsid.isNotEmpty()) next() else ask(activity, next)
            }
        }, "zeeauto-car-hotspot-read").start()
    }

    /** The car's current details replace the saved ones; a failed read leaves them alone. */
    private fun refreshSaved(context: Context, settings: Settings) {
        val car = read(context) ?: return
        if (car.ssid == settings.hotspotSsid && car.passphrase == settings.hotspotPassword) return
        settings.saveHotspotDetails(car.ssid, car.passphrase)
        AppLog.i("CarHotspot: the saved details now match the car's hotspot.")
    }

    private fun used(settings: Settings): Boolean =
        WirelessScopePolicy.effectiveMode(settings.wifiConnectionMode, settings.connectionModes) == 3 &&
            NativeTransport.fromSetting(settings.nativeApTransport) == NativeTransport.HOTSPOT

    private fun mayAsk(activity: Activity, settings: Settings): Boolean =
        !askedByItself && settings.hotspotSsid.isEmpty() &&
            settings.onboardingVersion >= OnboardingActivity.CURRENT_ONBOARDING_VERSION &&
            (activity as? LifecycleOwner)?.lifecycle?.currentState?.isAtLeast(Lifecycle.State.RESUMED) == true

    private fun ask(activity: Activity, next: () -> Unit) {
        if (dialogOpen) return
        dialogOpen = true
        AppLog.i("CarHotspot: the car does not share its hotspot's details; asking the driver.")
        CarHotspotDialog.show(activity, onClosed = { dialogOpen = false }, onSaved = next)
    }

    private const val SECURITY_OPEN = 0
    private const val SECURITY_WPA3_ONLY = 3
}
