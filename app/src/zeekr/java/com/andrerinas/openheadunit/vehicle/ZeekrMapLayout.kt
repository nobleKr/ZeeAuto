package com.andrerinas.openheadunit.vehicle

import com.andrerinas.openheadunit.hud.ClusterMapConfig
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where the Zeekrs show a map on their dashboard and windshield HUD, from ZeePlay's presets. Only the 001's
 * were ever seen in a car; the others come from the stock navigation's tables. Pure, so it is tested.
 *
 * The phone draws the whole dashboard panel once per connection with the car at the side layout's position.
 * The centre layout only moves that picture, because changing the phone's safe area in a session drops it.
 */
internal object ZeekrMapLayout {
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left
        val height get() = bottom - top
    }

    data class Spot(val x: Int, val y: Int)

    /** A dashboard panel with the window its side layout shows, the stock car position in it, and the middle layout where the car has one. */
    data class Dashboard(val name: String, val width: Int, val height: Int, val window: Box, val car: Spot,
                         val centre: Box? = null, val centreCar: Spot = car) {
        /** The height of the panel in the video frame, which is as wide as the panel. */
        val contentHeight get() = FRAME_W * height / width
        val scale get() = FRAME_W.toFloat() / width
        /** The car in the video frame. */
        val frameCarX get() = car.x * scale
        val frameCarY get() = car.y * scale + (FRAME_H - contentHeight) / 2

        /**
         * The phone's safe area on the panel. Its middle is the car. It is larger than the window the car
         * shows, 412x253 on the 001, which would leave a navigation app about 80 dp of height; what falls
         * outside is hidden by the car.
         */
        val safe: Box get() {
            val halfWidth = minOf((SAFE_HALF_WIDTH / scale).roundToInt(), car.x, width - car.x)
            val halfHeight = minOf((SAFE_HALF_HEIGHT / scale).roundToInt(), car.y, height - car.y)
            return Box(car.x - halfWidth, car.y - halfHeight, car.x + halfWidth, car.y + halfHeight)
        }
    }

    data class HudWindow(val map: Box, val car: Spot)

    data class Hud(val name: String, val width: Int, val height: Int, val normal: HudWindow, val ar: HudWindow? = null) {
        fun window(ar: Boolean) = if (ar) this.ar ?: normal else normal
    }

    const val FRAME_W = 1920
    const val FRAME_H = 1080
    private const val SAFE_HALF_WIDTH = 225
    private const val SAFE_HALF_HEIGHT = 150

    /** The 001 and every model without a dashboard of its own. */
    val WIDE = Dashboard("wide", 2560, 536, Box(1794, 161, 2206, 414), Spot(2000, 358), Box(845, 0, 1715, 536), Spot(1280, 348))
    private val EF = Dashboard("EF", 1920, 720, Box(1408, 233, 1803, 467), Spot(1606, 433))
    private val BX1E = Dashboard("BX1E", 1920, 480, Box(1410, 130, 1866, 410), Spot(1766, 317))
    val DASHBOARDS = listOf(WIDE, EF, BX1E)

    private fun hud(name: String, width: Int, height: Int, map: Box, car: Spot, arMap: Box? = null, arCar: Spot = car) =
        Hud(name, width, height, HudWindow(map, car), arMap?.let { HudWindow(it, arCar) })

    /** The 001 and the models without a HUD of their own. */
    val HUD_001 = hud("default", 1024, 576, Box(667, 235, 857, 356), Spot(771, 321), Box(704, 264, 872, 367), Spot(788, 342))
    /** Where the charge goes on the 001's HUD, clear of the map. What the car draws there itself is not known. */
    val HUD_BATTERY = Box(156, 152, 320, 200)

    private val HUD_CM2E = hud("CM2E", 800, 478, Box(557, 253, 747, 374), Spot(661, 339), Box(594, 282, 762, 385), Spot(678, 360))
    private val HUD_CC1E = hud("CC1E", 1280, 640, Box(881, 229, 1174, 429), Spot(1027, 383), Box(932, 273, 1182, 441), Spot(1057, 400))
    private val HUD_CX1E = hud("CX1E", 1439, 479, Box(953, 76, 1234, 271), Spot(1110, 234), Box(997, 139, 1265, 294), Spot(1131, 243))
    private val HUD_DC1E8155 = hud("DC1E8155", 800, 480, Box(565, 234, 779, 328), Spot(683, 313))
    private val HUD_EF4S = hud("EF4S", 1280, 640, Box(841, 281, 1078, 441), Spot(962, 397), Box(880, 317, 1091, 454), Spot(985, 411))
    private val HUD_BX1E = hud("BX1E", 800, 480, Box(559, 262, 748, 361), Spot(653, 339))
    private val HUD_EX = hud("EX", 1280, 640, Box(466, 235, 814, 378), Spot(640, 349))
    private val HUD_EX_DUAL = hud("EX dual", 1920, 960, Box(716, 428, 1204, 607), Spot(960, 562))
    val HUDS = listOf(HUD_001, HUD_CM2E, HUD_CC1E, HUD_CX1E, HUD_DC1E8155, HUD_EF4S, HUD_BX1E, HUD_EX, HUD_EX_DUAL)

    fun dashboard(width: Int, height: Int): Dashboard? =
        DASHBOARDS.firstOrNull { near(width, it.width, 5) && near(height, it.height, 5) }

    /** Some models share a HUD size; the car's type decides between them. */
    fun hud(vehicleType: String?, width: Int, height: Int): Hud? {
        val fitting = HUDS.filter { near(width, it.width, 3) && near(height, it.height, 3) }
        if (fitting.size <= 1) return fitting.firstOrNull()
        val type = vehicleType?.trim()?.uppercase().orEmpty()
        val named = when {
            type.startsWith("BX1E") -> HUD_BX1E
            type.startsWith("DC1E8155") -> HUD_DC1E8155
            type.startsWith("CM2E") -> HUD_CM2E
            type.startsWith("CC1E") || type.startsWith("CS1E") -> HUD_CC1E
            type.startsWith("EX1H") || type.startsWith("DX1H") || type.startsWith("DC1E-A3") -> HUD_EX
            type.startsWith("EF") -> HUD_EF4S
            else -> null
        }
        return named?.takeIf { it in fitting } ?: fitting.minByOrNull { abs(it.width - width) + abs(it.height - height) }
    }

    private fun near(actual: Int, expected: Int, percent: Int) = abs(actual - expected) * 100 <= expected * percent

    fun profile(dashboard: Dashboard, density: Int): ClusterMapConfig.Profile {
        fun content(panel: Int) = (panel.toLong() * FRAME_W / dashboard.width).toInt()
        val safe = dashboard.safe
        return ClusterMapConfig.Profile(
            codecResolution = ClusterMapConfig.RES_1920x1080,
            codecWidth = FRAME_W,
            codecHeight = FRAME_H,
            widthMargin = 0,
            heightMargin = FRAME_H - dashboard.contentHeight,
            contentWidth = FRAME_W,
            contentHeight = dashboard.contentHeight,
            density = density,
            contentInsets = ClusterMapConfig.Insets(
                top = content(safe.top),
                bottom = content(dashboard.height - safe.bottom),
                left = content(safe.left),
                right = content(dashboard.width - safe.right),
            ),
        )
    }

    /** The whole video frame on the panel; the blank margins fall above and below it. */
    fun frame(dashboard: Dashboard): Box {
        val height = (dashboard.width.toDouble() * FRAME_H / FRAME_W).roundToInt()
        val top = (dashboard.height - height) / 2
        return Box(0, top, dashboard.width, top + height)
    }

    enum class Place { SIDE, CENTRE, HIDDEN }

    private const val LAYOUT_CENTRE = 1
    private const val LAYOUT_WITHOUT_MAP = 3

    /**
     * Where the map goes for the driver's [choice] and the layout number the car [reported]: 1 has the map in
     * the middle, 2 on the side, 3 has none. A number nobody has seen keeps the map on the side. The numbers
     * were read on the 001, so a dashboard without a middle layout always shows the map.
     */
    fun place(dashboard: Dashboard, choice: ZeekrSettings.Layout, reported: Int?): Place = when {
        dashboard.centre == null -> Place.SIDE
        choice == ZeekrSettings.Layout.CENTRE -> Place.CENTRE
        choice == ZeekrSettings.Layout.SIDE -> Place.SIDE
        reported == LAYOUT_CENTRE -> Place.CENTRE
        reported == LAYOUT_WITHOUT_MAP -> Place.HIDDEN
        else -> Place.SIDE
    }

    /** One step of DiAuto's marker sliders moves the picture by this many panel pixels. */
    private const val STEP_X = 40
    private const val STEP_Y = 20

    /** How far to move the picture, in panel pixels. */
    fun shift(dashboard: Dashboard, centre: Boolean, markerX: Int, markerY: Int): Pair<Int, Int> {
        val to = if (centre) dashboard.centreCar else dashboard.car
        return to.x - dashboard.car.x + markerX.coerceIn(ClusterMapConfig.HORIZONTAL_STEPS) * STEP_X to
            to.y - dashboard.car.y + markerY.coerceIn(ClusterMapConfig.VERTICAL_STEPS) * STEP_Y
    }

    private const val CARD_HALF_WIDTH = 420
    private const val CARD_MIN_ASPECT = 1.6

    /** The part of the video frame the centre screen's card shows: as much as there is around the car. */
    fun cardCrop(dashboard: Dashboard): Box {
        val top = (FRAME_H - dashboard.contentHeight) / 2
        val x = dashboard.frameCarX.roundToInt()
        val halfWidth = minOf(CARD_HALF_WIDTH, x, FRAME_W - x)
        val height = minOf(dashboard.contentHeight, (2 * halfWidth / CARD_MIN_ASPECT).roundToInt())
        val cropTop = (dashboard.frameCarY.roundToInt() - height / 2).coerceIn(top, top + dashboard.contentHeight - height)
        return Box(x - halfWidth, cropTop, x + halfWidth, cropTop + height)
    }

    /** The same part in a frame copy reduced [reduction] times. */
    fun cardCrop(dashboard: Dashboard, reduction: Int): Box =
        cardCrop(dashboard).let { Box(it.left / reduction, it.top / reduction, it.right / reduction, it.bottom / reduction) }

    /** Frame pixels per HUD pixel, unless the picture has fewer on one side of the car. */
    private const val HUD_ZOOM = 1.8f

    /** The part of a frame copy, reduced [reduction] times, that fills [window] with the car on the car's place. */
    fun hudCrop(dashboard: Dashboard, window: HudWindow, reduction: Int): Box {
        val top = (FRAME_H - dashboard.contentHeight) / 2
        val x = dashboard.frameCarX
        val y = dashboard.frameCarY
        val left = window.car.x - window.map.left
        val right = window.map.right - window.car.x
        val above = window.car.y - window.map.top
        val below = window.map.bottom - window.car.y
        val zoom = minOf(HUD_ZOOM, minOf(x / left, (FRAME_W - x) / right),
            minOf((y - top) / above, (top + dashboard.contentHeight - y) / below))
        return Box(
            ((x - left * zoom) / reduction).roundToInt(),
            ((y - above * zoom) / reduction).roundToInt(),
            ((x + right * zoom) / reduction).roundToInt(),
            ((y + below * zoom) / reduction).roundToInt(),
        )
    }
}
