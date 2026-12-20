package com.circadiano.app.widget

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import com.circadiano.app.ui.DisplayUnits
import com.circadiano.core.model.CircadianWindows
import com.circadiano.core.model.MarineSnapshot
import com.circadiano.core.model.SolarSnapshot
import com.circadiano.core.model.TideKind
import com.circadiano.core.model.TimeWindow
import java.time.Duration
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

object WidgetRailRenderer {
    private val clock = DateTimeFormatter.ofPattern("HH:mm")

    private const val EATING = 0xFF5FA86A.toInt()
    private const val FOCUS = 0xFF3D8FB5.toInt()
    private const val WORKOUT = 0xFF7B5EA7.toInt()
    private const val WIND = 0xFF2F5D45.toInt()
    private const val SLEEP = 0xFF1E3A5F.toInt()
    private const val VITD = 0xFFD4A017.toInt()
    private const val HIGH_BLUE = 0xFF5C79AA.toInt()
    private const val LOW_RED = 0xFFC45C4A.toInt()

    data class WidgetPalette(
        val background: Int,
        val ink: Int,
        val muted: Int,
        val card: Int,
        val track: Int,
        val nowLine: Int,
    )

    val light = WidgetPalette(
        background = 0xFFF7F1E4.toInt(),
        ink = 0xFF26342D.toInt(),
        muted = 0xFF535F58.toInt(),
        card = 0xFFFFFAF1.toInt(),
        track = 0x3326342D,
        nowLine = 0xFF26342D.toInt(),
    )

    val dark = WidgetPalette(
        background = 0xFF0F1010.toInt(),
        ink = 0xFFF4EADB.toInt(),
        muted = 0xFFC4CFC5.toInt(),
        card = 0xFF171817.toInt(),
        track = 0x55F4EADB,
        nowLine = 0xFFF4EADB.toInt(),
    )

    fun renderRhythm(
        windows: CircadianWindows,
        now: ZonedDateTime,
        palette: WidgetPalette = light,
        width: Int = 1080,
        height: Int = 640,
        vitD: TimeWindow? = null,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(palette.background)
        // Keep geometry in design coordinates even on mdpi and resized launchers.
        val designHeight = if (vitD == null) 460f else 540f
        c.scale(width / 1080f, height / designHeight)
        drawRhythmRows(c, windows, vitD, now, 12f, 1068f, 8f, designHeight - 8f, palette)
        return bmp
    }

