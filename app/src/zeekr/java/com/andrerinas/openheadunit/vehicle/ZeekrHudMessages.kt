package com.andrerinas.openheadunit.vehicle

/**
 * The messages about navigation the HUD listens for: that it is running, its state, and the next turn. The car's receiver
 * expects every field, so those Android Auto has no value for stay at zero, as the stock navigation leaves them:
 * the distance to the second turn is one, and the angle of a roundabout's exit another, as the car's meaning of
 * it is not known.
 */
internal object ZeekrHudMessages {
    const val GUIDANCE_STATUS = 1342245632
    const val TURN = 1342243328

    /** The state under its own number, with the values the stock navigation sends when guidance starts and is stopped. */
    const val STATE = 1342243840
    const val STARTED = 7
    const val STOPPED = 9
    private const val ROUTE_NAME = "zeeauto"

    fun guidanceStatus(active: Boolean): String = obj(
        "isValidate" to "false",
        "vGuidanceStatus" to number(if (active) 1 else 0),
        "vGuidanceStatusType" to number(0),
        "vMemoryRouteFlag" to number(0),
        "vMileageDist" to number(0),
        "vNaviId" to text(ROUTE_NAME),
        "vParentRouteUuid" to number(0),
        "vReasonCode" to number(0),
        "vRouteUuid" to number(1),
        "vStraightDist" to number(0),
    )

    fun state(value: Int): String = number(value)

    fun turn(turn: Int, meters: Int, road: String, secondsLeft: Long, metersLeft: Long, exit: Int = 0, second: Int = 0): String = obj(
        "isValidate" to "false",
        "vChargeStationRemain" to obj("isValidate" to "false"),
        "vCrossOutCntSeN" to number(exit),
        "vCurLinkIdxSeN" to number(0),
        "vCurLinkSpeed" to number(0),
        "vCurSegIdxSeN" to number(0),
        "vCurrRoadNameNavingSeN" to text(road),
        "vFirstTurn" to number(turn),
        "vFirstTurnDis" to number(meters),
        "vLinkRemainDistSeN" to number(0),
        "vPathIDSeN" to number(0),
        "vRoadLevelForNavingSeN" to number(0),
        "vRoundaboutOutAngle" to number(0),
        "vRouteRemain" to obj("isValidate" to "true", "vRemainDist" to number(metersLeft), "vRemainTime" to number(secondsLeft)),
        "vSecondTurn" to number(second),
        "vSecondTurnDis" to number(0),
        "vViaRemain" to obj("isValidate" to "false"),
    )

    private fun obj(vararg fields: Pair<String, String>) =
        fields.joinToString(",", "{", "}") { (name, value) -> "\"$name\":$value" }

    private fun number(value: Number) = "{\"value\":$value}"
    private fun text(value: String) = "{\"isValidate\":true,\"value\":\"${escape(value)}\"}"

    private fun escape(value: String) = buildString {
        for (c in value) when {
            c == '\\' || c == '"' -> append('\\').append(c)
            c < ' ' -> append("\\u%04x".format(c.code))
            else -> append(c)
        }
    }
}
