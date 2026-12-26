package com.andrerinas.openheadunit.vehicle

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.Handler
import android.os.Looper
import android.view.KeyEvent
import com.andrerinas.openheadunit.aap.protocol.proto.MediaPlayback
import java.util.concurrent.Executors

/** Keeps the car's media center in step with what Android Auto plays, for as long as a phone is connected. */
internal object ZeekrMedia {
    private const val MAX_ART = 720
    private val main = Handler(Looper.getMainLooper())
    private val decoder = Executors.newSingleThreadExecutor { task -> Thread(task, "zeekr-art").apply { isDaemon = true } }

    @Volatile private var source: ZeekrMediaSource? = null
    private var playing = NowPlaying()
    private var art: Bitmap? = null
    private var track: MediaPlayback.MediaMetaData? = null

    /** [press] sends one press of an Android key to the phone. */
    @Synchronized fun start(context: Context, press: (Int) -> Unit) {
        if (source != null || !ZeekrSettings(context).mediaCenter) return
        val app = context.applicationContext
        lateinit var created: ZeekrMediaSource
        created = ZeekrMediaSource(app, send = { button ->
            dispatchZeekrMediaCommand(main, { source === created }) {
                keyOf(button)?.let(press)
                true
            }
        })
        source = created
        created.update(playing, art)
        main.post { if (source === created) created.start() }
    }

    @Synchronized fun stop() {
        val ending = source
        source = null
        playing = NowPlaying()
        art = null
        track = null
        ending?.deactivate()
        ending?.let { main.post(it::close) }
    }

    @Synchronized fun onTrack(meta: MediaPlayback.MediaMetaData) {
        val previous = track
        track = meta
        val sameArt = previous != null && previous.albumArt == meta.albumArt
        playing = playing.copy(
            title = meta.song.takeIf { it.isNotBlank() },
            artist = meta.artist.takeIf { it.isNotBlank() },
            album = meta.album.takeIf { it.isNotBlank() },
            durationMillis = (meta.durationSeconds.toLong() and 0xffffffffL).takeIf { it > 0 }?.times(1000),
            // The position of another song says nothing about this one.
            elapsedMillis = playing.elapsedMillis.takeIf { previous?.song == meta.song && previous?.artist == meta.artist },
        )
        if (!sameArt) {
            art = null
            if (!meta.albumArt.isEmpty) decoder.execute {
                val decoded = decode(meta.albumArt.toByteArray())
                synchronized(this) {
                    if (track?.albumArt == meta.albumArt) {
                        art = decoded
                        source?.update(playing, art)
                    }
                }
            }
        }
        source?.update(playing, art)
    }

    @Synchronized fun onPlayback(isPlaying: Boolean, positionMillis: Long?, app: String?) {
        playing = playing.copy(playing = isPlaying, elapsedMillis = positionMillis ?: playing.elapsedMillis, sourceApp = app)
        source?.update(playing, art)
    }

    fun select(source: Int, display: Int): Boolean = this.source?.select(source, display) ?: false

    internal fun keyOf(button: Int): Int? = when (button) {
        MediaButton.PLAY -> KeyEvent.KEYCODE_MEDIA_PLAY
        MediaButton.PAUSE -> KeyEvent.KEYCODE_MEDIA_PAUSE
        MediaButton.NEXT -> KeyEvent.KEYCODE_MEDIA_NEXT
        MediaButton.PREVIOUS -> KeyEvent.KEYCODE_MEDIA_PREVIOUS
        else -> null
    }

    private fun decode(bytes: ByteArray): Bitmap? = try {
        val options = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)
        var sample = 1
        while (maxOf(options.outWidth, options.outHeight) / sample > MAX_ART) sample *= 2
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
    } catch (_: OutOfMemoryError) {
        null
    }
}
