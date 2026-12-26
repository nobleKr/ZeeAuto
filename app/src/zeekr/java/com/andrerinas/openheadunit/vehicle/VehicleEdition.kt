package com.andrerinas.openheadunit.vehicle

import android.app.Activity
import android.content.Context
import com.andrerinas.openheadunit.R
import com.andrerinas.openheadunit.aap.protocol.proto.MediaPlayback
import com.andrerinas.openheadunit.hud.BydGuidance

/** What ZeeAuto adds for the Zeekr 001. The same names exist, empty, in the standard edition. */
internal object VehicleEdition {
    const val DASHBOARD_DEFAULT = true
    const val KEEPS_CAR_BARS = true
    const val BUTTON_RADIUS_DP = 14

    fun systemNight(context: Context): Boolean? = ZeekrNight.read(context)

    fun watchSystemNight(context: Context, changed: () -> Unit): (() -> Unit)? = ZeekrNight.watch(context, changed)

    fun navigationOutputName(): String? = "the car's dashboard and HUD (ECARX)".takeIf { ZeekrCar.present }

    fun navigationOutput(context: Context): ((BydGuidance?) -> Unit)? =
        if (ZeekrCar.present) ZeekrNavigationOutput(context)::update else null

    val clusterMap: VehicleClusterMap? = ZeekrClusterMap

    val dashboardMirror: ((ByteArray, Int, Int) -> Unit)? = ZeekrCardVideo::onFrame

    fun onPhone(address: String) = ZeekrMusicLink.onPhone(address)

    fun onSessionStarted(context: Context, press: (Int) -> Unit) {
        ZeekrMedia.start(context, press)
        ZeekrMusicLink.start(context)
    }

    fun onSessionEnded(context: Context) {
        ZeekrMedia.stop()
        ZeekrCardVideo.onSessionEnded()
        ZeekrMusicLink.stop(context)
    }

    fun onTrack(meta: MediaPlayback.MediaMetaData) = ZeekrMedia.onTrack(meta)

    fun onPlayback(playing: Boolean, positionMillis: Long?, app: String?) = ZeekrMedia.onPlayback(playing, positionMillis, app)

    val settingsTitle: Int? = R.string.zeekr_settings
    fun settingsSummary(context: Context): String = context.getString(R.string.zeekr_settings_summary)
    fun openSettings(activity: Activity) = ZeekrSettingsDialog.show(activity)

    fun styleBars(window: android.view.Window, root: android.view.View) = ZeekrBars.style(window, root)
}
