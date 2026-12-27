package com.andrerinas.openheadunit.vehicle

import android.content.Context
import android.os.SystemClock
import com.andrerinas.openheadunit.hud.BydGuidance
import com.andrerinas.openheadunit.utils.AppLog
import java.lang.reflect.Method
import java.lang.reflect.Proxy

/**
 * Sends the next turn, its distance and street, and the route's time and distance left to the Zeekr's
 * dashboard and HUD. Adapted from ZeePlay's ZeekrEcarxHudOutput and ZeekrEcarxGuidanceStatus.
 *
 * Called about once a second on one thread. Street names are never logged.
 */
internal class ZeekrNavigationOutput(private val context: Context) {
    private class Navigation(val target: Any, val infoType: Class<*>, val update: Method, val etaType: Class<*>?,
                             val updateEta: Method?, val laneType: Class<*>?, val updateLanes: Method?,
                             val started: Method, val stopped: Method)

    @Volatile private var navigation: Navigation? = null
    private var watching = false
    private var guiding = false
    private var guidingSince = 0L
    private var announced = false
    private var stateTold = false
    private var lastHud: String? = null
    private var lastTurn = -1
    private var lastSecond = -1
    private val settings = ZeekrSettings(context)

    /** The lane pictures on the dashboard, and the connection they went through. */
    private var lastLanes = emptyList<Int>()
    private var lanesOn: Navigation? = null

    fun update(guidance: BydGuidance?) {
        current = guidance
        if (guidance == null) stop() else render(guidance)
    }

    private fun render(guidance: BydGuidance) {
        val now = SystemClock.elapsedRealtime()
        if (!guiding) {
            guiding = true
            guidingSince = now
            lastTurn = -1
            lastHud = null
            navigation()?.let { n -> ZeekrCar.attempt("guidance start") { n.started.invoke(n.target) } }
        }
        val seconds = ZeekrTurn.secondsLeft(guidance, System.nanoTime())
        val meters = ZeekrTurn.metersLeft(guidance)
        val turn = ZeekrTurn.dashboard(guidance.clusterIcon, guidance.roundaboutExit)
        val distance = guidance.distanceMeters.coerceAtLeast(0)
        navigation()?.let { n ->
            ZeekrCar.attempt("dashboard turn") {
                n.update.invoke(n.target, getters(n.infoType, mapOf(
                    "getNavigationTurnId" to turn,
                    "getNavigationTurnSVG" to "",
                    "getNextGuidancePointName" to guidance.road,
                    "getDistanceToNextGuidancePoint" to distance.toLong(),
                    "getNavigationStatus" to 0,
                    "getETA" to seconds,
                    "getDistanceToDestination" to meters,
                    "getSecondTurnId" to ZeekrTurn.second(guidance.secondIcon),
                    "getSecondPointName" to guidance.secondRoad,
                )))
            }
            if (seconds > 0 && n.updateEta != null && n.etaType != null) ZeekrCar.attempt("dashboard arrival") {
                n.updateEta.invoke(n.target, getters(n.etaType, mapOf(
                    "getRemainTime" to seconds.toInt(),
                    "getArriveTime" to System.currentTimeMillis() + seconds * 1000L,
                    "getRemainDist" to meters.toInt(),
                )))
            }
        }
        showLanes(if (settings.lanes) ZeekrLanes.pictures(guidance) else emptyList())
        val hud = ZeekrHudMessages.turn(ZeekrTurn.hud(guidance.clusterIcon), distance, guidance.road, seconds, meters,
            ZeekrTurn.hudExit(guidance.clusterIcon, guidance.roundaboutExit), ZeekrTurn.hud(guidance.secondIcon))
        if (hud != lastHud && ZeekrCar.send(context, ZeekrHudMessages.TURN, hud)) lastHud = hud
        // The HUD takes the arrival time when navigation starts on it, so the first turn goes out before
        // that, with the time left if the phone sends it soon enough.
        if (!announced && (seconds > 0 || now - guidingSince >= ANNOUNCE_WAIT_MS)) {
            announced = ZeekrCar.send(context, ZeekrHudMessages.GUIDANCE_STATUS, ZeekrHudMessages.guidanceStatus(true))
            if (announced) AppLog.i("ZeekrNavigation: the HUD was told that guidance runs, time left known=${seconds > 0}")
        }
        val second = ZeekrTurn.second(guidance.secondIcon)
        if (settings.navigationState != stateTold && announced) tellState(settings.navigationState)
        if (turn != lastTurn || second != lastSecond) {
            lastTurn = turn
            lastSecond = second
            AppLog.i("ZeekrNavigation: turn icon=${guidance.clusterIcon} exit=${guidance.roundaboutExit} " +
                "sent as $turn in $distance m, then $second, dashboard connected=${navigation != null}")
        }
    }

    private fun stop() {
        if (!guiding && !announced && !stateTold) return
        if (guiding) {
            guiding = false
            showLanes(emptyList())
            navigation?.let { n -> ZeekrCar.attempt("guidance stop") { n.stopped.invoke(n.target) } }
            AppLog.i("ZeekrNavigation: guidance ended")
        }
        if (stateTold) tellState(false)
        // Tried again at the next call when the car did not take it: a stuck status keeps the HUD in navigation.
        if (announced && ZeekrCar.send(context, ZeekrHudMessages.GUIDANCE_STATUS, ZeekrHudMessages.guidanceStatus(false))) {
            announced = false
        }
    }

