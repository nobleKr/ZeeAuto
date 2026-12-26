package com.andrerinas.openheadunit.vehicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZeekrMapLayoutTest {
    @Test fun recognisesOnlyItsOwnDisplays() {
        assertTrue(ZeekrMapLayout.isDashboard(2560, 536))
        assertTrue(ZeekrMapLayout.isHud(1024, 576))
        for ((w, h) in listOf(2560 to 1600, 2560 to 1336, 1280 to 360, 1920 to 720)) {
            assertFalse(ZeekrMapLayout.isDashboard(w, h))
            assertFalse(ZeekrMapLayout.isHud(w, h))
        }
    }

    @Test fun thePhoneDrawsThePanelWithoutDistortion() {
        val p = ZeekrMapLayout.profile(160)
        assertEquals(402, p.contentHeight)
        assertEquals(p.codecHeight, p.contentHeight + p.margins.top + p.margins.bottom)
        assertEquals(2560.0 / 536, p.contentWidth.toDouble() / p.contentHeight, 0.001)
        val i = p.contentInsets
        // The middle of the safe area is the stock car position, 2000,358 on the panel.
        assertEquals(1500, (i.left + p.contentWidth - i.right) / 2)
        assertEquals(268, (i.top + p.contentHeight - i.bottom) / 2)
    }

    @Test fun theFrameKeepsItsShapeAndIsCentred() {
        val f = ZeekrMapLayout.frame(2560, 536)
        assertEquals(1440, f.height)
        assertEquals(-452, f.top)
    }

    @Test fun theCentreLayoutPutsTheCarInItsWindow() {
        assertEquals(0 to 0, ZeekrMapLayout.shift(false, 0, 0))
        val (x, y) = ZeekrMapLayout.shift(true, 0, 0)
        assertEquals(1280, 2000 + x)
        assertEquals(348, 358 + y)
        assertEquals(-680 to -30, ZeekrMapLayout.shift(true, 1, -1))
    }

    @Test fun theHudCutStaysInsideThePicture() {
        for (ar in listOf(false, true)) {
            val window = ZeekrMapLayout.hudWindow(ar)
            val crop = ZeekrMapLayout.hudCrop(window, 2)
            assertEquals(window.map.width.toDouble() / window.map.height, crop.width.toDouble() / crop.height, 0.03)
            assertTrue(crop.left >= 0 && crop.right <= 960)
            assertTrue(crop.top >= 170 && crop.bottom <= 370) // inside the drawn part of the frame
        }
    }

    @Test fun brightnessDecidesWithoutFlicker() {
        assertTrue(ZeekrHudMapView.decide(200, false))
        assertFalse(ZeekrHudMapView.decide(120, false))
        assertTrue(ZeekrHudMapView.decide(120, true))
        assertFalse(ZeekrHudMapView.decide(60, true))
    }

    @Test fun onlyHudStatesAnswerForTheHud() {
        assertEquals(true, ZeekrProjection.hudState(65281))
        assertEquals(false, ZeekrProjection.hudState(65283))
        assertEquals(null, ZeekrProjection.hudState(1))
    }
}
