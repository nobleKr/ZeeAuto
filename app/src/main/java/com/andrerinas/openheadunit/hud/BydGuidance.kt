package com.andrerinas.openheadunit.hud

/** Complete immutable snapshot shared by the Android Auto input and BYD outputs. */
internal data class BydGuidance(
    val clusterIcon: Int,
    val gaodeIcon: Int,
    val hudArrow: Int,
    val roundaboutExit: Int,
    val distanceMeters: Int,
    val road: String,
    val remainingMeters: Int = -1,
    val remainingSeconds: Int = -1,
    val updatedNs: Long = System.nanoTime(),
    /** The turn after this one in the vocabulary of [clusterIcon], or -1 when the phone named none, and its street. */
    val secondIcon: Int = -1,
    val secondRoad: String = "",
    /** The lanes before the next turn from left to right, or none. */
    val lanes: List<GuidanceLane> = emptyList(),
)

/** One lane: its arrows and the recommended ones among them, as Android Auto's lane shape numbers. */
internal data class GuidanceLane(val arrows: List<Int>, val recommended: List<Int>)
