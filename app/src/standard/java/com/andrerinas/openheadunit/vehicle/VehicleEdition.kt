package com.andrerinas.openheadunit.vehicle

import android.content.Context

/** What an edition adds for its car. The standard edition adds nothing; its behavior stays DiAuto's. */
@Suppress("UNUSED_PARAMETER")
internal object VehicleEdition {
    /** Day or night as the car's system names it, or null to work it out as usual. */
    fun systemNight(context: Context): Boolean? = null

    /** Calls [changed] on the main thread when [systemNight] may have changed. Returns how to stop, or null. */
    fun watchSystemNight(context: Context, changed: () -> Unit): (() -> Unit)? = null
}
