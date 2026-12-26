package com.andrerinas.openheadunit.connection

import android.app.Activity
import android.content.Context
import com.andrerinas.openheadunit.aap.SoftApCredentials

/** The standard edition has no car service for the hotspot; everything stays as it was. */
internal object CarHotspot {
    const val MANAGED = false
    val OTHER_INTERFACES = emptyList<String>()

    @Suppress("UNUSED_PARAMETER") fun read(context: Context): SoftApCredentials? = null
    @Suppress("UNUSED_PARAMETER") fun requestStart(context: Context) = CarHotspotStart.UNAVAILABLE
    @Suppress("UNUSED_PARAMETER") fun onAppResumed(activity: Activity) = Unit
    @Suppress("UNUSED_PARAMETER") fun withDetails(activity: Activity, next: () -> Unit) = next()
    fun describe(): String? = null
}
