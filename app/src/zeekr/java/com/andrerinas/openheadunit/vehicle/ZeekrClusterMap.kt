package com.andrerinas.openheadunit.vehicle

import android.app.Activity
import android.app.Application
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
 * Android Auto's dashboard map on a Zeekr: on the instrument cluster in the layout the driver chose
 * in the car; while guidance runs, a small cut-out of it on the windshield HUD; and, if asked for, a card on
 * the centre screen while the app is in the background.
 *
 * The phone sends one dashboard picture, so the HUD map is a copy of its part around the car.
 */
internal object ZeekrClusterMap : VehicleClusterMap {
    private const val TICK_MS = 700L
    private const val COPY_MS = 150L
    private const val COPY_REDUCTION = 2
    private const val PROBE_REDUCTION = 8

    /** What the background tick read from the car. */
    private data class CarState(val place: ZeekrMapLayout.Place, val dark: Boolean, val hud: Boolean, val hudAr: Boolean, val hudDark: Boolean,
                                val card: Boolean, val dashboardDark: Boolean, val battery: Int?)

    private val main = Handler(Looper.getMainLooper())
    private var app: Context? = null
    private var shape = ZeekrMapLayout.WIDE
    private var dashboard: Panel? = null
    private var hud: Panel? = null
    private var map: TextureView? = null
    private var fade: CentreFade? = null
    private var cover: View? = null
    private var gridView: ZeekrGridView? = null
    private var hudMap: ZeekrHudMapView? = null
    private var stage: View? = null

    /** Whether the dashboard map's colours are changed, and whether for a light map; null when they are not. */
    private var darkenedLight: Boolean? = null
    private var probe: Bitmap? = null
    private var battery: Panel? = null
    private var batteryView: ZeekrBatteryView? = null
    private var batteryRefused = false
    private var surface: Surface? = null
    private var ticker: ScheduledExecutorService? = null
    private var state: CarState? = null
    private var frame: Bitmap? = null
    private var hudRefused = false
    private var card: ZeekrMapCard? = null
    private var cardRefused = false

    /** The app's screens that can be seen. */
    private val screens = HashSet<Activity>()
    private var watchingScreens = false

    /** The calibration grid. Not kept, so that it cannot stay on by accident. */
    var grid = false
        private set

    /** Shows or hides the grid, also without a phone. False when there is no dashboard map to show it on. */
    fun setGrid(context: Context, on: Boolean): Boolean {
        grid = on
        if (on) show(context) else if (!App.provide(context).commManager.isConnected) dismiss()
        gridView?.visibility = if (on) View.VISIBLE else View.GONE
        if (on && dashboard == null) grid = false
        AppLog.i("ZeekrClusterMap: calibration grid=$grid")
        return grid == on
    }

    override fun display(context: Context): Display? = findDashboard(context)?.first

    private fun findDashboard(context: Context) = find(context, ZeekrMapLayout::dashboard)

    override fun profile(context: Context, settings: Settings): ClusterMapConfig.Profile =
        ZeekrMapLayout.profile(findDashboard(context)?.second ?: ZeekrMapLayout.WIDE, ClusterMapConfig.Detail.of(settings.clusterMapDetail).dpi)

    override fun show(context: Context) {
        val application = context.applicationContext
        app = application
        watchScreens(application, context)
        if (!App.provide(application).settings.clusterMapEnabled || dashboard?.isShowing == true) return
        val found = findDashboard(application)
        if (found == null) {
            AppLog.w("ZeekrClusterMap: no dashboard display among ${ClusterMapScreen.describeDisplays(application)}")
            return
        }
        shape = found.second
        AppLog.i("ZeekrClusterMap: dashboard ${shape.name} ${shape.width}x${shape.height}")
        dashboard = open(context, found.first, "dashboard map", content = ::dashboardContent) ?: return
        startTicker(application)
    }

    override fun onScreenHidden() {
        // Only a window that belongs to the app's screen goes with it.
        if (dashboard?.ownedByScreen == true || hud?.ownedByScreen == true || battery?.ownedByScreen == true) dismiss()
    }

    override fun dismiss() {
        ticker?.shutdownNow()
        ticker = null
        main.removeCallbacks(copyMap)
        hideCard()
        cardRefused = false
        hideBattery()
        batteryRefused = false
        listOf(hud, dashboard).forEach { panel -> runCatching { panel?.dismiss() } }
        releaseSurface("dashboard map closed")
        hud = null
        dashboard = null
        hudMap = null
        map = null
        fade = null
        cover = null
        stage = null
        darkenedLight = null
        probe = null
        gridView = null
        state = null
        frame = null
        hudRefused = false
    }

