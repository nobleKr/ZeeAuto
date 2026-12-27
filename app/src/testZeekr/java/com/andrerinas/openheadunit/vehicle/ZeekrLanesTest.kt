package com.andrerinas.openheadunit.vehicle

import com.andrerinas.openheadunit.hud.BydGuidance
import com.andrerinas.openheadunit.hud.GuidanceLane
import org.junit.Assert.assertEquals
import org.junit.Test

class ZeekrLanesTest {
    private fun pictures(turn: Int, vararg lanes: GuidanceLane) =
        ZeekrLanes.pictures(BydGuidance(turn, 0, 0, 0, 100, "", lanes = lanes.toList()))

    private fun lane(vararg arrows: Int, recommended: List<Int> = emptyList()) = GuidanceLane(arrows.toList(), recommended)

    @Test fun lanesKeepTheirOrderAndTheirRecommendedArrow() {
        // Left turn: the left lane is the one to take, then ahead, then ahead or right.
        assertEquals(listOf(16, 0, 4), pictures(2, lane(4, recommended = listOf(4)), lane(1), lane(1, 5)))
        assertEquals(listOf(1, 32), pictures(9, lane(4), lane(1, 5, recommended = listOf(1))))
    }

    @Test fun slightAndSharpArrowsAreTheCarsLeftAndRight() {
        assertEquals(listOf(1, 1, 1, 3, 3, 3, 5, 8), pictures(9, lane(2), lane(4), lane(6), lane(3), lane(5), lane(7), lane(8), lane(9)))
        assertEquals(listOf(1), pictures(9, lane(2, 4)))
    }

    @Test fun ofSeveralRecommendedArrowsTheTurnDecides() {
        val both = lane(1, 4, recommended = listOf(1, 4))
        assertEquals(listOf(31), pictures(2, both))
        assertEquals(listOf(30), pictures(9, both))
        assertEquals(emptyList<Int>(), pictures(3, both))
    }

    @Test fun oneLaneTheCarCannotDrawHidesThemAll() {
        for (strange in listOf(lane(), lane(0), lane(10), lane(1, 0), lane(1, 4, 5, 8), lane(4, recommended = listOf(5)))) {
            assertEquals(emptyList<Int>(), pictures(2, lane(1), strange))
        }
    }

    @Test fun moreLanesThanTheCarHasRoomForAreNotCut() {
        assertEquals(8, pictures(9, *Array(8) { lane(1) }).size)
        assertEquals(emptyList<Int>(), pictures(9, *Array(9) { lane(1) }))
        assertEquals(emptyList<Int>(), pictures(9))
    }

    /** Every lane has a picture of its own, also with an arrow marked. */
    @Test fun noTwoLanesShareAPicture() {
        val all = ArrayList<Int>()
        for (bits in 1 until 32) {
            val mix = listOf(1, 4, 5, 8, 9).filterIndexed { i, _ -> bits shr i and 1 == 1 }
            all += pictures(0, GuidanceLane(mix, emptyList()))
            for (marked in mix) all += pictures(0, GuidanceLane(mix, listOf(marked)))
        }
        assertEquals(18 + 35, all.size)
        assertEquals(all.size, all.toSet().size)
    }
}
