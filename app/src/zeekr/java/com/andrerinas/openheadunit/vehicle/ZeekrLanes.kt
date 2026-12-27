package com.andrerinas.openheadunit.vehicle

import com.andrerinas.openheadunit.hud.BydGuidance
import com.andrerinas.openheadunit.hud.GuidanceLane
import com.andrerinas.openheadunit.vehicle.ZeekrLanes.Arrow.AHEAD
import com.andrerinas.openheadunit.vehicle.ZeekrLanes.Arrow.LEFT
import com.andrerinas.openheadunit.vehicle.ZeekrLanes.Arrow.LEFT_U_TURN
import com.andrerinas.openheadunit.vehicle.ZeekrLanes.Arrow.RIGHT
import com.andrerinas.openheadunit.vehicle.ZeekrLanes.Arrow.RIGHT_U_TURN

/**
 * The numbers of the dashboard's own lane pictures. There is one for every mix of arrows the car knows, and
 * one more for each arrow of it that can be the recommended one. The numbers are those the stock navigation
 * sends. When one lane has no picture, no lanes are shown at all: a missing or wrong one would shift the
 * others and could send the driver into the wrong lane. Pure, so it is tested.
 */
internal object ZeekrLanes {
    enum class Arrow { AHEAD, LEFT, RIGHT, LEFT_U_TURN, RIGHT_U_TURN }

    /** The car has room for this many. */
    private const val MOST = 8

    private class Picture(val plain: Int, vararg recommended: Pair<Arrow, Int>) {
        val recommended = recommended.toMap()
    }

    private val PICTURES: Map<Set<Arrow>, Picture> = mapOf(
        setOf(AHEAD) to Picture(0, AHEAD to 15),
        setOf(LEFT) to Picture(1, LEFT to 16),
        setOf(AHEAD, LEFT) to Picture(2, AHEAD to 30, LEFT to 31),
        setOf(RIGHT) to Picture(3, RIGHT to 18),
        setOf(AHEAD, RIGHT) to Picture(4, AHEAD to 32, RIGHT to 33),
        setOf(LEFT_U_TURN) to Picture(5, LEFT_U_TURN to 20),
        setOf(LEFT, RIGHT) to Picture(6, LEFT to 34, RIGHT to 35),
        setOf(AHEAD, LEFT, RIGHT) to Picture(7, AHEAD to 36, LEFT to 37, RIGHT to 38),
        setOf(RIGHT_U_TURN) to Picture(8, RIGHT_U_TURN to 23),
        setOf(AHEAD, LEFT_U_TURN) to Picture(9, AHEAD to 39, LEFT_U_TURN to 40),
        setOf(AHEAD, RIGHT_U_TURN) to Picture(10, AHEAD to 41, RIGHT_U_TURN to 42),
        setOf(LEFT, LEFT_U_TURN) to Picture(11, LEFT to 43, LEFT_U_TURN to 44),
        setOf(RIGHT, RIGHT_U_TURN) to Picture(12, RIGHT to 45, RIGHT_U_TURN to 46),
        setOf(AHEAD, LEFT, LEFT_U_TURN) to Picture(49, AHEAD to 71, LEFT to 72, LEFT_U_TURN to 73),
        setOf(RIGHT, LEFT_U_TURN) to Picture(50, RIGHT to 74, LEFT_U_TURN to 75),
        setOf(LEFT, RIGHT, LEFT_U_TURN) to Picture(51, LEFT to 76, RIGHT to 77, LEFT_U_TURN to 78),
        setOf(AHEAD, RIGHT, LEFT_U_TURN) to Picture(52, AHEAD to 79, RIGHT to 80, LEFT_U_TURN to 81),
        setOf(LEFT, RIGHT_U_TURN) to Picture(53, LEFT to 82, RIGHT_U_TURN to 83),
    )

    /** The pictures from left to right, or an empty list when there are no lanes to show. */
    fun pictures(guidance: BydGuidance): List<Int> {
        if (guidance.lanes.isEmpty() || guidance.lanes.size > MOST) return emptyList()
        return guidance.lanes.map { picture(it, guidance.clusterIcon) ?: return emptyList() }
    }

    private fun picture(lane: GuidanceLane, turn: Int): Int? {
        val arrows = lane.arrows.map { arrow(it) ?: return null }.toSet()
        val picture = PICTURES[arrows] ?: return null
        val recommended = lane.recommended.map { arrow(it) ?: return null }.toSet()
        if (recommended.isEmpty()) return picture.plain
        // The car marks one arrow of a lane: of several, the one of the next turn.
        val marked = recommended.singleOrNull() ?: ofTurn(turn)?.takeIf { it in recommended } ?: return null
        return picture.recommended[marked]
    }

    /** Android Auto's lane shapes. The car has no slight or sharp arrows. */
    private fun arrow(shape: Int): Arrow? = when (shape) {
        1 -> AHEAD
        2, 4, 6 -> LEFT
        3, 5, 7 -> RIGHT
        8 -> LEFT_U_TURN
        9 -> RIGHT_U_TURN
        else -> null
    }

    /** The arrow of a turn in the vocabulary of [BydGuidance.clusterIcon]. */
    private fun ofTurn(icon: Int): Arrow? = when (icon) {
        2, 4, 6 -> LEFT
        3, 5, 7 -> RIGHT
        8 -> LEFT_U_TURN
        9 -> AHEAD
        19 -> RIGHT_U_TURN
        else -> null
    }
}
