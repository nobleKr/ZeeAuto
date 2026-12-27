package com.andrerinas.openheadunit.vehicle

import com.andrerinas.openheadunit.hud.BydGuidance

/**
 * The turn codes the car's own arrows read, as ZeePlay sends them. [BydGuidance.clusterIcon] is already in
 * the vocabulary they are built from (2 left, 3 right, 4/5 slight, 6/7 sharp, 8 U-turn, 9 straight,
 * 11/12 roundabout, 15 destination, 17/18 clockwise roundabout); [BydGuidance.gaodeIcon] is not.
 */
internal object ZeekrTurn {
    /** The dashboard's arrow, with the exit number of a roundabout where there is one. */
    fun dashboard(icon: Int, exit: Int): Int = when {
        exit in 1..10 && (icon == 11 || icon == 12) -> 120 + exit
        exit in 1..10 && (icon == 17 || icon == 18) -> 130 + exit
        icon in 0..20 -> 100 + icon
        else -> 100
    }

    /** The HUD's arrow. A roundabout's exit number goes in a field of its own, see [ZeekrHudMessages.turn]. */
    fun hud(icon: Int): Int = if (icon in 0..20) icon else 0

    /** The turn after the next one on the dashboard: without the 100 of [dashboard], and -1 for none, as 0 is an arrow. */
    fun second(icon: Int): Int = if (icon in 1..20) icon else -1

    /** The exit number for the HUD, 0 for none. */
    fun hudExit(icon: Int, exit: Int): Int = if (exit in 1..10 && icon in ROUNDABOUTS) exit else 0

    private val ROUNDABOUTS = listOf(11, 12, 17, 18)

    /** Seconds left now, counted down from when the phone said it; 0 when the phone gave none. */
    fun secondsLeft(guidance: BydGuidance, nowNs: Long): Long {
        if (guidance.remainingSeconds < 0) return 0
        return (guidance.remainingSeconds - ((nowNs - guidance.updatedNs) / 1_000_000_000L).coerceAtLeast(0)).coerceAtLeast(0)
    }

    fun metersLeft(guidance: BydGuidance): Long = guidance.remainingMeters.coerceAtLeast(0).toLong()
}
