package com.andrerinas.openheadunit.vehicle

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Outline
import android.graphics.PixelFormat
import android.graphics.Rect
import android.graphics.SurfaceTexture
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Gravity
import android.view.MotionEvent
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.ViewConfiguration
import android.view.ViewOutlineProvider
import android.view.WindowManager
import android.widget.FrameLayout
import com.andrerinas.openheadunit.aap.AapProjectionActivity
import com.andrerinas.openheadunit.utils.AppLog
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * The dashboard map as a card on the centre screen while Android Auto is in the background: a tap opens
 * Android Auto, a drag moves the card, a pinch resizes it. Adapted from ZeePlay's CenterMapOverlay.
 *
 * Until its own decoder has a picture the card shows copies of the dashboard's. Main thread only.
 */
internal class ZeekrMapCard(private val context: Context, private val dashboard: ZeekrMapLayout.Dashboard) {
    private val main = Handler(Looper.getMainLooper())
    private val windows = context.getSystemService(Context.WINDOW_SERVICE) as WindowManager
    private val prefs = context.getSharedPreferences("zeekr", Context.MODE_PRIVATE)
    private val crop = ZeekrMapLayout.cardCrop(dashboard)
    private val aspect = crop.width.toDouble() / crop.height
    private var root: View? = null
    private var copies: CopyView? = null

    /** Whether the card still needs [showCopy]. */
    val wantsCopies: Boolean get() = copies != null

