package com.andrerinas.openheadunit.vehicle

import android.app.Service
import android.content.Intent
import android.os.IBinder

/** How the car's media center finds the app and asks for it by name. Without a phone it answers no. From ZeePlay. */
class ZeekrMediaIntentService : Service() {
    private val endpoint = createZeekrSelectionEndpoint(ZeekrMedia::select)

    override fun onBind(intent: Intent?): IBinder = endpoint

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        zeekrSelection(intent?.getStringExtra("operation"), intent?.getStringExtra("operationData"), ZeekrMedia::select)
        stopSelf(startId)
        return START_NOT_STICKY
    }
}
