package com.andrerinas.openheadunit.vehicle

import com.andrerinas.openheadunit.hud.BydGuidance
import org.junit.Assert.assertEquals
import org.junit.Test

class ZeekrTurnTest {
    private fun guidance(seconds: Int, meters: Int = -1) =
        BydGuidance(2, 1, 0, 0, 100, "", remainingMeters = meters, remainingSeconds = seconds, updatedNs = 1_000_000_000L)

    @Test fun dashboardArrowsKeepLeftAndRight() {
        assertEquals(102, ZeekrTurn.dashboard(2, 0))
        assertEquals(103, ZeekrTurn.dashboard(3, 0))
        assertEquals(109, ZeekrTurn.dashboard(9, 0))
        assertEquals(100, ZeekrTurn.dashboard(49, 0))
    }

    @Test fun roundaboutsCarryTheirExit() {
        assertEquals(123, ZeekrTurn.dashboard(11, 3))
        assertEquals(132, ZeekrTurn.dashboard(17, 2))
        assertEquals(111, ZeekrTurn.dashboard(11, 0))
        assertEquals(111, ZeekrTurn.dashboard(11, 11))
        assertEquals(102, ZeekrTurn.dashboard(2, 3))
    }

    @Test fun hudTakesTheIconItself() {
        assertEquals(3, ZeekrTurn.hud(3))
        assertEquals(0, ZeekrTurn.hud(-1))
    }

    @Test fun theSecondTurnIsLeftOutWhenThePhoneNamesNone() {
        assertEquals(3, ZeekrTurn.second(3))
        assertEquals(15, ZeekrTurn.second(15))
        for (none in listOf(-1, 0, 21)) assertEquals(-1, ZeekrTurn.second(none))
        assertEquals(0, ZeekrTurn.hud(-1))
    }

    @Test fun onlyRoundaboutsHaveAnExitOnTheHud() {
        assertEquals(3, ZeekrTurn.hudExit(11, 3))
        assertEquals(2, ZeekrTurn.hudExit(17, 2))
        assertEquals(0, ZeekrTurn.hudExit(2, 3))
        assertEquals(0, ZeekrTurn.hudExit(11, 11))
    }

    @Test fun timeLeftCountsDownAndIsNeverInvented() {
        assertEquals(590L, ZeekrTurn.secondsLeft(guidance(600), 11_000_000_000L))
        assertEquals(0L, ZeekrTurn.secondsLeft(guidance(5), 11_000_000_000L))
        assertEquals(0L, ZeekrTurn.secondsLeft(guidance(-1), 11_000_000_000L))
        assertEquals(0L, ZeekrTurn.metersLeft(guidance(-1)))
    }
}
