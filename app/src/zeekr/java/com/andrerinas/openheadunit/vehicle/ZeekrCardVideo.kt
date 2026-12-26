package com.andrerinas.openheadunit.vehicle

import android.content.Context
import android.view.Surface
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.decoder.VideoDecoder
import com.andrerinas.openheadunit.hud.ClusterMapScreen
import com.andrerinas.openheadunit.utils.AppLog
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/**
 * A second decoder of the dashboard stream, for the card on the centre screen, so the dashboard keeps its own.
 *
 * It can only begin at a key picture, which the phone may take a minute to send. Until then nothing is fed:
 * DiAuto's decoder gives up for the session after a few starts without a picture.
 */
internal object ZeekrCardVideo {
    private const val MAX_WAITING = 30
    private val worker = Executors.newSingleThreadExecutor { task -> Thread(task, "zeekr-card").apply { isDaemon = true } }
    private val waiting = AtomicInteger()

    /** The stream's parameters, which the phone need not repeat before every key picture. */
    @Volatile private var config: ByteArray? = null
    @Volatile private var decoder: VideoDecoder? = null
    @Volatile private var begun = false

    /** The transport's thread: copies, never waits. */
    fun onFrame(data: ByteArray, offset: Int, size: Int) {
        val kind = ZeekrH264.kind(data, offset, size)
        if (kind == ZeekrH264.Kind.CONFIG || kind == ZeekrH264.Kind.CONFIG_AND_KEY) config = data.copyOfRange(offset, offset + size)
        val target = decoder ?: return
        if (!begun) {
            when (kind) {
                ZeekrH264.Kind.CONFIG_AND_KEY -> Unit
                ZeekrH264.Kind.KEY -> feed(target, config ?: return)
                else -> return
            }
            begun = true
            AppLog.i("ZeekrCardVideo: a key picture came, decoding")
        }
        if (waiting.get() >= MAX_WAITING) {
            // Later pictures build on a lost one: wait for the next key picture and keep the last one shown.
            begun = false
            AppLog.w("ZeekrCardVideo: the decoder fell behind; waiting for a key picture")
            return
        }
        feed(target, data.copyOfRange(offset, offset + size))
    }

    private fun feed(target: VideoDecoder, frame: ByteArray) {
        waiting.incrementAndGet()
        worker.execute {
            try {
                if (decoder === target) target.decode(frame, 0, frame.size, false, VideoDecoder.CodecType.H264.settingsValue)
            } catch (error: RuntimeException) {
                AppLog.w("ZeekrCardVideo: decoding failed (${error.javaClass.simpleName})")
            } finally {
                waiting.decrementAndGet()
            }
        }
    }

    /** [firstPicture] is called on the decoder's thread. */
    fun start(context: Context, surface: Surface, firstPicture: () -> Unit) {
        val next = VideoDecoder(App.provide(context).settings)
        next.onFirstFrameListener = firstPicture
        next.setSurface(surface)
        begun = false
        decoder = next
        ClusterMapScreen.requestKeyframe(context)
    }

    /** [released] is called when nothing draws on the surface any more. */
    fun stop(released: () -> Unit) {
        val ending = decoder
        decoder = null
        begun = false
        ending?.onFirstFrameListener = null
        worker.execute {
            runCatching { ending?.stop("map card closed") }
            released()
        }
    }

    fun onSessionEnded() { config = null }
}