    private fun drawRhythmRows(
        c: Canvas,
        windows: CircadianWindows,
        vitD: TimeWindow?,
        now: ZonedDateTime,
        left: Float,
        right: Float,
        top: Float,
        bottom: Float,
        palette: WidgetPalette,
    ) {
        val rows = buildList {
            if (vitD != null) add(Triple("Vit D", listOf(vitD), VITD))
            add(Triple("Eating", listOf(windows.eating), EATING))
            add(Triple("Focus", listOf(windows.focusMorning, windows.focusAfternoon), FOCUS))
            add(Triple("Workout", listOf(windows.workoutMorning, windows.workoutAfternoon), WORKOUT))
            add(Triple("Wind-down", listOf(windows.windDown), WIND))
            add(Triple("Sleep", listOf(windows.sleep), SLEEP))
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.ink
            textSize = 30f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val timePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.muted
            textSize = 24f
            textAlign = Paint.Align.RIGHT
        }
        val trackPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.track
            strokeWidth = 5f
            strokeCap = Paint.Cap.ROUND
        }
        val nowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.nowLine
            strokeWidth = 3f
        }
        val rowH = (bottom - top) / rows.size
        val labelW = 190f
        val timeW = 210f
        val trackLeft = left + labelW
        val trackRight = right - timeW

        rows.forEachIndexed { index, (label, bands, color) ->
            val cy = top + index * rowH + rowH * 0.45f
            c.drawText(label, left, cy + 10f, labelPaint)
            c.drawLine(trackLeft, cy, trackRight, cy, trackPaint)
            val bandPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color
                strokeWidth = 14f
                strokeCap = Paint.Cap.ROUND
                alpha = 230
            }
            bands.forEach { window ->
                val s = minuteFraction(window.start)
                val e = minuteFraction(window.end)
                val w = trackRight - trackLeft
                if (e >= s) {
                    c.drawLine(trackLeft + s * w, cy, trackLeft + e * w, cy, bandPaint)
                } else {
                    c.drawLine(trackLeft + s * w, cy, trackRight, cy, bandPaint)
                    c.drawLine(trackLeft, cy, trackLeft + e * w, cy, bandPaint)
                }
            }
            val nowX = trackLeft + minuteFraction(now) * (trackRight - trackLeft)
            c.drawLine(nowX, cy - 16f, nowX, cy + 16f, nowPaint)
            val timeText = when {
                bands.isEmpty() -> "—"
                bands.size == 1 -> "${bands[0].start.format(clock)}–${bands[0].end.format(clock)}"
                else -> bands.joinToString("  ") { "${it.start.format(clock)}–${it.end.format(clock)}" }
            }
            // Second line for dual windows if long
            if (bands.size > 1) {
                c.drawText(
                    "${bands[0].start.format(clock)}–${bands[0].end.format(clock)}",
                    right,
                    cy - 6f,
                    timePaint,
                )
                c.drawText(
                    "${bands[1].start.format(clock)}–${bands[1].end.format(clock)}",
                    right,
                    cy + 22f,
                    timePaint,
                )
            } else {
                c.drawText(timeText, right, cy + 8f, timePaint)
            }
        }
    }

    fun renderCoast(
        marine: MarineSnapshot,
        solar: SolarSnapshot,
        now: ZonedDateTime,
        palette: WidgetPalette = light,
        width: Int = 900,
        height: Int = 280,
    ): Bitmap {
        val bmp = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(palette.background)
        c.scale(width / 900f, height / 280f)
        val title = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.muted
            textSize = 26f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val value = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.ink
            textSize = 32f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val small = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.muted
            textSize = 24f
        }
        c.drawText("COAST", 28f, 40f, title)

        val start = solar.civilDawn ?: solar.sunrise ?: now.toLocalDate().atStartOfDay(now.zone)
        val end = solar.civilDusk ?: solar.sunset ?: start.plusHours(16)
        val total = Duration.between(start, end).toMinutes().coerceAtLeast(1).toFloat()
        fun frac(t: ZonedDateTime) = (Duration.between(start, t).toMinutes().toFloat() / total).coerceIn(0f, 1f)

        val left = 40f
        val right = 900f - 40f
        val y = 100f
        c.drawLine(left, y, right, y, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = palette.track
            strokeWidth = 8f
            strokeCap = Paint.Cap.ROUND
        })
        marine.tideExtrema.filter { !it.at.isBefore(start) && !it.at.isAfter(end) }.forEach { mark ->
            val x = left + frac(mark.at) * (right - left)
            val color = if (mark.kind == TideKind.HIGH) HIGH_BLUE else LOW_RED
            c.drawCircle(x, y, 12f, Paint(Paint.ANTI_ALIAS_FLAG).apply { this.color = color })
        }
        val nowX = left + frac(now) * (right - left)
        c.drawLine(nowX, y - 28f, nowX, y + 28f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = palette.nowLine; strokeWidth = 3f })

        val sea = marine.seaSurfaceTemperatureC?.let(DisplayUnits::temperatureWhole) ?: "—"
        val waves = marine.significantWaveHeightM?.let(DisplayUnits::waveHeight) ?: "—"
        val trend = marine.seaLevelTrend.name.lowercase().replaceFirstChar(Char::uppercase)
        c.drawText("SEA $sea", 28f, 210f, value)
        c.drawText("WAVES $waves", 315f, 210f, value)
        c.drawText(trend.uppercase(), 650f, 210f, value)
        return bmp
    }

    private fun minuteFraction(time: ZonedDateTime): Float =
        ((time.hour * 60 + time.minute) / 1440f).coerceIn(0f, 1f)
}
