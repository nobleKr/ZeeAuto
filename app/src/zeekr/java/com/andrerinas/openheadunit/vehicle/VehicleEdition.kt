package com.andrerinas.openheadunit.vehicle

import android.content.Context
import com.andrerinas.openheadunit.hud.BydGuidance

/** What ZeeAuto adds for the Zeekr 001. The same names exist, empty, in the standard edition. */
internal object VehicleEdition {
    const val DASHBOARD_DEFAULT = true

    fun systemNight(context: Context): Boolean? = ZeekrNight.read(context)

    fun watchSystemNight(context: Context, changed: () -> Unit): (() -> Unit)? = ZeekrNight.watch(context, changed)

    fun navigationOutputName(): String? = "the car's dashboard and HUD (ECARX)".takeIf { ZeekrCar.present }

    fun navigationOutput(context: Context): ((BydGuidance?) -> Unit)? =
        if (ZeekrCar.present) ZeekrNavigationOutput(context)::update else null

    val clusterMap: VehicleClusterMap? = ZeekrClusterMap
}
