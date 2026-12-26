package com.andrerinas.openheadunit.connection

import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.ServiceConnection
import android.content.pm.ApplicationInfo
import android.content.pm.PackageInfo
import android.content.pm.ServiceInfo
import android.os.Binder
import android.os.Parcel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

/** From ZeePlay's test of the same service. */
// No TLS here, and the app bundles only the Android build of Conscrypt.
@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [32], manifest = Config.NONE)
class VehicleHotspotStartTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Before fun reset() = install()

    private fun install(system: Boolean = true, exported: Boolean = true, enabled: Boolean = true, permission: String? = null) {
        val info = ApplicationInfo().apply {
            packageName = VehicleHotspotStart.PACKAGE
            flags = if (system) ApplicationInfo.FLAG_SYSTEM else 0
            this.enabled = enabled
        }
        shadowOf(app.packageManager).installPackage(PackageInfo().apply {
            packageName = info.packageName
            applicationInfo = info
            services = arrayOf(ServiceInfo().apply {
                packageName = info.packageName
                name = VehicleHotspotStart.COMPONENT.className
                applicationInfo = info
                this.exported = exported
                this.enabled = enabled
                this.permission = permission
            })
        })
    }

    private class CarService(
        private val descriptor: String = VehicleHotspotStart.DESCRIPTOR, private val accepted: Boolean = true
    ) : Binder() {
        val calls = mutableListOf<Int>()
        init { attachInterface(null, descriptor) }
        override fun onTransact(code: Int, data: Parcel, reply: Parcel?, flags: Int): Boolean {
            calls += code
            data.enforceInterface(descriptor)
            assertEquals("the request carries no configuration", 0, data.dataAvail())
            reply!!.writeNoException()
            reply.writeInt(if (accepted) 1 else 0)
            return true
        }
    }

    private inner class Car(val service: CarService, val connects: Boolean = true) : ContextWrapper(app) {
        var unbound = 0
        override fun getApplicationContext(): Context = this
        override fun bindService(intent: Intent, conn: ServiceConnection, flags: Int): Boolean {
            assertEquals(VehicleHotspotStart.COMPONENT, intent.component)
            if (connects) conn.onServiceConnected(VehicleHotspotStart.COMPONENT, service)
            return true
        }
        override fun unbindService(conn: ServiceConnection) { unbound++ }
    }

    @Test fun onlyAsksToStart() {
        val car = Car(CarService())
        assertEquals(CarHotspotStart.ACCEPTED, VehicleHotspotStart.request(car, 2_000))
        assertEquals(listOf(16), car.service.calls)
        assertEquals(1, car.unbound)
    }

    @Test fun reportsARefusal() {
        val car = Car(CarService(accepted = false))
        assertEquals(CarHotspotStart.REJECTED, VehicleHotspotStart.request(car, 2_000))
        assertEquals(1, car.unbound)
    }

    @Test fun givesUpOnAServiceThatNeverConnects() {
        val car = Car(CarService(), connects = false)
        assertEquals(CarHotspotStart.TIMED_OUT, VehicleHotspotStart.request(car, 50))
        assertTrue(car.service.calls.isEmpty())
        assertEquals(1, car.unbound)
    }

    @Test fun doesNotCallAnotherInterface() {
        val other = CarService("other.interface")
        assertFalse(VehicleHotspotStart.start(other))
        assertTrue(other.calls.isEmpty())
    }

    @Test fun trustsOnlyTheCarsOwnService() {
        assertTrue(VehicleHotspotStart.available(app))
        install(system = false); assertFalse(VehicleHotspotStart.available(app))
        install(exported = false); assertFalse(VehicleHotspotStart.available(app))
        install(enabled = false); assertFalse(VehicleHotspotStart.available(app))
        install(permission = "some.permission"); assertFalse(VehicleHotspotStart.available(app))
    }
}
