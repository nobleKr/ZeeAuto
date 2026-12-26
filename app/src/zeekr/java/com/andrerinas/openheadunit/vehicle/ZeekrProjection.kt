package com.andrerinas.openheadunit.vehicle

import android.content.Context
import android.os.SystemClock
import com.andrerinas.openheadunit.utils.AppLog
import java.lang.reflect.Proxy

/**
 * Tells the car that a map is on its dashboard or HUD, and reads whether the car wants one there. Adapted
 * from ZeePlay's ZeekrDimProjection and ZeekrHudArMode. Every value is only read, never set.
 */
internal object ZeekrProjection {
    const val DASHBOARD = 2
    const val HUD = 65282

    private const val DIM = "com.ecarx.xui.adaptapi.diminteraction.DimInteraction"
    private const val DASHBOARD_LAYOUT = 688001280
    private const val LAYOUT_CENTRE = 1
    private const val HUD_NAVIGATION = 654508800
    private const val HUD_AR_MODE = 654443008
    private const val HUD_AR = 2
    private const val ANSWER_WAIT_MS = 3_000L

    @Volatile private var hudAnswer: Boolean? = null
    private var watching = false
    private var askedAt = 0L

    /** Whether the driver chose the dashboard layout with the map in the middle. */
    fun centreLayout(context: Context): Boolean = ZeekrCar.value(context, DASHBOARD_LAYOUT) == LAYOUT_CENTRE

    fun hudAr(context: Context): Boolean = ZeekrCar.value(context, HUD_AR_MODE) == HUD_AR

    /**
     * Whether the car lets navigation onto the HUD: its refusal first, then its "navigation on the HUD"
     * setting. A car that has told neither is asked, and shows nothing until it answers or the wait ends.
     */
    fun hudAllowed(context: Context): Boolean {
        watch(context)
        if (hudAnswer == false) return false
        when (ZeekrCar.value(context, HUD_NAVIGATION)) {
            1 -> return true
            0 -> return false
        }
        if (hudAnswer == true) return true
        val now = SystemClock.elapsedRealtime()
        if (askedAt == 0L) {
            askedAt = now
            notify(context, HUD)
        }
        return now - askedAt >= ANSWER_WAIT_MS
    }

    fun notify(context: Context, action: Int): Boolean {
        val dim = ZeekrCar.dim(context) ?: return false
        val sent = ZeekrCar.attempt("projection status") {
            val type = Class.forName("$DIM\$IProjectScreenInfo")
            val info = ZeekrNavigationOutput.getters(type, mapOf("getAction" to action, "getItem" to 0))
            dim.javaClass.getMethod("dimProjectionScreenRequest", type).invoke(dim, info)
            true
        } ?: false
        AppLog.i("ZeekrProjection: told the car about the ${if (action == HUD) "HUD" else "dashboard"} map, sent=$sent")
        return sent
    }

    private fun watch(context: Context) {
        if (watching) return
        val dim = ZeekrCar.dim(context) ?: return
        watching = true
        ZeekrCar.attempt("projection states") {
            val type = Class.forName("$DIM\$IDimProjectionScreenCallback")
            val callback = Proxy.newProxyInstance(type.classLoader, arrayOf(type)) { proxy, method, args ->
                if (method.name == "onProjectionScreenStateChange") onState((args?.getOrNull(0) as? Int) ?: -1)
                ZeekrNavigationOutput.objectMethod(proxy, method, args)
            }
            dim.javaClass.getMethod("registerProjectionScreenEventCallback", type).invoke(dim, callback)
        }
    }

    private fun onState(state: Int) {
        hudState(state)?.let { hudAnswer = it }
        AppLog.i("ZeekrProjection: the car reported state $state, HUD allowed=$hudAnswer")
    }

    /** What a reported state says about the HUD, or null when it is about something else. */
    internal fun hudState(state: Int): Boolean? = when (state) {
        65281, 65282 -> true
        65280, 65283 -> false
        else -> null
    }
}
