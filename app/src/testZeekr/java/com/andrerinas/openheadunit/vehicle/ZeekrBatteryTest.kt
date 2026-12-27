package com.andrerinas.openheadunit.vehicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ZeekrBatteryTest {
    private val valid = Float.fromBits(1)

    @Test fun theLevelIsShownOnlyWhenTheCarCallsItValid() {
        assertEquals(82, ZeekrBattery.percent(valid, 82.9f))
        assertEquals(82, ZeekrBattery.percent(1f, 82f))
        for (not in listOf(null, 0f, 2f, Float.NaN)) assertNull(ZeekrBattery.percent(not, 82f))
    }

    @Test fun strangeLevelsAreLeftOut() {
        for (strange in listOf(null, -1f, 100.5f, Float.NaN)) assertNull(ZeekrBattery.percent(valid, strange))
        assertEquals(0, ZeekrBattery.percent(valid, 0f))
        assertEquals(100, ZeekrBattery.percent(valid, 100f))
    }

    @Test fun theChargeKeepsClearOfTheMapOnTheHud() {
        val box = ZeekrMapLayout.HUD_BATTERY
        assertTrue(box.left >= 0 && box.top >= 0 && box.bottom <= ZeekrMapLayout.HUD_001.height)
        for (ar in listOf(false, true)) assertTrue(box.right < ZeekrMapLayout.HUD_001.window(ar).map.left)
    }
}
