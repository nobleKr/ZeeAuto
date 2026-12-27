package com.andrerinas.openheadunit.vehicle

import android.app.Application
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

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, sdk = [32], manifest = Config.NONE)
class ZeekrSettingsTest {
    private val context get() = RuntimeEnvironment.getApplication()

    @Test fun theCardAndTheBluetoothChangeAreOffAtFirst() {
        val settings = ZeekrSettings(context)
        assertEquals(ZeekrSettings.Layout.AUTO, settings.layout)
        assertTrue(settings.lanes && settings.hudMap && settings.mediaCenter && settings.mediaSelect)
        assertFalse(settings.dropBluetoothMusic || settings.navigationState || settings.dashboardDark || settings.hudBattery)
        assertEquals(ZeekrSettings.Card.OFF, settings.card)
    }

    @Test fun choicesAreKept() {
        ZeekrSettings(context).apply { layout = ZeekrSettings.Layout.CENTRE; hudMap = false }
        assertEquals(ZeekrSettings.Layout.CENTRE, ZeekrSettings(context).layout)
        assertFalse(ZeekrSettings(context).hudMap)
    }

    @Test fun theCarsBarsStayUntilTheDriverHidesThem() {
        val settings = com.andrerinas.openheadunit.utils.Settings(context)
        assertEquals(com.andrerinas.openheadunit.utils.Settings.FullscreenMode.NONE, settings.fullscreenMode)
        settings.fullscreenMode = com.andrerinas.openheadunit.utils.Settings.FullscreenMode.IMMERSIVE
        assertEquals(com.andrerinas.openheadunit.utils.Settings.FullscreenMode.IMMERSIVE, settings.fullscreenMode)
    }

    /** Away from the car every request ends quietly. */
    @Test fun withoutTheCarNothingIsReadOrSent() {
        assertFalse(ZeekrCar.present)
        assertNull(ZeekrCar.value(context, 1))
        assertFalse(ZeekrCar.send(context, 1, "{}"))
        assertNull(VehicleEdition.navigationOutputName())
        assertNull(VehicleEdition.navigationOutput(context))
        assertNull(VehicleEdition.clusterMap?.display(context))
        assertEquals(2, ZeekrCarData.read(context).size)
        assertFalse(ZeekrMedia.select(6, 0))
    }
}