    private fun tellState(started: Boolean) {
        val state = if (started) ZeekrHudMessages.STARTED else ZeekrHudMessages.STOPPED
        if (!ZeekrCar.send(context, ZeekrHudMessages.STATE, ZeekrHudMessages.state(state))) return
        stateTold = started
        AppLog.i("ZeekrNavigation: navigation state $state sent")
    }

    /** Sent when they change. No lanes take the old ones away, as in the stock navigation. */
    private fun showLanes(pictures: List<Int>) {
        val n = navigation ?: return
        if (lanesOn !== n) {
            lanesOn = n
            lastLanes = emptyList()
        }
        val type = n.laneType ?: return
        val send = n.updateLanes ?: return
        if (pictures == lastLanes) return
        val lanes = if (pictures.isEmpty()) null else java.lang.reflect.Array.newInstance(type, pictures.size).also { array ->
            pictures.forEachIndexed { index, picture ->
                java.lang.reflect.Array.set(array, index, getters(type, mapOf("getLaneNumber" to index, "getLaneBackIconId" to picture)))
            }
        }
        ZeekrCar.attempt("dashboard lanes") {
            send.invoke(n.target, *arrayOf<Any?>(lanes))
            lastLanes = pictures
            AppLog.i("ZeekrNavigation: lanes $pictures")
        }
    }

    private fun navigation(): Navigation? {
        navigation?.let { return it }
        val dim = ZeekrCar.dim(context) ?: return null
        connect(dim)
        navigation = ZeekrCar.attempt("INaviInteraction") {
            val target = dim.javaClass.getMethod("getNaviInteraction").invoke(dim) ?: return@attempt null
            val type = Class.forName(NAVI)
            val info = Class.forName("$NAVI\$INavigationInfo")
            val eta = runCatching { Class.forName("$NAVI\$IEtaInfo") }.getOrNull()
            val lane = runCatching { Class.forName("$NAVI\$ILaneInfo") }.getOrNull()
            Navigation(target, info, type.getMethod("updateNavigationInfo", info), eta,
                eta?.let { runCatching { type.getMethod("updateETAInfo", it) }.getOrNull() }, lane,
                lane?.let { runCatching { type.getMethod("updateLaneInfo", java.lang.reflect.Array.newInstance(it, 0).javaClass) }.getOrNull() },
                type.getMethod("notifyTurnByTurnStarted"), type.getMethod("notifyTurnByTurnStopped"))
        }
        navigation?.let { n ->
            AppLog.i("ZeekrNavigation: connected to the dashboard, arrival time supported=${n.updateEta != null}, lanes supported=${n.updateLanes != null}")
            // The service came up, or came back, in the middle of a route.
            if (guiding) ZeekrCar.attempt("guidance start") { n.started.invoke(n.target) }
        }
        return navigation
    }

    private fun connect(dim: Any) {
        if (watching) return
        watching = true
        ZeekrCar.attempt("dashboard connection") {
            val type = Class.forName("com.ecarx.xui.adaptapi.binder.IConnectable\$IConnectWatcher")
            val watcher = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
                if (method.name == "onDisConnected") navigation = null // looked up again at the next guidance
                objectMethod(proxy, method, args)
            }
            val dimType = dim.javaClass
            dimType.getMethod("registerConnectWatcher", type).invoke(dim, watcher)
            dimType.getMethod("connect").invoke(dim)
        }
    }

    companion object {
        private const val NAVI = "com.ecarx.xui.adaptapi.diminteraction.INaviInteraction"
        private const val ANNOUNCE_WAIT_MS = 3_000L

        /** The guidance the car is showing now, or null. */
        @Volatile var current: BydGuidance? = null
            private set

        /** An object of the car's [type] that answers its getters from [values] and has nothing else to say. */
        internal fun getters(type: Class<*>, values: Map<String, Any>): Any =
            Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
                values[method.name] ?: objectMethod(proxy, method, args) ?: empty(method.returnType)
            }

        internal fun objectMethod(proxy: Any, method: Method, args: Array<out Any?>?): Any? = when (method.name) {
            "hashCode" -> System.identityHashCode(proxy)
            "equals" -> proxy === args?.getOrNull(0)
            "toString" -> "ZeeAuto"
            else -> null
        }

        private fun empty(type: Class<*>): Any? = when (type) {
            java.lang.Boolean.TYPE -> false
            java.lang.Integer.TYPE -> 0
            java.lang.Long.TYPE -> 0L
            java.lang.Float.TYPE -> 0f
            java.lang.Double.TYPE -> 0.0
            java.lang.Short.TYPE -> 0.toShort()
            java.lang.Byte.TYPE -> 0.toByte()
            java.lang.Character.TYPE -> '\u0000'
            String::class.java -> ""
            else -> if (type.isArray) java.lang.reflect.Array.newInstance(type.componentType!!, 0) else null
        }
    }
}
