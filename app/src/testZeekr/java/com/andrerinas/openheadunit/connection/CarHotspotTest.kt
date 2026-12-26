package com.andrerinas.openheadunit.connection

import android.app.Application
import com.andrerinas.openheadunit.aap.ApInterfaceCandidate
import com.andrerinas.openheadunit.aap.SoftApCredentials
import com.andrerinas.openheadunit.aap.SoftApNetworkPolicy
import com.andrerinas.openheadunit.utils.HotspotManager
import com.andrerinas.openheadunit.utils.Settings
import com.andrerinas.openheadunit.utils.SoftApConfigCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

// No TLS here, and the app bundles only the Android build of Conscrypt.
@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [32], manifest = Config.NONE)
class CarHotspotTest {
    private val app get() = RuntimeEnvironment.getApplication()

    @Suppress("unused")
    class CarConfiguration(private val ssid: String?, private val key: String?, private val security: Int) {
        fun getSsid() = ssid
        fun getPassphrase() = key
        fun getSecurityType() = security
    }

    private fun up(name: String, address: String?) = ApInterfaceCandidate(name, isLoopback = false, isUp = true, siteLocalIpv4 = address)

    /** The hotspot belongs to the driver: this edition may only read it and switch it on. */
    @Test fun neverStopsRestartsOrWrites() {
        assertFalse(HotspotManager.setHotspotEnabled(app, false))
        assertTrue(HotspotManager.restart(app))
        Settings(app).saveHotspotDetails("Typed", "12345678")
        assertFalse(SoftApConfigCompat.enableHotspot(app, true))
    }

    @Test fun switchesTheHotspotOnByDefault() = assertTrue(Settings(app).autoEnableHotspot)

    @Test fun readsTheCarsConfiguration() {
        assertEquals(SoftApCredentials("Zeekr", "12345678"), CarHotspot.credentialsOf(CarConfiguration("Zeekr", "12345678", 1)))
        assertEquals("Zeekr", CarHotspot.credentialsOf(CarConfiguration("\"Zeekr\"", "12345678", 1))?.ssid)
        assertEquals(SoftApCredentials("Open", ""), CarHotspot.credentialsOf(CarConfiguration("Open", null, 0)))
    }

    /** Half an answer must lead to the question, not to a phone that cannot join. */
    @Test fun rejectsAnIncompleteConfiguration() {
        assertNull(CarHotspot.credentialsOf(CarConfiguration(null, "12345678", 1)))
        assertNull(CarHotspot.credentialsOf(CarConfiguration("Zeekr", null, 1)))
        assertNull(CarHotspot.credentialsOf(CarConfiguration("Zeekr", "", 2)))
    }

    /** The interfaces a 001 has up; its hotspot is wlan2. */
    @Test fun picksTheHotspotAmongTheCarsNetworks() {
        val internal = listOf(up("eth0", "10.0.0.2"), up("vlan2", "10.0.2.2"), up("vlan4", "172.16.4.2"),
            up("vlan7", "192.168.7.2"), up("lxcbr1", "10.0.3.1"), up("dummy0", null))
        assertNull(SoftApNetworkPolicy.pickApInterface(internal))
        assertEquals("wlan2", SoftApNetworkPolicy.pickApInterface(internal + up("wlan2", "192.168.43.1"))?.name)
    }

    @Test fun checksWhatTheDriverTypes() {
        assertTrue(CarHotspotDialog.validName("Мой Zeekr"))
        assertFalse(CarHotspotDialog.validName(""))
        assertFalse(CarHotspotDialog.validName("ж".repeat(17)))
        assertTrue(CarHotspotDialog.validKey("12345678"))
        assertFalse(CarHotspotDialog.validKey("1234567"))
        assertFalse(CarHotspotDialog.validKey("пароль12"))
    }
}
