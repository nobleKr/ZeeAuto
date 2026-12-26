package com.andrerinas.openheadunit.vehicle

import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.utils.AppLog

/**
 * Optional, off by default: ends the car's own Bluetooth music link to the phone while Android Auto plays
 * over Wi-Fi, and connects it again afterwards. Calls and the pairing stay, and no car setting is changed.
 *
 * The idea is ZeePlay's CarMusicLinkDrop: a car that holds the music link may pause the phone's player when
 * another app takes the sound. Whether the Zeekr does that is not known. Main thread only.
 */
internal object ZeekrMusicLink {
    /** BluetoothProfile.A2DP_SINK and its state broadcast, hidden from the public SDK. */
    private const val MUSIC_SINK = 11
    private const val STATE_CHANGED = "android.bluetooth.a2dp-sink.profile.action.CONNECTION_STATE_CHANGED"
    private const val DROPPED = "dropped-music-link"
    private const val PHONE_FRESH_MS = 90_000L
    private const val RESTORE_DELAY_MS = 20_000L
    private const val MAX_DROPS = 5

    private val main = Handler(Looper.getMainLooper())
    @Volatile private var phone: Pair<String, Long>? = null
    private var session: String? = null
    private var drops = 0
    private var receiver: BroadcastReceiver? = null

    /** The phone that has just opened the wireless Android Auto channel. Any thread. */
    fun onPhone(address: String) { phone = address to SystemClock.elapsedRealtime() }

    fun start(context: Context) {
        val app = context.applicationContext
        if (session != null) return
        main.removeCallbacksAndMessages(null)
        val address = phone?.takeIf { SystemClock.elapsedRealtime() - it.second < PHONE_FRESH_MS }?.first
        if (!ZeekrSettings(app).dropBluetoothMusic || App.provide(app).settings.musicViaBluetooth || address == null) {
            restore(app)
            return
        }
        // Another phone's link is given back first; one is remembered at a time.
        if (dropped(app)?.equals(address, ignoreCase = true) == false) restore(app)
        session = address
        drops = 0
        val watcher = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) {
                @Suppress("DEPRECATION")
                val device = intent.getParcelableExtra<BluetoothDevice>(BluetoothDevice.EXTRA_DEVICE)
                if (intent.getIntExtra(BluetoothProfile.EXTRA_STATE, -1) == BluetoothProfile.STATE_CONNECTED &&
                    device?.address.equals(session, ignoreCase = true)) drop(app)
            }
        }
        // A system broadcast from the Bluetooth service.
        receiver = watcher.takeIf { runCatching { app.registerReceiver(watcher, IntentFilter(STATE_CHANGED)) }.isSuccess }
        drop(app)
    }

    fun stop(context: Context) {
        val app = context.applicationContext
        receiver?.let { runCatching { app.unregisterReceiver(it) } }
        receiver = null
        session = null
        // A wireless session that returns within seconds must not find the link up again.
        main.removeCallbacksAndMessages(null)
        if (dropped(app) != null) main.postDelayed({ restore(app) }, RESTORE_DELAY_MS)
    }

    /** Gives back a link that a killed app left dropped. */
    fun restoreIfIdle(context: Context) { if (session == null) restore(context.applicationContext) }

    private fun drop(context: Context) = withSink(context) { sink, adapter ->
        val address = session ?: return@withSink
        if (sink.connectedDevices.none { it.address.equals(address, ignoreCase = true) }) return@withSink
        if (++drops > MAX_DROPS) {
            if (drops == MAX_DROPS + 1) AppLog.w("ZeekrMusicLink: the car keeps reconnecting Bluetooth music; left alone for this session")
            return@withSink
        }
        // Noted before the call: a killed app must still give the link back.
        if (!prefs(context).edit().putString(DROPPED, address).commit()) return@withSink
        val done = call(sink, "disconnect", adapter.getRemoteDevice(address))
        if (!done) prefs(context).edit().remove(DROPPED).apply()
        AppLog.i("ZeekrMusicLink: Bluetooth music link dropped for the session=$done")
    }

    private fun restore(context: Context) {
        val address = dropped(context) ?: return
        withSink(context) { sink, adapter ->
            if (session != null || !adapter.isEnabled) return@withSink
            val device = adapter.getRemoteDevice(address)
            val done = device.bondState != BluetoothDevice.BOND_BONDED ||
                sink.connectedDevices.any { it.address.equals(address, ignoreCase = true) } || call(sink, "connect", device)
            if (done) prefs(context).edit().remove(DROPPED).apply()
            AppLog.i("ZeekrMusicLink: Bluetooth music link given back=$done")
        }
    }

    private fun call(sink: BluetoothProfile, method: String, device: BluetoothDevice): Boolean = ZeekrCar.attempt("Bluetooth music $method") {
        sink.javaClass.getMethod(method, BluetoothDevice::class.java).invoke(sink, device) as? Boolean
    } ?: false

    private fun withSink(context: Context, use: (BluetoothProfile, BluetoothAdapter) -> Unit) {
        val adapter = (context.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager)?.adapter ?: return
        val listener = object : BluetoothProfile.ServiceListener {
            override fun onServiceConnected(profile: Int, proxy: BluetoothProfile) {
                main.post {
                    ZeekrCar.attempt("Bluetooth music link") { use(proxy, adapter) }
                    runCatching { adapter.closeProfileProxy(MUSIC_SINK, proxy) }
                }
            }
            override fun onServiceDisconnected(profile: Int) = Unit
        }
        ZeekrCar.attempt("Bluetooth music profile") { adapter.getProfileProxy(context, listener, MUSIC_SINK) }
    }

    private fun prefs(context: Context) = context.getSharedPreferences("zeekr", Context.MODE_PRIVATE)
    private fun dropped(context: Context): String? = prefs(context).getString(DROPPED, null)
}
