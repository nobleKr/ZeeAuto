package com.andrerinas.openheadunit.vehicle

import android.app.Presentation
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Point
import android.graphics.Shader
import android.graphics.SurfaceTexture
import android.hardware.display.DisplayManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.view.Display
import android.view.Gravity
import android.view.Surface
import android.view.TextureView
import android.view.View
import android.view.WindowManager
import android.widget.FrameLayout
import com.andrerinas.openheadunit.App
import com.andrerinas.openheadunit.hud.ClusterMapConfig
import com.andrerinas.openheadunit.hud.ClusterMapScreen
import com.andrerinas.openheadunit.utils.AppLog
import com.andrerinas.openheadunit.utils.AppPermissions
import com.andrerinas.openheadunit.utils.Settings
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * Android Auto's dashboard map on the Zeekr 001: on the instrument cluster in the layout the driver chose
 * in the car, and, while guidance runs, a small cut-out of it on the windshield HUD.
 *
 * The phone sends one dashboard picture, so the HUD map is a copy of its part around the car.
 */
internal object ZeekrClusterMap : VehicleClusterMap {
    private const val TICK_MS = 700L
    private const val HUD_FRAME_MS = 150L
    private const val HUD_REDUCTION = 2

    /** What the background tick read from the car. */
    private data class CarState(val centre: Boolean, val dark: Boolean, val hud: Boolean, val hudAr: Boolean)

    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var dashboard: Panel? = null
    private var hud: Panel? = null
    private var map: TextureView? = null
    private var fade: CentreFade? = null
    private var hudMap: ZeekrHudMapView? = null
    private var surface: Surface? = null
    private var ticker: ScheduledExecutorService? = null
    private var state: CarState? = null
    private var frame: Bitmap? = null
    private var hudRefused = false

    override fun display(context: Context): Display? = find(context, ZeekrMapLayout::isDashboard)

    override fun profile(settings: Settings): ClusterMapConfig.Profile =
        ZeekrMapLayout.profile(ClusterMapConfig.Detail.of(settings.clusterMapDetail).dpi)

    override fun show(context: Context) {
        val application = context.applicationContext
        app = application
        if (!App.provide(application).settings.clusterMapEnabled || dashboard?.isShowing == true) return
        val display = display(application)
        if (display == null) {
            AppLog.w("ZeekrClusterMap: no dashboard display among ${ClusterMapScreen.describeDisplays(application)}")
            return
        }
        dashboard = open(context, display, "dashboard", ::dashboardContent) ?: return
        startTicker(application)
    }

    override fun onScreenHidden() {
        // Only a window that belongs to the app's screen goes with it.
        if (dashboard?.ownedByScreen == true || hud?.ownedByScreen == true) dismiss()
    }

    override fun dismiss() {
        ticker?.shutdownNow()
        ticker = null
        main.removeCallbacks(copyToHud)
        listOf(hud, dashboard).forEach { panel -> runCatching { panel?.dismiss() } }
        releaseSurface("dashboard map closed")
        hud = null
        dashboard = null
        hudMap = null
        map = null
        fade = null
        state = null
        frame = null
        hudRefused = false
    }

    private fun startTicker(context: Context) {
        ticker?.shutdownNow()
        val settings = ZeekrSettings(context)
        var told = false
        ticker = Executors.newSingleThreadScheduledExecutor { task -> Thread(task, "zeekr-map").apply { isDaemon = true } }.also {
            it.scheduleWithFixedDelay({
                try {
                    if (!told) told = ZeekrProjection.notify(context, ZeekrProjection.DASHBOARD)
                    val wantsHud = settings.hudMap && ZeekrNavigationOutput.current != null && ZeekrProjection.hudAllowed(context)
                    val next = CarState(
                        centre = when (settings.layout) {
                            ZeekrSettings.Layout.AUTO -> ZeekrProjection.centreLayout(context)
                            ZeekrSettings.Layout.SIDE -> false
                            ZeekrSettings.Layout.CENTRE -> true
                        },
                        dark = ZeekrNight.read(context) == true,
                        hud = wantsHud,
                        hudAr = wantsHud && ZeekrProjection.hudAr(context),
                    )
                    main.post { if (ticker === it) apply(next) }
                } catch (error: Exception) {
                    AppLog.w("ZeekrClusterMap: reading the car failed (${error.javaClass.simpleName})")
                }
            }, 0, TICK_MS, TimeUnit.MILLISECONDS)
        }
    }

    private fun apply(next: CarState) {
        val context = app ?: return
        val before = state
        state = next
        if (next != before) AppLog.i("ZeekrClusterMap: layout=${if (next.centre) "centre" else "side"} " +
            "dark=${next.dark} HUD map=${next.hud} AR=${next.hudAr}")
        val settings = App.provide(context).settings
        val (x, y) = ZeekrMapLayout.shift(next.centre, settings.clusterMarkerX, settings.clusterMarkerY)
        map?.apply {
            if (translationX != x.toFloat()) translationX = x.toFloat()
            if (translationY != y.toFloat()) translationY = y.toFloat()
        }
        // The car masks the side map itself. In the centre a dark map fades into the dashboard, as the stock one.
        fade?.visibility = if (next.centre && next.dark) View.VISIBLE else View.GONE
        if (next.hud == (before?.hud == true) && (hud != null || !next.hud)) return
        main.removeCallbacks(copyToHud)
        if (next.hud) {
            if (showHud(context)) main.post(copyToHud)
        } else hudMap?.clear()
    }

