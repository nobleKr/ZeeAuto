package com.andrerinas.openheadunit.vehicle

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.View

/**
 * A grid over the dashboard map, in panel pixels, so that a photo shows which part of the panel the car lets
 * through and where the phone put the car. Green is the side layout's window and stock car position, blue the
 * middle layout's, pink the area the phone was given. From ZeePlay's ZeekrClusterGridView.
 */
internal class ZeekrGridView(context: Context, private val dashboard: ZeekrMapLayout.Dashboard) : View(context) {
    private val thin = Paint().apply { color = Color.argb(160, 255, 255, 255); strokeWidth = 1f }
    private val thick = Paint().apply { color = Color.YELLOW; strokeWidth = 3f }
    private val label = Paint().apply { color = Color.WHITE; textSize = 22f; isAntiAlias = true }
    private val side = frame(Color.GREEN)
    private val centre = frame(Color.CYAN)
    private val phone = frame(Color.MAGENTA)

    private fun frame(line: Int) = Paint().apply { color = line; style = Paint.Style.STROKE; strokeWidth = 4f }

    override fun onDraw(canvas: Canvas) {
        // Dim enough to read the numbers, clear enough to see the map's own car.
        canvas.drawColor(Color.argb(90, 0, 0, 0))
        val w = dashboard.width.toFloat()
        val h = dashboard.height.toFloat()
        for (x in 0..dashboard.width step 50) {
            canvas.drawLine(x.toFloat(), 0f, x.toFloat(), h, if (x % 500 == 0) thick else thin)
            if (x % 100 == 0) for (y in floatArrayOf(24f, h / 2 + 10, h - 6)) canvas.drawText("$x", x + 3f, y, label)
        }
        for (y in 0..dashboard.height step 50) {
            canvas.drawLine(0f, y.toFloat(), w, y.toFloat(), if (y % 500 == 0) thick else thin)
            if (y % 100 == 0) for (x in 40..dashboard.width step 400) canvas.drawText("y$y", x.toFloat(), y - 4f, label)
        }
        box(canvas, dashboard.safe, phone)
        box(canvas, dashboard.window, side)
        car(canvas, dashboard.car, side)
        dashboard.centre?.let {
            box(canvas, it, centre)
            car(canvas, dashboard.centreCar, centre)
        }
    }

    private fun box(canvas: Canvas, box: ZeekrMapLayout.Box, paint: Paint) =
        canvas.drawRect(box.left.toFloat(), box.top + 2f, box.right.toFloat(), box.bottom - 2f, paint)

    private fun car(canvas: Canvas, spot: ZeekrMapLayout.Spot, paint: Paint) {
        val x = spot.x.toFloat()
        val y = spot.y.toFloat()
        canvas.drawCircle(x, y, 18f, paint)
        canvas.drawLine(x - 30, y, x + 30, y, paint)
        canvas.drawLine(x, y - 30, x, y + 30, paint)
    }
}
