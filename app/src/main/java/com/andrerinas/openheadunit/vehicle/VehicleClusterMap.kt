package com.andrerinas.openheadunit.vehicle

import android.content.Context
import android.view.Display
import com.andrerinas.openheadunit.hud.ClusterMapConfig
import com.andrerinas.openheadunit.utils.Settings

/** An edition's own dashboard map, used in place of the BYD one. Main thread, except [display] and [profile]. */
internal interface VehicleClusterMap {
    fun display(context: Context): Display?
    fun profile(context: Context, settings: Settings): ClusterMapConfig.Profile
    fun show(context: Context)
    fun onScreenHidden()
    fun dismiss()
}
