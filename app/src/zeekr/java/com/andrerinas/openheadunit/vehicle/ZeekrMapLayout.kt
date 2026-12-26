package com.andrerinas.openheadunit.vehicle

import com.andrerinas.openheadunit.hud.ClusterMapConfig
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Where the Zeekr 001 shows a map on its dashboard (2560x536) and windshield HUD (1024x576), from ZeePlay's
 * presets. Pure, so the arithmetic is tested.
 *
 * The phone draws the whole dashboard panel once per connection with the car at the side layout's position.
 * The centre layout only moves that picture, because changing the phone's safe area in a session drops it.
 */
internal object ZeekrMapLayout {
    data class Box(val left: Int, val top: Int, val right: Int, val bottom: Int) {
        val width get() = right - left
        val height get() = bottom - top
    }

    data class HudWindow(val map: Box, val carX: Int, val carY: Int)

    const val PANEL_WIDTH = 2560
    const val PANEL_HEIGHT = 536
    const val HUD_WIDTH = 1024
    const val HUD_HEIGHT = 576

    private const val FRAME_WIDTH = 1920
    private const val FRAME_HEIGHT = 1080
    private const val CONTENT_HEIGHT = FRAME_WIDTH * PANEL_HEIGHT / PANEL_WIDTH

    /** The stock car position in the side layout. */
    private const val CAR_X = 2000
    private const val CAR_Y = 358

    /**
     * The phone's safe area on the panel. Its middle is the car. It is larger than the 412x253 window the car
     * shows, which would leave a navigation app about 80 dp of height; what falls outside is hidden by the car.
     */
    val SAFE = Box(1700, 180, 2300, 536)

    /** The centre layout's window, clear over the full height. */
    val CENTRE = Box(845, 0, 1715, 536)

    /** From the side layout's car position to the centre layout's. */
    const val CENTRE_SHIFT_X = -720
    const val CENTRE_SHIFT_Y = -10

    /** One step of DiAuto's marker sliders moves the picture by this many panel pixels. */
    private const val STEP_X = 40
    private const val STEP_Y = 20

    private val HUD_NORMAL = HudWindow(Box(667, 235, 857, 356), 771, 321)
    private val HUD_AR = HudWindow(Box(704, 264, 872, 367), 788, 342)

    /** Frame pixels per HUD pixel. */
    private const val HUD_ZOOM = 1.8f

    fun isDashboard(width: Int, height: Int) = near(width, PANEL_WIDTH) && near(height, PANEL_HEIGHT)
    fun isHud(width: Int, height: Int) = near(width, HUD_WIDTH) && near(height, HUD_HEIGHT)
    private fun near(actual: Int, expected: Int) = abs(actual - expected) * 20 <= expected

    fun profile(density: Int): ClusterMapConfig.Profile {
        fun content(panel: Int) = (panel.toLong() * FRAME_WIDTH / PANEL_WIDTH).toInt()
        return ClusterMapConfig.Profile(
            codecResolution = ClusterMapConfig.RES_1920x1080,
            codecWidth = FRAME_WIDTH,
            codecHeight = FRAME_HEIGHT,
            widthMargin = 0,
            heightMargin = FRAME_HEIGHT - CONTENT_HEIGHT,
            contentWidth = FRAME_WIDTH,
            contentHeight = CONTENT_HEIGHT,
            density = density,
            contentInsets = ClusterMapConfig.Insets(
                top = content(SAFE.top),
                bottom = content(PANEL_HEIGHT - SAFE.bottom),
                left = content(SAFE.left),
                right = content(PANEL_WIDTH - SAFE.right),
            ),
        )
    }

    /** The whole video frame on a panel of this size; the blank margins fall above and below it. */
    fun frame(panelWidth: Int, panelHeight: Int): Box {
        val height = (panelWidth.toDouble() * FRAME_HEIGHT / FRAME_WIDTH).roundToInt()
        val top = (panelHeight - height) / 2
        return Box(0, top, panelWidth, top + height)
    }

    /** How far to move the picture, in panel pixels. */
    fun shift(centre: Boolean, markerX: Int, markerY: Int): Pair<Int, Int> =
        (if (centre) CENTRE_SHIFT_X else 0) + markerX.coerceIn(ClusterMapConfig.HORIZONTAL_STEPS) * STEP_X to
            (if (centre) CENTRE_SHIFT_Y else 0) + markerY.coerceIn(ClusterMapConfig.VERTICAL_STEPS) * STEP_Y

    fun hudWindow(ar: Boolean) = if (ar) HUD_AR else HUD_NORMAL

    /** The part of a frame copy, reduced [reduction] times, that fills [window] with the car on the car's place. */
    fun hudCrop(window: HudWindow, reduction: Int): Box {
        val scale = HUD_ZOOM / reduction
        val carX = CAR_X.toFloat() * FRAME_WIDTH / PANEL_WIDTH / reduction
        val carY = (CAR_Y.toFloat() * FRAME_WIDTH / PANEL_WIDTH + (FRAME_HEIGHT - CONTENT_HEIGHT) / 2) / reduction
        return Box(
            (carX - (window.carX - window.map.left) * scale).roundToInt(),
            (carY - (window.carY - window.map.top) * scale).roundToInt(),
            (carX + (window.map.right - window.carX) * scale).roundToInt(),
            (carY + (window.map.bottom - window.carY) * scale).roundToInt(),
        )
    }

    const val FRAME_W = FRAME_WIDTH
    const val FRAME_H = FRAME_HEIGHT
}
