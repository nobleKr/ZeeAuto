package com.andrerinas.openheadunit.vehicle

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.SystemClock
import android.view.View
import com.andrerinas.openheadunit.utils.AppLog

/** Reads the charge every few seconds. Without a value the car calls valid there is none. */
internal class ZeekrBattery(private val context: Context) {
    private var readAt = 0L
    private var logged: String? = null
    private var percent: Int? = null

    fun percent(): Int? {
        val now = SystemClock.elapsedRealtime()
        if (readAt != 0L && now - readAt < EVERY_MS) return percent
        readAt = now
        val valid = ZeekrCar.sensor(context, VALID)
        val value = ZeekrCar.sensor(context, PERCENT)
        percent = percent(valid, value)
        // Whether it can be read, not the level: that would be a line for every percent.
        val line = "valid=$valid readable=${percent != null}"
        if (line != logged) {
            logged = line
            AppLog.i("ZeekrBattery: $line")
        }
        return percent
    }

    companion object {
        /** The number ZeePlay reads. */
        private const val PERCENT = 4210688
        private const val VALID = 4218368
        private const val EVERY_MS = 3_000L

        /** The car gives the flag as the bits of a float; a plain 1 is taken as well. */
        internal fun percent(valid: Float?, value: Float?): Int? {
            if (valid == null || value == null || (valid.toRawBits() != 1 && valid != 1f)) return null
            return value.takeIf { it in 0f..100f }?.toInt()
        }
    }
}

/** A small battery with its level in numbers. Black is not lit on the glass. */
internal class ZeekrBatteryView(context: Context) : View(context) {
    private var percent = 0
    private val line = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }
    private val solid = Paint(Paint.ANTI_ALIAS_FLAG)
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { typeface = Typeface.create("sans-serif-condensed", Typeface.BOLD) }

    fun show(level: Int) {
        if (level == percent) return
        percent = level
        invalidate()
    }

    override fun onDraw(canvas: Canvas) {
        val h = height.toFloat()
        val stroke = h / 16
        val top = h * 0.24f
        val bottom = h * 0.76f
        val body = h * 0.9f
        val colour = colour(percent)
        for (paint in listOf(line, solid, text)) paint.color = colour
        line.strokeWidth = stroke
        canvas.drawRoundRect(stroke, top, body, bottom, stroke * 2, stroke * 2, line)
        canvas.drawRect(body + stroke / 2, h * 0.4f, body + stroke * 2, h * 0.6f, solid)
        val inside = body - stroke * 5
        canvas.drawRect(stroke * 3, top + stroke * 2, stroke * 3 + inside * percent / 100, bottom - stroke * 2, solid)
        text.textSize = h * 0.8f
        canvas.drawText("$percent%", body + stroke * 5, h / 2 - (text.ascent() + text.descent()) / 2, text)
    }

    companion object {
        internal fun colour(percent: Int) = when {
            percent <= 10 -> Color.rgb(255, 96, 80)
            percent <= 20 -> Color.rgb(255, 196, 64)
            else -> Color.WHITE
        }
    }
}
