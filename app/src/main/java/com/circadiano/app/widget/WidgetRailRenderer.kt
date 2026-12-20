package com.circadiano.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import com.circadiano.core.model.CircadianWindows
import com.circadiano.core.model.PolarState
import com.circadiano.core.model.SolarSnapshot
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object WidgetRailRenderer {
    private val clock = DateTimeFormatter.ofPattern("HH:mm")

    private val medium = Typeface.create("sans-serif-medium", Typeface.NORMAL)
    private val hourLabels = listOf("00", "06", "12", "18", "24")

    data class WidgetPalette(
        val background: Int,
        val ink: Int,
        val muted: Int,
        val track: Int,
        val nowLine: Int,
    )

    val light = WidgetPalette(
        background = 0xFFFAF5E9.toInt(),
        ink = 0xFF26342D.toInt(),
        muted = 0xFF535F58.toInt(),
        track = 0x3026342D,
        nowLine = 0xFF26342D.toInt(),
    )

    val dark = WidgetPalette(
        background = 0xFF202923.toInt(),
        ink = 0xFFF4EADB.toInt(),
        muted = 0xFFC4CFC5.toInt(),
        track = 0x38F4EADB,
        nowLine = 0xFFF4EADB.toInt(),
    )

    fun renderDay(
        solar: SolarSnapshot,
        now: ZonedDateTime,
        palette: WidgetPalette = light,
        width: Int = 900,
        height: Int = 250,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        canvas.scale(width / 264f, height / 73f)

        val isDark = Color.luminance(palette.background) < 0.5f
        val gold = if (isDark) 0xFFF2BA60.toInt() else 0xFFB36C19.toInt()
        val left = 7f
        val right = 257f
        val center = (left + right) / 2f
        val railY = 38f
        val rise = solar.sunrise
        val set = solar.sunset
        val track = linePaint(palette.track, 2.5f)
        val daylight = linePaint(gold, 5f)
        val twilight = linePaint(gold, 3.5f).apply { alpha = 115 }
        val value = textPaint(palette.ink, 15f, medium)
        val label = textPaint(palette.muted, 10.5f)

        canvas.drawLine(left, railY, right, railY, track)
        when (solar.polarState) {
            PolarState.NORMAL -> {
                if (rise != null && set != null) {
                    solar.civilDawn?.takeIf { it.isBefore(rise) }?.let {
                        drawBand(canvas, it, rise, left, right, railY, twilight)
                    }
                    solar.civilDusk?.takeIf { it.isAfter(set) }?.let {
                        drawBand(canvas, set, it, left, right, railY, twilight)
                    }
                    drawBand(canvas, rise, set, left, right, railY, daylight)
                    canvas.drawText("Sunrise", left, 18f, label)
                    canvas.drawText(rise.format(clock), left + label.measureText("Sunrise") + 6f, 18f, value)
                    val setTime = set.format(clock)
                    val setX = right - value.measureText(setTime)
                    canvas.drawText("Sunset", setX - label.measureText("Sunset") - 6f, 18f, label)
                    canvas.drawText(setTime, setX, 18f, value)
                }
            }
            PolarState.POLAR_DAY -> {
                canvas.drawLine(left, railY, right, railY, daylight)
                value.textAlign = Paint.Align.CENTER
                canvas.drawText("Midnight sun", center, 18f, value)
            }
            PolarState.POLAR_NIGHT -> {
                value.textAlign = Paint.Align.CENTER
                canvas.drawText("Polar night", center, 18f, value)
            }
        }

        val solarNow = now.withZoneSameInstant(solar.solarNoon.zone)
        val nowX = left + minuteFraction(solarNow) * (right - left)
        val isDaylight = solar.polarState == PolarState.POLAR_DAY ||
            (rise != null && set != null && !now.isBefore(rise) && now.isBefore(set))
        val marker = linePaint(palette.nowLine, 1.3f)
        canvas.drawLine(nowX, railY - 9f, nowX, railY + 9f, marker)
        canvas.drawCircle(nowX, railY, 5.3f, marker)
        marker.color = if (isDaylight) gold else palette.background
        canvas.drawCircle(nowX, railY, 3.7f, marker)

        drawHours(canvas, left, right, 50f, 63f, palette, 10.5f)
        return bitmap
    }

    fun renderRhythm(
        windows: CircadianWindows,
        now: ZonedDateTime,
        palette: WidgetPalette = light,
        width: Int = 1080,
        height: Int = 460,
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        val isDark = Color.luminance(palette.background) < 0.5f
        fun rail(light: Long, dark: Long) = (if (isDark) dark else light).toInt()
        val rows = listOf(
            Triple("Eating", listOf(windows.eating), rail(0xFF3F7951, 0xFF9AC293)),
            Triple("Focus", listOf(windows.focusMorning, windows.focusAfternoon), rail(0xFF317995, 0xFF80B8CB)),
            Triple("Workout", listOf(windows.workoutMorning, windows.workoutAfternoon), rail(0xFF805CA4, 0xFFC6A7E0)),
            Triple("Wind-down", listOf(windows.windDown), rail(0xFF9B5E31, 0xFFE2AC7F)),
            Triple("Sleep", listOf(windows.sleep), rail(0xFF566E9B, 0xFF9CAEDD)),
        )
        canvas.scale(width / 264f, height / 112f)

        val label = textPaint(palette.ink, 12.5f, medium)
        val time = textPaint(palette.ink, 11.5f).apply { textAlign = Paint.Align.RIGHT }
        val track = linePaint(palette.track, 2f)
        val band = linePaint(palette.ink, 3.4f)
        val nowLine = linePaint(palette.nowLine, 0.9f).apply { alpha = 165 }
        val left = 80f
        val right = 180f
        val zone = windows.eating.start.zone
        val nowX = left + minuteFraction(now.withZoneSameInstant(zone)) * (right - left)
        var rowTop = 1f
        for ((name, windowsInRow, color) in rows) {
            val rowHeight = if (windowsInRow.size == 1) 15f else 25f
            val y = rowTop + rowHeight / 2
            val labelBaseline = y - (label.ascent() + label.descent()) / 2f
            val timeBaseline = y - (time.ascent() + time.descent()) / 2f
            canvas.drawText(name, 5f, labelBaseline, label)
            canvas.drawLine(left, y, right, y, track)
            band.color = color
            windowsInRow.forEachIndexed { index, window ->
                val start = window.start.withZoneSameInstant(zone)
                val end = window.end.withZoneSameInstant(zone)
                drawBand(canvas, start, end, left, right, y, band)
                val baseline = if (windowsInRow.size == 1) timeBaseline else timeBaseline + (index - 0.5f) * 12f
                canvas.drawText("${start.format(clock)}–${end.format(clock)}", 259f, baseline, time)
            }
            rowTop += rowHeight
        }
        canvas.drawLine(nowX, 4f, nowX, rowTop - 2f, nowLine)
        canvas.drawCircle(nowX, 4f, 1.6f, nowLine)
        drawHours(canvas, left, right, rowTop - 1f, rowTop + 12f, palette, 9.5f)
        return bitmap
    }

    private fun drawBand(
        canvas: Canvas,
        start: ZonedDateTime,
        end: ZonedDateTime,
        left: Float,
        right: Float,
        y: Float,
        paint: Paint,
    ) {
        // Compare wall-clock times so the axis stays at 00–24 on DST transition days.
        val startTime = start.toLocalTime()
        val endTime = end.toLocalTime()
        val dayCount = end.toLocalDate().toEpochDay() - start.toLocalDate().toEpochDay()
        val startX = left + minuteFraction(start) * (right - left)
        val endX = left + minuteFraction(end) * (right - left)
        when {
            !end.isAfter(start) -> return
            dayCount > 1 || (dayCount == 1L && endTime >= startTime) ->
                canvas.drawLine(left, y, right, y, paint)
            dayCount == 1L -> {
                canvas.drawLine(startX, y, right, y, paint)
                canvas.drawLine(left, y, endX, y, paint)
            }
            else -> canvas.drawLine(startX, y, endX, y, paint)
        }
    }

    private fun drawHours(
        canvas: Canvas,
        left: Float,
        right: Float,
        top: Float,
        baseline: Float,
        palette: WidgetPalette,
        size: Float,
    ) {
        val label = textPaint(palette.muted, size).apply { textAlign = Paint.Align.CENTER }
        val tick = linePaint(palette.track, 1f)
        hourLabels.forEachIndexed { index, hour ->
            val x = left + (right - left) * index / hourLabels.lastIndex
            canvas.drawLine(x, top, x, top + 2.5f, tick)
            canvas.drawText(hour, x, baseline, label)
        }
    }

    private fun linePaint(color: Int, width: Float) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        this.color = color
        strokeWidth = width
        strokeCap = Paint.Cap.ROUND
    }

    private fun textPaint(color: Int, size: Float, face: Typeface = Typeface.SANS_SERIF) =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            this.color = color
            textSize = size
            typeface = face
            fontFeatureSettings = "'tnum'"
        }

    private fun minuteFraction(time: ZonedDateTime): Float =
        time.toLocalTime().toSecondOfDay() / 86_400f
}