    fun show(): Boolean {
        if (root != null) return true
        val metrics = context.resources.displayMetrics
        val screenWidth = metrics.widthPixels
        val screenHeight = metrics.heightPixels
        if (screenWidth <= 0 || screenHeight <= 0) return false
        val maxWidth = minOf(screenWidth, (screenHeight * aspect).toInt())
        val minWidth = (screenWidth * MIN_WIDTH).toInt().coerceAtMost(maxWidth)
        val width = prefs.getInt(WIDTH, (screenWidth * FIRST_WIDTH).toInt()).coerceIn(minWidth, maxWidth)
        val height = (width / aspect).toInt()
        @Suppress("DEPRECATION")
        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            else WindowManager.LayoutParams.TYPE_PHONE
        val params = WindowManager.LayoutParams(width, height, type,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED, PixelFormat.TRANSLUCENT)
        params.gravity = Gravity.TOP or Gravity.START
        params.x = prefs.getInt(X, screenWidth - width - (32 * metrics.density).toInt()).coerceIn(0, screenWidth - width)
        params.y = prefs.getInt(Y, (96 * metrics.density).toInt()).coerceIn(0, screenHeight - height)

        val picture = TextureView(context)
        val placeholder = CopyView(context, crop)
        val radius = 12 * metrics.density
        val card = object : FrameLayout(context) {
            /** The whole frame, larger than the card and slid so that the card shows [crop] of it. */
            override fun onLayout(changed: Boolean, left: Int, top: Int, right: Int, bottom: Int) {
                val scale = (right - left).toFloat() / crop.width
                val x = (-crop.left * scale).roundToInt()
                val y = (-crop.top * scale).roundToInt()
                picture.layout(x, y, x + picture.measuredWidth, y + picture.measuredHeight)
                placeholder.layout(0, 0, right - left, bottom - top)
            }

            override fun onMeasure(widthSpec: Int, heightSpec: Int) {
                super.onMeasure(widthSpec, heightSpec)
                val scale = measuredWidth.toFloat() / crop.width
                picture.measure(MeasureSpec.makeMeasureSpec((ZeekrMapLayout.FRAME_W * scale).roundToInt(), MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec((ZeekrMapLayout.FRAME_H * scale).roundToInt(), MeasureSpec.EXACTLY))
            }
        }
        card.setBackgroundColor(Color.BLACK)
        card.outlineProvider = object : ViewOutlineProvider() {
            override fun getOutline(view: View, outline: Outline) = outline.setRoundRect(0, 0, view.width, view.height, radius)
        }
        card.clipToOutline = true
        card.addView(picture)
        card.addView(placeholder)
        picture.surfaceTextureListener = video()
        card.setOnTouchListener(Touch(params, screenWidth, screenHeight, minWidth, maxWidth))
        return try {
            windows.addView(card, params)
            root = card
            copies = placeholder
            AppLog.i("ZeekrMapCard: shown ${width}x$height at ${params.x},${params.y}")
            true
        } catch (error: RuntimeException) {
            AppLog.w("ZeekrMapCard: the window was refused (${error.javaClass.simpleName})")
            false
        }
    }

    fun hide() {
        val view = root ?: return
        root = null
        copies = null
        runCatching { windows.removeViewImmediate(view) }
        AppLog.i("ZeekrMapCard: hidden")
    }

    /** [frame] is a copy of the whole video frame reduced [reduction] times. */
    fun showCopy(frame: Bitmap, reduction: Int) { copies?.show(frame, reduction) }

    private fun video() = object : TextureView.SurfaceTextureListener {
        private var surface: Surface? = null

        override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
            texture.setDefaultBufferSize(ZeekrMapLayout.FRAME_W, ZeekrMapLayout.FRAME_H)
            val ready = Surface(texture)
            surface = ready
            ZeekrCardVideo.start(context, ready) {
                main.post {
                    if (surface !== ready) return@post
                    AppLog.i("ZeekrMapCard: own video runs")
                    copies?.visibility = View.GONE
                    copies = null
                }
            }
        }

        override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
        override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit

        override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
            val old = surface
            surface = null
            // The decoder still draws on it until it has stopped, on another thread.
            ZeekrCardVideo.stop { main.post { old?.release(); texture.release() } }
            return false
        }
    }

    private class CopyView(context: Context, private val crop: ZeekrMapLayout.Box) : View(context) {
        private var picture: Bitmap? = null

        fun show(frame: Bitmap, reduction: Int) {
            val target = picture ?: Bitmap.createBitmap(crop.width / reduction, crop.height / reduction, Bitmap.Config.ARGB_8888)
                .also { picture = it }
            Canvas(target).drawBitmap(frame, Rect(crop.left / reduction, crop.top / reduction, crop.right / reduction,
                crop.bottom / reduction), Rect(0, 0, target.width, target.height), null)
            invalidate()
        }

        override fun onDraw(canvas: Canvas) {
            picture?.let { canvas.drawBitmap(it, null, Rect(0, 0, width, height), PAINT) }
        }

        private companion object { val PAINT = android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG) }
    }

    /** One finger drags or taps, two resize around the card's middle. */
    private inner class Touch(private val params: WindowManager.LayoutParams, private val screenWidth: Int,
                              private val screenHeight: Int, private val minWidth: Int, private val maxWidth: Int) : View.OnTouchListener {
        private val slop = ViewConfiguration.get(context).scaledTouchSlop
        private val leastSpan = 64 * context.resources.displayMetrics.density
        private var downX = 0f
        private var downY = 0f
        private var startX = 0
        private var startY = 0
        private var dragged = false
        private var pinched = false
        private var span = 0f
        private var width = 0f

        override fun onTouch(view: View, event: MotionEvent): Boolean {
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downX = event.rawX; downY = event.rawY
                    startX = params.x; startY = params.y
                    dragged = false; pinched = false; span = 0f
                }
                // Any change of fingers starts the measure anew, so the card does not jump.
                MotionEvent.ACTION_POINTER_DOWN, MotionEvent.ACTION_POINTER_UP -> { pinched = true; span = 0f }
                MotionEvent.ACTION_MOVE -> if (pinched) {
                    if (event.pointerCount >= 2) pinch(view, hypot(event.getX(0) - event.getX(1), event.getY(0) - event.getY(1)))
                } else {
                    val dx = event.rawX - downX
                    val dy = event.rawY - downY
                    if (dragged || abs(dx) > slop || abs(dy) > slop) {
                        dragged = true
                        place(view, (startX + dx).toInt(), (startY + dy).toInt())
                    }
                }
                MotionEvent.ACTION_UP -> if (dragged || pinched) {
                    prefs.edit().putInt(X, params.x).putInt(Y, params.y).putInt(WIDTH, params.width).apply()
                } else {
                    view.performClick()
                    openAndroidAuto()
                }
            }
            return true
        }

        private fun pinch(view: View, now: Float) {
            if (span == 0f) { span = now; width = params.width.toFloat(); return }
            // The floor keeps fingers that nearly touch from resizing the card in leaps.
            width = (width * (1 + (now - span) / maxOf(span, leastSpan))).coerceIn(minWidth.toFloat(), maxWidth.toFloat())
            span = now
            val centreX = params.x + params.width / 2
            val centreY = params.y + params.height / 2
            params.width = width.toInt()
            params.height = (width / aspect).toInt()
            place(view, centreX - params.width / 2, centreY - params.height / 2)
        }

        private fun place(view: View, x: Int, y: Int) {
            params.x = x.coerceIn(0, (screenWidth - params.width).coerceAtLeast(0))
            params.y = y.coerceIn(0, (screenHeight - params.height).coerceAtLeast(0))
            runCatching { windows.updateViewLayout(view, params) }
        }
    }

    private fun openAndroidAuto() {
        val intent = AapProjectionActivity.intent(context)
            .putExtra(AapProjectionActivity.EXTRA_FOCUS, true)
            .addFlags(Intent.FLAG_ACTIVITY_REORDER_TO_FRONT)
        runCatching { context.startActivity(intent) }
            .onFailure { AppLog.w("ZeekrMapCard: Android Auto did not open (${it.javaClass.simpleName})") }
    }

    private companion object {
        const val X = "card-x"
        const val Y = "card-y"
        const val WIDTH = "card-width"
        const val FIRST_WIDTH = 0.36
        const val MIN_WIDTH = 0.2
    }
}