    private fun showHud(context: Context): Boolean {
        if (hud?.isShowing != true) {
            if (hudRefused) return false
            val display = find(context, ZeekrMapLayout::isHud)
            hud = display?.let { open(context, it, "HUD") { c -> ZeekrHudMapView(c).also { view -> hudMap = view } } }
            if (hud == null) {
                hudRefused = true
                AppLog.w("ZeekrClusterMap: no HUD map this session, display found=${display != null}")
                return false
            }
        }
        ticker?.execute { runCatching { ZeekrProjection.notify(context, ZeekrProjection.HUD) } }
        return true
    }

    /** Copies the dashboard map to the HUD a few times a second; the picture is under 200 pixels wide. */
    private val copyToHud = object : Runnable {
        override fun run() {
            val source = map
            val target = hudMap
            val now = state
            if (source == null || target == null || now?.hud != true) return
            try {
                val copy = frame ?: Bitmap.createBitmap(ZeekrMapLayout.FRAME_W / HUD_REDUCTION,
                    ZeekrMapLayout.FRAME_H / HUD_REDUCTION, Bitmap.Config.ARGB_8888).also { frame = it }
                if (source.isAvailable) {
                    source.getBitmap(copy)
                    target.update(copy, HUD_REDUCTION, now.hudAr)
                }
            } catch (error: RuntimeException) {
                AppLog.w("ZeekrClusterMap: copying the map to the HUD failed (${error.javaClass.simpleName}); stopped")
                target.clear()
                return
            }
            main.postDelayed(this, HUD_FRAME_MS)
        }
    }

    private fun dashboardContent(context: Context): View {
        val root = FrameLayout(context).apply { setBackgroundColor(Color.BLACK) }
        val picture = TextureView(context)
        picture.surfaceTextureListener = object : TextureView.SurfaceTextureListener {
            override fun onSurfaceTextureAvailable(texture: SurfaceTexture, width: Int, height: Int) {
                texture.setDefaultBufferSize(ZeekrMapLayout.FRAME_W, ZeekrMapLayout.FRAME_H)
                val ready = Surface(texture)
                surface = ready
                AppLog.i("ZeekrClusterMap: dashboard surface ready ${width}x$height")
                App.provide(context).clusterVideoDecoder.setSurface(ready)
                // A decoder on a new surface draws nothing before a keyframe.
                ClusterMapScreen.requestKeyframe(context)
            }
            override fun onSurfaceTextureSizeChanged(texture: SurfaceTexture, width: Int, height: Int) = Unit
            override fun onSurfaceTextureUpdated(texture: SurfaceTexture) = Unit
            override fun onSurfaceTextureDestroyed(texture: SurfaceTexture): Boolean {
                releaseSurface("dashboard surface destroyed")
                return true
            }
        }
        // The view holds the whole frame, blank margins included, so a copy of it needs no transform.
        val frame = ZeekrMapLayout.frame(ZeekrMapLayout.PANEL_WIDTH, ZeekrMapLayout.PANEL_HEIGHT)
        root.addView(picture, FrameLayout.LayoutParams(frame.width, frame.height, Gravity.TOP or Gravity.START).apply {
            topMargin = frame.top
        })
        val edges = CentreFade(context).apply { visibility = View.GONE }
        root.addView(edges, FrameLayout.LayoutParams(-1, -1))
        map = picture
        fade = edges
        return root
    }

    private fun releaseSurface(reason: String) {
        val gone = surface ?: return
        surface = null
        app?.let { App.provide(it).clusterVideoDecoder.stopIfCurrentSurface(gone, reason) }
        gone.release()
    }

    private class CentreFade(context: Context) : View(context) {
        private val paint = Paint()
        override fun onDraw(canvas: Canvas) {
            val window = ZeekrMapLayout.CENTRE
            val left = window.left.toFloat()
            val right = window.right.toFloat()
            paint.shader = LinearGradient(left, 0f, left + WIDTH, 0f, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, left + WIDTH, height.toFloat(), paint)
            paint.shader = LinearGradient(right, 0f, right - WIDTH, 0f, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(right - WIDTH, 0f, width.toFloat(), height.toFloat(), paint)
        }
        private companion object { const val WIDTH = 160f }
    }

    private class Panel(context: Context, display: Display, val ownedByScreen: Boolean, private val content: (Context) -> View) :
        Presentation(context, display) {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            setContentView(content(context))
        }
    }

    /** An app-owned window stays when the camera or another app comes to the front; the screen's own is the last resort. */
    private fun open(context: Context, display: Display, name: String, content: (Context) -> View): Panel? {
        val application = context.applicationContext
        val overlay = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && AppPermissions.isOverlayGranted(application)
        for (owner in listOf("overlay", "app", "screen")) {
            if (owner == "overlay" && !overlay) continue
            if (owner == "screen" && context === application) continue
            val panel = Panel(if (owner == "screen") context else application, display, owner == "screen", content)
            if (owner == "overlay" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                panel.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            }
            try {
                panel.show()
                AppLog.i("ZeekrClusterMap: $name map shown on display ${display.displayId} as $owner window")
                return panel
            } catch (error: RuntimeException) {
                AppLog.w("ZeekrClusterMap: $owner window refused on the $name (${error.javaClass.simpleName})")
                runCatching { panel.dismiss() }
            }
        }
        return null
    }

    private fun find(context: Context, matches: (Int, Int) -> Boolean): Display? {
        val displays = (context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)?.displays ?: return null
        return displays.firstOrNull { display ->
            val size = Point()
            @Suppress("DEPRECATION") display.getRealSize(size)
            display.displayId != Display.DEFAULT_DISPLAY && (display.flags and Display.FLAG_PRESENTATION) != 0 &&
                matches(size.x, size.y)
        }
    }
}
