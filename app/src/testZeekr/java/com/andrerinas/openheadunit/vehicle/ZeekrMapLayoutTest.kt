package com.andrerinas.openheadunit.vehicle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ZeekrMapLayoutTest {
    private val wide = ZeekrMapLayout.WIDE

    @Test fun recognisesOnlyItsOwnDisplays() {
        assertEquals("wide", ZeekrMapLayout.dashboard(2560, 536)?.name)
        assertEquals("EF", ZeekrMapLayout.dashboard(1920, 720)?.name)
        assertEquals("BX1E", ZeekrMapLayout.dashboard(1920, 480)?.name)
        assertEquals("default", ZeekrMapLayout.hud("DC1E-A2-BASE", 1024, 576)?.name)
        for ((w, h) in listOf(2560 to 1600, 2560 to 1336, 1280 to 360)) {
            assertEquals(null, ZeekrMapLayout.dashboard(w, h))
            assertEquals(null, ZeekrMapLayout.hud(null, w, h))
        }
    }

    @Test fun theCarTypeDecidesBetweenHudsOfOneSize() {
        assertEquals("CC1E", ZeekrMapLayout.hud("CC1E-A1", 1280, 640)?.name)
        assertEquals("EF4S", ZeekrMapLayout.hud("ef4s", 1280, 640)?.name)
        assertEquals("EX", ZeekrMapLayout.hud("EX1H", 1280, 640)?.name)
        assertEquals("BX1E", ZeekrMapLayout.hud("BX1E_CN", 800, 480)?.name)
        assertEquals("CM2E", ZeekrMapLayout.hud(null, 800, 478)?.name)
        // A type whose HUD has another size does not get it.
        assertEquals("CC1E", ZeekrMapLayout.hud("BX1E_CN", 1280, 640)?.name)
    }

    @Test fun thePhoneDrawsEveryPanelWithoutDistortionAroundTheCar() {
        for (d in ZeekrMapLayout.DASHBOARDS) {
            val p = ZeekrMapLayout.profile(d, 160)
            assertEquals(p.codecHeight, p.contentHeight + p.margins.top + p.margins.bottom)
            assertEquals(d.width.toDouble() / d.height, p.contentWidth.toDouble() / p.contentHeight, 0.001)
            val i = p.contentInsets
            assertTrue(d.car.x in d.window.left..d.window.right && d.car.y in d.window.top..d.window.bottom)
            assertTrue(i.top >= 0 && i.bottom >= 0 && i.left >= 0 && i.right >= 0)
            assertEquals(d.car.x * 1920.0 / d.width, (i.left + p.contentWidth - i.right) / 2.0, 1.0)
            assertEquals(d.car.y * 1920.0 / d.width, (i.top + p.contentHeight - i.bottom) / 2.0, 1.0)
        }
    }

    @Test fun the001KeepsItsMeasures() {
        assertEquals(402, wide.contentHeight)
        assertEquals(ZeekrMapLayout.Box(1700, 180, 2300, 536), wide.safe)
        val f = ZeekrMapLayout.frame(wide)
        assertEquals(1440, f.height)
        assertEquals(-452, f.top)
    }

    @Test fun theMapFollowsTheCarsLayoutUnlessTheDriverChoseAPlace() {
        fun place(choice: ZeekrSettings.Layout, reported: Int?) = ZeekrMapLayout.place(wide, choice, reported)
        val auto = ZeekrSettings.Layout.AUTO
        assertEquals(ZeekrMapLayout.Place.CENTRE, place(auto, 1))
        assertEquals(ZeekrMapLayout.Place.SIDE, place(auto, 2))
        assertEquals(ZeekrMapLayout.Place.HIDDEN, place(auto, 3))
        for (unknown in listOf(null, 0, -1, 255)) assertEquals(ZeekrMapLayout.Place.SIDE, place(auto, unknown))
        assertEquals(ZeekrMapLayout.Place.SIDE, place(ZeekrSettings.Layout.SIDE, 3))
        assertEquals(ZeekrMapLayout.Place.CENTRE, place(ZeekrSettings.Layout.CENTRE, 3))
        for (other in ZeekrMapLayout.DASHBOARDS.filter { it.centre == null }) for (reported in 1..3) {
            assertEquals(ZeekrMapLayout.Place.SIDE, ZeekrMapLayout.place(other, auto, reported))
        }
    }

    @Test fun theCentreLayoutPutsTheCarInItsWindow() {
        assertEquals(0 to 0, ZeekrMapLayout.shift(wide, false, 0, 0))
        assertEquals(-720 to -10, ZeekrMapLayout.shift(wide, true, 0, 0))
        assertEquals(-680 to -30, ZeekrMapLayout.shift(wide, true, 1, -1))
    }

    @Test fun everyHudCutStaysInsideEveryPicture() {
        for (d in ZeekrMapLayout.DASHBOARDS) for (hud in ZeekrMapLayout.HUDS) for (ar in listOf(false, true)) {
            val window = hud.window(ar)
            val crop = ZeekrMapLayout.hudCrop(d, window, 2)
            val name = "${d.name} ${hud.name} $ar $crop"
            assertEquals(window.map.width.toDouble() / window.map.height, crop.width.toDouble() / crop.height, 0.06)
            val top = (1080 - d.contentHeight) / 4
            check(crop.left >= 0 && crop.right <= 960 && crop.top >= top && crop.bottom <= 540 - top) { name }
        }
        val crop = ZeekrMapLayout.hudCrop(wide, ZeekrMapLayout.HUD_001.window(false), 2)
        assertEquals(171, crop.width)
    }

    @Test fun theCardShowsThePictureAroundTheCar() {
        for (d in ZeekrMapLayout.DASHBOARDS) {
            val crop = ZeekrMapLayout.cardCrop(d)
            val top = (1080 - d.contentHeight) / 2
            assertEquals(d.frameCarX.toDouble(), (crop.left + crop.right) / 2.0, 1.0)
            assertTrue(crop.left >= 0 && crop.right <= 1920 && crop.top >= top && crop.bottom <= 1080 - top)
            assertTrue(crop.top < d.frameCarY && d.frameCarY < crop.bottom)
        }
        assertEquals(ZeekrMapLayout.Box(1080, 339, 1920, 741), ZeekrMapLayout.cardCrop(wide))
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
