package com.andrerinas.openheadunit.connection

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.os.IBinder
import android.os.Parcel
import com.andrerinas.openheadunit.utils.AppLog
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicReference

/**
 * Asks the car's Wi-Fi service to switch the hotspot on with the configuration saved in the car.
 * Needs no permission. From ZeePlay (GPL-3.0), see docs/THIRD_PARTY.md.
 */
internal object VehicleHotspotStart {
    internal const val PACKAGE = "com.aptiv.wifi"
    internal val COMPONENT = ComponentName(PACKAGE, "$PACKAGE.wifimanager.WifiServiceManager")
    internal const val DESCRIPTOR = "com.aptiv.wifi.wifimanager.IAptivWIfiConnectionManager"
    private const val START_TRANSACTION = 16
    private const val REQUEST_MILLIS = 4_000L

    /** Only the car's own, freely callable service counts, not an app that took its name. */
    fun available(context: Context): Boolean = runCatching {
        @Suppress("DEPRECATION")
        val service = context.packageManager.getServiceInfo(COMPONENT, 0)
        val app = service.applicationInfo
        service.enabled && app.enabled && service.exported && service.permission.isNullOrEmpty() &&
            app.flags and (ApplicationInfo.FLAG_SYSTEM or ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) != 0
    }.getOrDefault(false)

    /** Blocking, bounded by [timeoutMillis]. ACCEPTED is the service's word, not proof that the hotspot is up. */
    fun request(context: Context, timeoutMillis: Long = REQUEST_MILLIS): CarHotspotStart {
        if (!available(context)) return CarHotspotStart.UNAVAILABLE
        val end = System.nanoTime() + timeoutMillis * 1_000_000
        fun left() = end - System.nanoTime()
        val app = context.applicationContext
        val connected = CountDownLatch(1)
        val binder = AtomicReference<IBinder?>()
        val connection = object : ServiceConnection {
            override fun onServiceConnected(name: ComponentName, service: IBinder) {
                if (name == COMPONENT) binder.set(service)
                connected.countDown()
            }
            override fun onServiceDisconnected(name: ComponentName) { binder.set(null) }
            override fun onNullBinding(name: ComponentName) { connected.countDown() }
            override fun onBindingDied(name: ComponentName) { connected.countDown() }
        }
        try {
            if (!app.bindService(Intent().setComponent(COMPONENT), connection, Context.BIND_AUTO_CREATE)) {
                return CarHotspotStart.UNAVAILABLE
            }
            if (!connected.await(left(), TimeUnit.NANOSECONDS)) return CarHotspotStart.TIMED_OUT
            val remote = binder.get() ?: return CarHotspotStart.REJECTED
            val done = CountDownLatch(1)
            val answer = AtomicReference(CarHotspotStart.REJECTED)
            // A Binder call cannot be cancelled, so it gets its own thread and only the wait is bounded.
            Thread({
                try {
                    if (left() > 0 && start(remote)) answer.set(CarHotspotStart.ACCEPTED)
                } catch (error: Exception) {
                    AppLog.w("CarHotspot: the car's Wi-Fi service refused the request (${error.javaClass.simpleName}).")
                } finally {
                    done.countDown()
                }
            }, "zeeauto-hotspot-request").apply { isDaemon = true }.start()
            return if (done.await(left(), TimeUnit.NANOSECONDS)) answer.get() else CarHotspotStart.TIMED_OUT
        } catch (_: InterruptedException) {
            Thread.currentThread().interrupt()
            return CarHotspotStart.TIMED_OUT
        } catch (error: Exception) {
            AppLog.w("CarHotspot: the car's Wi-Fi service cannot be used (${error.javaClass.simpleName}).")
            return CarHotspotStart.REJECTED
        } finally {
            runCatching { app.unbindService(connection) }
        }
    }

    internal fun start(binder: IBinder): Boolean {
        if (binder.interfaceDescriptor != DESCRIPTOR) return false
        val data = Parcel.obtain()
        val reply = Parcel.obtain()
        try {
            data.writeInterfaceToken(DESCRIPTOR)
            if (!binder.transact(START_TRANSACTION, data, reply, 0)) return false
            reply.readException()
            return reply.readInt() != 0
        } finally {
            reply.recycle()
            data.recycle()
        }
    }
}
