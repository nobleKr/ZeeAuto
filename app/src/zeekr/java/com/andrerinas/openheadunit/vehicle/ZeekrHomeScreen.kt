package com.andrerinas.openheadunit.vehicle

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Process

/** Whether the car's home screen is in front, from Android's usage events. Adapted from ZeePlay. One thread. */
internal class ZeekrHomeScreen(private val context: Context) {
    private var since = System.currentTimeMillis() - FIRST_LOOK_BACK_MS
    private var newestAt = 0L
    private var newest: String? = null
    private val home: Set<String> by lazy { homePackages() }

    fun inFront(): Boolean {
        val now = System.currentTimeMillis()
        val events = (context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager).queryEvents(since, now) ?: return false
        val event = UsageEvents.Event()
        while (events.hasNextEvent()) {
            events.getNextEvent(event)
            @Suppress("DEPRECATION")
            if (event.eventType == UsageEvents.Event.MOVE_TO_FOREGROUND && event.timeStamp >= newestAt) {
                newestAt = event.timeStamp
                newest = event.packageName
            }
        }
        // Events can arrive a little late.
        since = maxOf(since, now - OVERLAP_MS)
        return newest in home
    }

    private fun homePackages(): Set<String> {
        val intent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return context.packageManager.queryIntentActivities(intent, PackageManager.MATCH_ALL)
            .mapNotNull { it.activityInfo?.packageName }.filter { it != context.packageName && it != "com.android.settings" }.toSet()
    }

    companion object {
        private const val FIRST_LOOK_BACK_MS = 10 * 60_000L
        private const val OVERLAP_MS = 2_000L

        fun permitted(context: Context): Boolean {
            @Suppress("DEPRECATION")
            val mode = (context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager)
                .checkOpNoThrow(AppOpsManager.OPSTR_GET_USAGE_STATS, Process.myUid(), context.packageName)
            // By default the permission itself decides; a build signed with the car's key has it.
            return mode == AppOpsManager.MODE_ALLOWED || mode == AppOpsManager.MODE_DEFAULT &&
                context.checkCallingOrSelfPermission(android.Manifest.permission.PACKAGE_USAGE_STATS) == PackageManager.PERMISSION_GRANTED
        }
    }
}
