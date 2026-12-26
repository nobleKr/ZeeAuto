package com.andrerinas.openheadunit.vehicle

import android.app.Activity
import android.content.Context
import com.andrerinas.openheadunit.aap.protocol.proto.MediaPlayback
import com.andrerinas.openheadunit.hud.BydGuidance

/** What an edition adds for its car. The standard edition adds nothing; its behavior stays DiAuto's. */
@Suppress("UNUSED_PARAMETER")
internal object VehicleEdition {
    /** Whether guidance and the dashboard map are on until the driver turns them off. */
    const val DASHBOARD_DEFAULT = false

    /** Whether the car's own bars stay on screen until the driver chooses otherwise. */
    const val KEEPS_CAR_BARS = false

    /** Corners of the buttons made in code, in dp. */
    const val BUTTON_RADIUS_DP = 16

    /** Day or night as the car's system names it, or null to work it out as usual. */
    fun systemNight(context: Context): Boolean? = null

    /** Calls [changed] on the main thread when [systemNight] may have changed. Returns how to stop, or null. */
    fun watchSystemNight(context: Context, changed: () -> Unit): (() -> Unit)? = null

    /** What this car's own guidance output is called in reports, or null when it has none. */
    fun navigationOutputName(): String? = null

    /** Takes each complete guidance, repeated every second, and null when there is none. */
    fun navigationOutput(context: Context): ((BydGuidance?) -> Unit)? = null

    /** This car's own dashboard map, or null for the BYD one. */
    val clusterMap: VehicleClusterMap? = null

    /** Also gets every frame of the dashboard stream (buffer, offset, size), valid only during the call. */
    val dashboardMirror: ((ByteArray, Int, Int) -> Unit)? = null

    /** A phone opened the wireless Android Auto channel. Any thread. */
    fun onPhone(address: String) = Unit

    /** A session is up; [press] sends one press of an Android key to the phone. May be called again. Main thread. */
    fun onSessionStarted(context: Context, press: (Int) -> Unit) = Unit
    fun onSessionEnded(context: Context) = Unit
    fun onTrack(meta: MediaPlayback.MediaMetaData) = Unit
    fun onPlayback(playing: Boolean, positionMillis: Long?, app: String?) = Unit

    /** The name of the edition's own settings, or null when it has none. */
    val settingsTitle: Int? = null
    fun settingsSummary(context: Context): String = ""
    fun openSettings(activity: Activity) = Unit

    /** Colours the car's visible bars over one of the app's screens, [root] being its content. */
    fun styleBars(window: android.view.Window, root: android.view.View) = Unit
}
