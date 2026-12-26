package com.andrerinas.openheadunit.vehicle

import android.content.Context

/** What ZeeAuto adds for the Zeekr 001. The same names exist, empty, in the standard edition. */
internal object VehicleEdition {
    fun systemNight(context: Context): Boolean? = ZeekrNight.read(context)

    fun watchSystemNight(context: Context, changed: () -> Unit): (() -> Unit)? = ZeekrNight.watch(context, changed)
}
