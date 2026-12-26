package com.andrerinas.openheadunit.vehicle

import android.app.UiModeManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import androidx.core.content.ContextCompat
import com.andrerinas.openheadunit.utils.AppLog

/**
 * The car's own light or dark theme. ZeePlay found on the 001 that an activity's resources and its
 * configuration callbacks can hold the old theme, while the UI mode service matched every real switch.
 */
internal object ZeekrNight {
    private const val POLL_MS = 5_000L

    /** Null when the service names neither day nor night (automatic, custom, unreadable). */
    fun read(context: Context): Boolean? = runCatching {
        named((context.getSystemService(Context.UI_MODE_SERVICE) as UiModeManager).nightMode)
    }.getOrNull()

    fun named(mode: Int): Boolean? = when (mode) {
        UiModeManager.MODE_NIGHT_YES -> true
        UiModeManager.MODE_NIGHT_NO -> false
        else -> null
    }

    fun watch(context: Context, changed: () -> Unit): () -> Unit {
        val app = context.applicationContext
        val handler = Handler(Looper.getMainLooper())
        var last = read(app)
        AppLog.i("ZeekrNight: the car's theme is ${describe(last)}")
        fun check() {
            val now = read(app)
            if (now == last) return
            last = now
            AppLog.i("ZeekrNight: the car's theme changed to ${describe(now)}")
            changed()
        }
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = check()
        }
        val observer = object : ContentObserver(handler) {
            override fun onChange(selfChange: Boolean) = check()
        }
        // The broadcast and the setting are quick but not certain to come; the poll catches the rest.
        val poll = object : Runnable {
            override fun run() {
                check()
                handler.postDelayed(this, POLL_MS)
            }
        }
        runCatching {
            ContextCompat.registerReceiver(app, receiver, IntentFilter(Intent.ACTION_CONFIGURATION_CHANGED),
                ContextCompat.RECEIVER_NOT_EXPORTED)
        }
        runCatching { app.contentResolver.registerContentObserver(Settings.Secure.getUriFor("ui_night_mode"), false, observer) }
        handler.postDelayed(poll, POLL_MS)
        return {
            handler.removeCallbacks(poll)
            runCatching { app.unregisterReceiver(receiver) }
            runCatching { app.contentResolver.unregisterContentObserver(observer) }
        }
    }

    private fun describe(night: Boolean?) = when (night) {
        true -> "dark"
        false -> "light"
        null -> "not named; sunrise and sunset decide"
    }
}
