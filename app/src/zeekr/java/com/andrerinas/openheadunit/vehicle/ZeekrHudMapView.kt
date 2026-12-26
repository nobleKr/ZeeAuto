package com.andrerinas.openheadunit.vehicle

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.graphics.Shader
import android.view.View

/**
 * A small map around the car, cut out of a copy of the dashboard map and shown in the HUD window the stock
 * navigation uses. Black is not lit on the glass, so the land is made black and the edges fade; a light
 * map is inverted first. The colour handling is ZeePlay's.
 */
internal class ZeekrHudMapView(context: Context) : View(context) {
    private var window = ZeekrMapLayout.hudWindow(false)
    private var picture: Bitmap? = null
    private var light = false
    private val picturePaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val edgePaint = Paint()
    private val darkFilter = ColorMatrixColorFilter(darkMap())
    private val lightFilter = ColorMatrixColorFilter(lightMap())

    init { setBackgroundColor(Color.BLACK) }

    /** Takes the map from [frame], a copy of the whole video frame reduced [reduction] times. */
    fun update(frame: Bitmap, reduction: Int, ar: Boolean) {
        window = ZeekrMapLayout.hudWindow(ar)
        val crop = ZeekrMapLayout.hudCrop(window, reduction)
        val target = picture?.takeIf { it.width == window.map.width && it.height == window.map.height }
            ?: Bitmap.createBitmap(window.map.width, window.map.height, Bitmap.Config.ARGB_8888).also { picture = it }
        light = isLight(frame, crop, light)
        picturePaint.colorFilter = if (light) lightFilter else darkFilter
        Canvas(target).drawBitmap(frame, Rect(crop.left, crop.top, crop.right, crop.bottom),
            Rect(0, 0, target.width, target.height), picturePaint)
        invalidate()
    }

    fun clear() {
        picture = null
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val map = picture ?: return
        val sx = width.toFloat() / ZeekrMapLayout.HUD_WIDTH
        val sy = height.toFloat() / ZeekrMapLayout.HUD_HEIGHT
        val box = RectF(window.map.left * sx, window.map.top * sy, window.map.right * sx, window.map.bottom * sy)
        canvas.drawBitmap(map, null, box, null)
        val fade = FADE * sx
        edge(canvas, box.left, box.top, box.left + fade, box.bottom, box.left, 0f, box.left + fade, 0f)
        edge(canvas, box.right - fade, box.top, box.right, box.bottom, box.right, 0f, box.right - fade, 0f)
        edge(canvas, box.left, box.top, box.right, box.top + fade, 0f, box.top, 0f, box.top + fade)
        edge(canvas, box.left, box.bottom - fade, box.right, box.bottom, 0f, box.bottom, 0f, box.bottom - fade)
    }

    private fun edge(canvas: Canvas, l: Float, t: Float, r: Float, b: Float, x0: Float, y0: Float, x1: Float, y1: Float) {
        edgePaint.shader = LinearGradient(x0, y0, x1, y1, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
        canvas.drawRect(l, t, r, b, edgePaint)
    }

    companion object {
        private const val FADE = 16f
        private const val SAMPLES = 8
        private const val LIGHT_ABOVE = 150
        private const val DARK_BELOW = 105

        /** Whether the map is light, from a few points of it; [before] holds between the two thresholds. */
        internal fun isLight(frame: Bitmap, crop: ZeekrMapLayout.Box, before: Boolean): Boolean {
            var sum = 0
            for (i in 0 until SAMPLES) for (j in 0 until SAMPLES) {
                val c = frame.getPixel(crop.left + (2 * i + 1) * crop.width / (2 * SAMPLES),
                    crop.top + (2 * j + 1) * crop.height / (2 * SAMPLES))
                sum += (Color.red(c) * 54 + Color.green(c) * 183 + Color.blue(c) * 19) / 256
            }
            return decide(sum / (SAMPLES * SAMPLES), before)
        }

        internal fun decide(brightness: Int, before: Boolean) =
            if (before) brightness >= DARK_BELOW else brightness > LIGHT_ABOVE

        /** Everything darker than [black] goes out, the rest is stretched over the full range. */
        private fun levels(black: Float, gain: Float): ColorMatrix {
            val k = 255f / (255f - black) * gain
            val o = -black * k
            return ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, o, 0f, k, 0f, 0f, o, 0f, 0f, k, 0f, o, 0f, 0f, 0f, 1f, 0f))
        }

        private fun vivid() = ColorMatrix().apply { setSaturation(1.6f) }

        private fun darkMap() = levels(72f, 1.15f).apply { postConcat(vivid()) }

        /** Brightness inverted, hues kept: the route stays blue. */
        private fun lightMap(): ColorMatrix {
            val r = 0.213f; val g = 0.715f; val b = 0.072f
            return ColorMatrix(floatArrayOf(-1f, 0f, 0f, 0f, 255f, 0f, -1f, 0f, 0f, 255f, 0f, 0f, -1f, 0f, 255f, 0f, 0f, 0f, 1f, 0f)).apply {
                postConcat(ColorMatrix(floatArrayOf(
                    2 * r - 1, 2 * g, 2 * b, 0f, 0f,
                    2 * r, 2 * g - 1, 2 * b, 0f, 0f,
                    2 * r, 2 * g, 2 * b - 1, 0f, 0f,
                    0f, 0f, 0f, 1f, 0f)))
                postConcat(levels(35f, 1f))
                postConcat(vivid())
            }
        }
    }
}
