package com.andrerinas.openheadunit.vehicle

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.ConscryptMode

@ConscryptMode(ConscryptMode.Mode.OFF)
@RunWith(RobolectricTestRunner::class)
@Config(application = android.app.Application::class, sdk = [32], manifest = Config.NONE)
class ZeekrHudMessagesTest {
    private fun JSONObject.number(name: String) = getJSONObject(name).getLong("value")

    @Test fun turnIsValidJsonWhateverTheStreetIsCalled() {
        val road = "\u0432\u0443\u043b. \"A\\B\"\n1"
        val message = JSONObject(ZeekrHudMessages.turn(3, 250, road, 600, 9000))
        assertEquals(3, message.number("vFirstTurn"))
        assertEquals(250, message.number("vFirstTurnDis"))
        assertEquals(road, message.getJSONObject("vCurrRoadNameNavingSeN").getString("value"))
        assertEquals(600, message.getJSONObject("vRouteRemain").number("vRemainTime"))
        assertEquals(9000, message.getJSONObject("vRouteRemain").number("vRemainDist"))
        assertEquals(17, message.length())
    }

    @Test fun theSecondTurnAndTheExitAreZeroUnlessKnown() {
        val plain = JSONObject(ZeekrHudMessages.turn(3, 250, "", 0, 0))
        assertEquals(0, plain.number("vSecondTurn"))
        assertEquals(0, plain.number("vCrossOutCntSeN"))
        val full = JSONObject(ZeekrHudMessages.turn(11, 250, "", 0, 0, exit = 2, second = 3))
        assertEquals(2, full.number("vCrossOutCntSeN"))
        assertEquals(3, full.number("vSecondTurn"))
        assertEquals(0, full.number("vSecondTurnDis"))
        assertEquals(17, full.length())
    }

    @Test fun theStateIsABareValue() {
        assertEquals("{\"value\":7}", ZeekrHudMessages.state(ZeekrHudMessages.STARTED))
        assertEquals("{\"value\":9}", ZeekrHudMessages.state(ZeekrHudMessages.STOPPED))
    }

    @Test fun statusSwitchesOnAndOff() {
        assertEquals(1, JSONObject(ZeekrHudMessages.guidanceStatus(true)).number("vGuidanceStatus"))
        val off = JSONObject(ZeekrHudMessages.guidanceStatus(false))
        assertEquals(0, off.number("vGuidanceStatus"))
        assertTrue(off.has("vNaviId"))
    }

    interface CarInfo { fun getTurn(): Int; fun getName(): String; fun getOther(): Long; fun getFlags(): IntArray }

    @Test fun carObjectsAnswerEveryGetter() {
        val info = ZeekrNavigationOutput.getters(CarInfo::class.java, mapOf("getTurn" to 103, "getName" to "x")) as CarInfo
        assertEquals(103, info.getTurn())
        assertEquals("x", info.getName())
        assertEquals(0L, info.getOther())
        assertEquals(0, info.getFlags().size)
        assertEquals(info, info)
        assertEquals("ZeeAuto", info.toString())
    }
}