    private fun startTicker(context: Context) {
        ticker?.shutdownNow()
        val settings = ZeekrSettings(context)
        val home = ZeekrHomeScreen(context)
        val charge = ZeekrBattery(context)
        var told = false
        ticker = Executors.newSingleThreadScheduledExecutor { task -> Thread(task, "zeekr-map").apply { isDaemon = true } }.also {
            it.scheduleWithFixedDelay({
                try {
                    if (!told) told = ZeekrProjection.notify(context, ZeekrProjection.DASHBOARD)
                    val wantsHud = settings.hudMap && ZeekrNavigationOutput.current != null && ZeekrProjection.hudAllowed(context)
                    val next = CarState(
                        place = ZeekrMapLayout.place(shape, settings.layout, ZeekrProjection.dashboardLayout(context)),
                        dark = ZeekrNight.read(context) == true,
                        hud = wantsHud,
                        hudAr = wantsHud && ZeekrProjection.hudAr(context),
                        hudDark = settings.hudDark,
                        card = when (settings.card) {
                            ZeekrSettings.Card.OFF -> false
                            // Without the permission nobody can tell, and a map over an app beats no map.
                            ZeekrSettings.Card.HOME -> !ZeekrHomeScreen.permitted(context) || runCatching { home.inFront() }.getOrDefault(false)
                            ZeekrSettings.Card.EVERYWHERE -> true
                        } && AppPermissions.isOverlayGranted(context) && App.provide(context).commManager.isConnected,
                        dashboardDark = settings.dashboardDark,
                        battery = if (settings.hudBattery && App.provide(context).commManager.isConnected) charge.percent() else null,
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
        if (next.copy(battery = null) != before?.copy(battery = null) || (next.battery == null) != (before.battery == null)) AppLog.i("ZeekrClusterMap: map=${next.place} " +
            "dark=${next.dark} HUD map=${next.hud} AR=${next.hudAr} card allowed=${next.card} " +
            "darkened=${next.dashboardDark} charge=${next.battery != null}")
        val settings = App.provide(context).settings
        val centre = next.place == ZeekrMapLayout.Place.CENTRE
        val (x, y) = ZeekrMapLayout.shift(shape, centre, settings.clusterMarkerX, settings.clusterMarkerY)
        map?.apply {
            if (translationX != x.toFloat()) translationX = x.toFloat()
            if (translationY != y.toFloat()) translationY = y.toFloat()
        }
        // The car masks the side map itself. In the centre a dark map fades into the dashboard, as the stock one.
        fade?.visibility = if (centre && (next.dark || next.dashboardDark)) View.VISIBLE else View.GONE
        cover?.visibility = if (next.place == ZeekrMapLayout.Place.HIDDEN) View.VISIBLE else View.GONE
        if (next.hud != (before?.hud == true) || (next.hud && hud == null)) {
            if (next.hud) showHud(context) else hudMap?.clear()
        }
        darken(next.dashboardDark)
        if (next.battery != null) showBattery(context, next.battery) else hideBattery()
        if (next.card && screens.isEmpty()) showCard(context) else hideCard()
        main.removeCallbacks(copyMap)
        if (copiesWanted()) main.post(copyMap)
    }

    /**
     * The filter is on the frame around the picture: on the picture itself its copies for the HUD would take it
     * along and be darkened twice.
     */
    private fun darken(on: Boolean) {
        val source = map ?: return
        val view = stage ?: return
        if (!on) {
            if (darkenedLight != null) view.setLayerType(View.LAYER_TYPE_NONE, null)
            darkenedLight = null
            return
        }
        if (!source.isAvailable) return
        val copy = probe ?: Bitmap.createBitmap(ZeekrMapLayout.FRAME_W / PROBE_REDUCTION, ZeekrMapLayout.FRAME_H / PROBE_REDUCTION,
            Bitmap.Config.ARGB_8888).also { probe = it }
        val light = try {
            source.getBitmap(copy)
            ZeekrHudMapView.isLight(copy, ZeekrMapLayout.cardCrop(shape, PROBE_REDUCTION), darkenedLight ?: false)
        } catch (error: RuntimeException) {
            AppLog.w("ZeekrClusterMap: looking at the map failed (${error.javaClass.simpleName})")
            return
        }
        if (light == darkenedLight) return
        darkenedLight = light
        view.setLayerType(View.LAYER_TYPE_HARDWARE, Paint().apply { colorFilter = ZeekrHudMapView.darkened(light) })
    }

    /** In a small window of its own, so that nothing else on the HUD is covered. */
    private fun showBattery(context: Context, percent: Int) {
        if (battery?.isShowing != true) {
            if (batteryRefused) return
            val type = vehicleType()
            val found = find(context) { width, height -> ZeekrMapLayout.hud(type, width, height).takeIf { it === ZeekrMapLayout.HUD_001 } }
            battery = found?.let { (display, _) ->
                open(context, display, "HUD charge", ZeekrMapLayout.HUD_BATTERY) { c -> ZeekrBatteryView(c).also { batteryView = it } }
            }
            if (battery == null) {
                batteryRefused = true
                AppLog.w("ZeekrClusterMap: no charge on this HUD, display found=${found != null}")
                return
            }
        }
        batteryView?.show(percent)
    }

    private fun hideBattery() {
        runCatching { battery?.dismiss() }
        battery = null
        batteryView = null
    }

    private fun showCard(context: Context) {
        if (card != null || cardRefused) return
        val next = ZeekrMapCard(context, shape)
        if (next.show()) card = next else cardRefused = true
    }

    private fun hideCard() {
        card?.hide()
        card = null
    }

    /** The card goes the moment a screen of the app comes up; the tick brings it back. */
    private fun watchScreens(application: Context, caller: Context) {
        if (watchingScreens) return
        watchingScreens = true
        // This screen's own start has already been announced.
        (caller as? Activity)?.let(screens::add)
        (application as Application).registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityStarted(activity: Activity) { screens.add(activity); hideCard() }
            override fun onActivityStopped(activity: Activity) { screens.remove(activity) }
            override fun onActivityDestroyed(activity: Activity) { screens.remove(activity) }
            override fun onActivityCreated(activity: Activity, state: Bundle?) = Unit
            override fun onActivityResumed(activity: Activity) = Unit
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, state: Bundle) = Unit
        })
    }

    private fun showHud(context: Context): Boolean {
        if (hud?.isShowing != true) {
            if (hudRefused) return false
            val type = vehicleType()
            val found = find(context) { width, height -> ZeekrMapLayout.hud(type, width, height) }
            hud = found?.let { (display, preset) ->
                AppLog.i("ZeekrClusterMap: HUD ${preset.name} ${preset.width}x${preset.height}, vehicle type=$type")
                open(context, display, "HUD map") { c -> ZeekrHudMapView(c, preset).also { view -> hudMap = view } }
            }
            if (hud == null) {
                hudRefused = true
                AppLog.w("ZeekrClusterMap: no HUD map this session, display found=${found != null}")
                return false
            }
            hideBattery() // Comes back over the new window.
        }
        ticker?.execute { runCatching { ZeekrProjection.notify(context, ZeekrProjection.HUD) } }
        return true
    }

    private fun copiesWanted() = (state?.hud == true && hudMap != null) || card?.wantsCopies == true

    /** Copies the dashboard map a few times a second: to the HUD, and to the card until it has its own video. */
    private val copyMap = object : Runnable {
        override fun run() {
            val source = map
            val now = state
            if (source == null || now == null || !copiesWanted()) return
            try {
                val copy = frame ?: Bitmap.createBitmap(ZeekrMapLayout.FRAME_W / COPY_REDUCTION,
                    ZeekrMapLayout.FRAME_H / COPY_REDUCTION, Bitmap.Config.ARGB_8888).also { frame = it }
                if (source.isAvailable) {
                    source.getBitmap(copy)
                    if (now.hud) hudMap?.update(copy, shape, COPY_REDUCTION, now.hudAr, now.hudDark)
                    card?.showCopy(copy, COPY_REDUCTION)
                }
            } catch (error: RuntimeException) {
                AppLog.w("ZeekrClusterMap: copying the map failed (${error.javaClass.simpleName})")
                hudMap?.clear()
                return
            }
            main.postDelayed(this, COPY_MS)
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
        val frame = ZeekrMapLayout.frame(shape)
        val around = FrameLayout(context)
        root.addView(around, FrameLayout.LayoutParams(-1, -1))
        around.addView(picture, FrameLayout.LayoutParams(frame.width, frame.height, Gravity.TOP or Gravity.START).apply {
            topMargin = frame.top
        })
        val edges = CentreFade(context, shape.centre).apply { visibility = View.GONE }
        root.addView(edges, FrameLayout.LayoutParams(-1, -1))
        // Covers the map in a layout without one. The map itself goes on: the HUD and the card are copies of it.
        val black = View(context).apply { setBackgroundColor(Color.BLACK); visibility = View.GONE }
        root.addView(black, FrameLayout.LayoutParams(-1, -1))
        val lines = ZeekrGridView(context, shape).apply { visibility = if (grid) View.VISIBLE else View.GONE }
        root.addView(lines, FrameLayout.LayoutParams(-1, -1))
        map = picture
        stage = around
        fade = edges
        cover = black
        gridView = lines
        return root
    }

    private fun releaseSurface(reason: String) {
        val gone = surface ?: return
        surface = null
        app?.let { App.provide(it).clusterVideoDecoder.stopIfCurrentSurface(gone, reason) }
        gone.release()
    }

    private class CentreFade(context: Context, private val window: ZeekrMapLayout.Box?) : View(context) {
        private val paint = Paint()
        override fun onDraw(canvas: Canvas) {
            if (window == null) return
            val left = window.left.toFloat()
            val right = window.right.toFloat()
            paint.shader = LinearGradient(left, 0f, left + WIDTH, 0f, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(0f, 0f, left + WIDTH, height.toFloat(), paint)
            paint.shader = LinearGradient(right, 0f, right - WIDTH, 0f, Color.BLACK, Color.TRANSPARENT, Shader.TileMode.CLAMP)
            canvas.drawRect(right - WIDTH, 0f, width.toFloat(), height.toFloat(), paint)
        }
        private companion object { const val WIDTH = 160f }
    }

    /** Over the whole display, or over [box] of it and clear around what is drawn. */
    private class Panel(context: Context, display: Display, val ownedByScreen: Boolean, private val box: ZeekrMapLayout.Box?,
                        private val content: (Context) -> View) : Presentation(context, display) {
        override fun onCreate(savedInstanceState: Bundle?) {
            super.onCreate(savedInstanceState)
            if (box != null) window?.apply {
                requestFeature(android.view.Window.FEATURE_NO_TITLE)
                setBackgroundDrawable(android.graphics.drawable.ColorDrawable(Color.TRANSPARENT))
                clearFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND)
                addFlags(WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE)
                setGravity(Gravity.TOP or Gravity.START)
                attributes = attributes.also { it.x = box.left; it.y = box.top }
            }
            setContentView(content(context))
        }

        override fun onStart() {
            super.onStart()
            if (box != null) window?.setLayout(box.width, box.height)
        }
    }

    /** An app-owned window stays when the camera or another app comes to the front; the screen's own is the last resort. */
    private fun open(context: Context, display: Display, name: String, box: ZeekrMapLayout.Box? = null, content: (Context) -> View): Panel? {
        val application = context.applicationContext
        val overlay = Build.VERSION.SDK_INT >= Build.VERSION_CODES.O && AppPermissions.isOverlayGranted(application)
        for (owner in listOf("overlay", "app", "screen")) {
            if (owner == "overlay" && !overlay) continue
            if (owner == "screen" && context === application) continue
            val panel = Panel(if (owner == "screen") context else application, display, owner == "screen", box, content)
            if (owner == "overlay" && Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                panel.window?.setType(WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY)
            }
            try {
                panel.show()
                AppLog.i("ZeekrClusterMap: $name shown on display ${display.displayId} as $owner window")
                return panel
            } catch (error: RuntimeException) {
                AppLog.w("ZeekrClusterMap: $owner window refused on the $name (${error.javaClass.simpleName})")
                runCatching { panel.dismiss() }
            }
        }
        return null
    }

    /** The car's model, as the car's own software reads it, or null. */
    private fun vehicleType(): String? = listOf("persist.sys.vehicle", "persist.sys.vehiclecode").firstNotNullOfOrNull { key ->
        runCatching {
            Class.forName("android.os.SystemProperties").getMethod("get", String::class.java).invoke(null, key) as? String
        }.getOrNull()?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** The first presentation display that [match] knows by its size, with what it knows. */
    private fun <T : Any> find(context: Context, match: (Int, Int) -> T?): Pair<Display, T>? {
        val displays = (context.getSystemService(Context.DISPLAY_SERVICE) as? DisplayManager)?.displays ?: return null
        for (display in displays) {
            if (display.displayId == Display.DEFAULT_DISPLAY || (display.flags and Display.FLAG_PRESENTATION) == 0) continue
            val size = Point()
            @Suppress("DEPRECATION") display.getRealSize(size)
            match(size.x, size.y)?.let { return display to it }
        }
        return null
    }
}
