package com.circadiano.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import androidx.glance.appwidget.updateAll
import com.circadiano.app.R
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.app.ui.DisplayUnits
import java.io.File
import java.io.FileOutputStream
import java.nio.charset.StandardCharsets
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.time.format.DateTimeFormatter
import java.util.Locale

object CircadianoWidgetUpdater {
    private const val PREFS = "circadiano_widget_persist"
    private const val KEY_FINGERPRINT = "render_fingerprint_v2"
    private const val KEY_LAST_REPAINT_AT = "last_repaint_at"
    private val clock = DateTimeFormatter.ofPattern("HH:mm")

    suspend fun updateInstalled(
        context: Context,
        state: CircadianoUiState,
        installed: InstalledWidgets = AndroidWidgetInventory(context).installed(),
        forcePng: Boolean = false,
    ) {
        if (!installed.any) return
        val appContext = context.applicationContext
        val unavailable = appContext.getString(R.string.value_unavailable)
        val next = state.recommendation?.displayTitle
            ?: state.nextSolarTransition?.let { "${it.first} ${it.second.format(clock)}" }
            ?: appContext.getString(R.string.widget_open_circadiano)
        val uvCurrent = state.weather?.currentUvi?.let { String.format(Locale.ROOT, "%.1f", it) } ?: unavailable
        val uvPeak = state.weather?.peakUvi?.let {
            appContext.getString(
                R.string.widget_uv_peak,
                String.format(Locale.ROOT, "%.1f", it.value),
                it.at.format(clock),
            )
        }.orEmpty()

        val dir = File(appContext.filesDir, "widgets").apply { mkdirs() }
        val files = RenderFiles(dir)
        val primarySize = renderSize(appContext, installed.ids[CircadianoWidgetType.PRIMARY] ?: intArrayOf(), 1080, 960)
        val rhythmSize = renderSize(appContext, installed.ids[CircadianoWidgetType.RHYTHM] ?: intArrayOf(), 1080, 640)
        val coastSize = renderSize(appContext, installed.ids[CircadianoWidgetType.COAST] ?: intArrayOf(), 900, 280)
        val fingerprint = WidgetRenderFingerprint.compute(state, installed, primarySize, rhythmSize, coastSize)
        val persistent = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val requiredFilesExist = (!installed.needsPrimaryBitmap || files.primary.all(File::exists)) &&
            (!installed.needsRhythmBitmap || files.rhythm.all(File::exists)) &&
            (!installed.needsCoastBitmap || !state.coastAvailable || files.coast.all(File::exists))
        val redraw = forcePng || !requiredFilesExist || persistent.getString(KEY_FINGERPRINT, null) != fingerprint
        val errors = mutableListOf<Exception>()
        var repaintAt = persistent.getLong(KEY_LAST_REPAINT_AT, 0L).takeIf { it > 0L }

        if (redraw) {
            val renderedAt = System.currentTimeMillis()
            if (installed.needsRhythmBitmap) {
                render(errors, files.rhythmLight) {
                    WidgetRailRenderer.renderRhythm(state.windows, state.now, width = rhythmSize.width, height = rhythmSize.height)
                }
                render(errors, files.rhythmDark) {
                    WidgetRailRenderer.renderRhythm(state.windows, state.now, WidgetRailRenderer.dark, rhythmSize.width, rhythmSize.height)
                }
            }
            if (installed.needsPrimaryBitmap) {
                render(errors, files.primaryLight) {
                    WidgetRailRenderer.renderPrimaryDay(
                        state.now, state.weather?.currentTemperatureC, state.weather?.currentUvi,
                        state.weather?.airQualityIndex, next, state.nextWindowEvent, state.windows, state.spectral,
                        width = primarySize.width, height = primarySize.height,
                    )
                }
                render(errors, files.primaryDark) {
                    WidgetRailRenderer.renderPrimaryDay(
                        state.now, state.weather?.currentTemperatureC, state.weather?.currentUvi,
                        state.weather?.airQualityIndex, next, state.nextWindowEvent, state.windows, state.spectral,
                        WidgetRailRenderer.dark, primarySize.width, primarySize.height,
                    )
                }
            }
            if (installed.needsCoastBitmap && state.coastAvailable && state.marine != null) {
                render(errors, files.coastLight) {
                    WidgetRailRenderer.renderCoast(state.marine, state.solar, state.now, width = coastSize.width, height = coastSize.height)
                }
                render(errors, files.coastDark) {
                    WidgetRailRenderer.renderCoast(state.marine, state.solar, state.now, WidgetRailRenderer.dark, coastSize.width, coastSize.height)
                }
            }
            if (errors.isEmpty()) {
                persistent.edit().putString(KEY_FINGERPRINT, fingerprint).putLong(KEY_LAST_REPAINT_AT, renderedAt).commit()
                repaintAt = renderedAt
            }
        }

        removeOrphans(files, installed, state.coastAvailable)
        val marine = state.marine
        val coastAvailable = installed.needsCoastBitmap && state.coastAvailable && marine != null
        // The primary widget is the only current timestamp consumer and displays weather, so it
        // must never label a newer Coast fetch as the freshness of its weather values.
        val dataFetchedAt = when {
            installed.needsPrimaryBitmap -> state.weather?.fetchedAt
            installed.needsWeather -> state.weather?.fetchedAt
            installed.needsMarine -> state.marine?.fetchedAt
            else -> null
        }?.toEpochMilli()
        WidgetStateStore.write(
            appContext,
            WidgetSnapshot(
                nextTitle = next,
                uvCurrent = uvCurrent,
                uvPeak = uvPeak,
                phaseLine = state.phaseName,
                temperature = state.weather?.currentTemperatureC?.let(DisplayUnits::temperatureWhole) ?: unavailable,
                nextWindowLine = state.nextWindowEvent?.let {
                    val minutes = java.time.Duration.between(state.now, it.at).toMinutes().coerceAtLeast(0)
                    val relative = if (minutes >= 60) {
                        appContext.getString(R.string.widget_duration_hours_minutes, minutes / 60, minutes % 60)
                    } else {
                        appContext.getString(R.string.widget_duration_minutes, minutes)
                    }
                    appContext.getString(R.string.widget_next_window_line, relative, it.label, it.kind)
                } ?: unavailable,
                coastAvailable = coastAvailable,
                coastSea = marine?.seaSurfaceTemperatureC?.let(DisplayUnits::temperature) ?: unavailable,
                coastWaves = marine?.significantWaveHeightM?.let(DisplayUnits::waveHeight) ?: unavailable,
                coastTrend = marine?.seaLevelTrend?.name?.lowercase()?.replaceFirstChar(Char::uppercase).orEmpty(),
                rhythmImagePath = files.rhythmLight.absolutePath.takeIf { installed.needsRhythmBitmap && files.rhythmLight.exists() },
                coastImagePath = files.coastLight.absolutePath.takeIf { coastAvailable && files.coastLight.exists() },
                primaryImagePath = files.primaryLight.absolutePath.takeIf { installed.needsPrimaryBitmap && files.primaryLight.exists() },
                rhythmImageDarkPath = files.rhythmDark.absolutePath.takeIf { installed.needsRhythmBitmap && files.rhythmDark.exists() },
                coastImageDarkPath = files.coastDark.absolutePath.takeIf { coastAvailable && files.coastDark.exists() },
                primaryImageDarkPath = files.primaryDark.absolutePath.takeIf { installed.needsPrimaryBitmap && files.primaryDark.exists() },
                timeZoneId = state.now.zone.id,
                renderedAtMillis = repaintAt,
                dataFetchedAtMillis = dataFetchedAt,
            ),
        )

        suspend fun update(enabled: Boolean, block: suspend () -> Unit) {
            if (!enabled) return
            try {
                block()
            } catch (error: Exception) {
                errors += error
            }
        }
        update(installed.has(CircadianoWidgetType.NEXT)) { NextActionWidget().updateAll(appContext) }
        update(installed.has(CircadianoWidgetType.UV)) { UvIndexWidget().updateAll(appContext) }
        update(installed.has(CircadianoWidgetType.RHYTHM)) { RhythmWidget().updateAll(appContext) }
        update(installed.has(CircadianoWidgetType.COAST)) { CoastWidget().updateAll(appContext) }
        update(installed.has(CircadianoWidgetType.SIGNAL)) { SignalWidget().updateAll(appContext) }
        if (installed.has(CircadianoWidgetType.PRIMARY)) {
            try {
                PrimaryDayWidgetReceiver.renderAll(appContext)
            } catch (error: Exception) {
                errors += error
            }
        }
        if (errors.isNotEmpty()) throw WidgetRefreshException(errors)
    }

    suspend fun clear(context: Context) {
        WidgetStateStore.clear(context)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        val dir = File(context.filesDir, "widgets")
        dir.listFiles()?.forEach { it.delete() }
        dir.delete()
    }

    private fun render(errors: MutableList<Exception>, file: File, producer: () -> Bitmap) {
        try {
            writePng(producer(), file)
        } catch (error: Exception) {
            errors += error
        }
    }

    private fun writePng(bitmap: Bitmap, file: File) {
        val temporary = File(file.parentFile, ".${file.name}.${System.nanoTime()}.tmp")
        try {
            FileOutputStream(temporary).use { output ->
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 92, output)) { "PNG compression failed" }
                output.fd.sync()
            }
            try {
                Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (_: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            bitmap.recycle()
            if (temporary.exists()) temporary.delete()
        }
    }

    private fun renderSize(context: Context, ids: IntArray, defaultWidth: Int, defaultHeight: Int): RenderSize {
        if (ids.isEmpty()) return RenderSize(defaultWidth, defaultHeight)
        val manager = AppWidgetManager.getInstance(context)
        val density = context.resources.displayMetrics.density
        val widths = ids.map { manager.getAppWidgetOptions(it).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH) }
        val heights = ids.map { manager.getAppWidgetOptions(it).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) }
        val width = ((widths.maxOrNull() ?: 0) * density).toInt().takeIf { it > 0 } ?: defaultWidth
        val height = ((heights.maxOrNull() ?: 0) * density).toInt().takeIf { it > 0 } ?: defaultHeight
        return RenderSize(width.coerceIn(320, 1080), height.coerceIn(160, 960))
    }

    private fun removeOrphans(files: RenderFiles, installed: InstalledWidgets, coastAvailable: Boolean) {
        if (!installed.needsRhythmBitmap) files.rhythm.forEach(File::delete)
        if (!installed.needsPrimaryBitmap) files.primary.forEach(File::delete)
        if (!installed.needsCoastBitmap || !coastAvailable) files.coast.forEach(File::delete)
        val allowed = (if (installed.needsRhythmBitmap) files.rhythm else emptyList()) +
            (if (installed.needsPrimaryBitmap) files.primary else emptyList()) +
            (if (installed.needsCoastBitmap && coastAvailable) files.coast else emptyList())
        files.dir.listFiles()?.filterNot { it in allowed }?.forEach(File::delete)
    }
}

data class RenderSize(val width: Int, val height: Int)

object WidgetRenderFingerprint {
    fun compute(
        state: CircadianoUiState,
        installed: InstalledWidgets,
        primary: RenderSize,
        rhythm: RenderSize,
        coast: RenderSize,
    ): String {
        return compute(
            WidgetFingerprintInputs(
                localDate = state.now.toLocalDate().toString(),
                minuteOfDay = state.now.hour * 60 + state.now.minute,
                zoneId = state.now.zone.id,
                location = "${state.location.latitude},${state.location.longitude},${state.location.timeZoneId}",
                modelSettings = state.preferences.toString(),
                windows = "${state.windows}|${state.spectral}",
                recommendation = "${state.recommendation}|${state.nextWindowEvent}",
                fetchedAt = "${state.weather?.fetchedAt}|${state.weather?.airQualityFetchedAt}|${state.marine?.fetchedAt}",
                latestSignalAt = state.signals.maxOfOrNull { it.recordedAt }?.toString(),
                widgets = installed.ids.mapValues { it.value.sorted() }.toString(),
                dimensions = "$primary|$rhythm|$coast",
            ),
        )
    }

    internal fun compute(inputs: WidgetFingerprintInputs): String {
        val source = inputs.toString()
        return MessageDigest.getInstance("SHA-256")
            .digest(source.toByteArray(StandardCharsets.UTF_8))
            .joinToString("") { "%02x".format(Locale.ROOT, it.toInt() and 0xff) }
    }
}

internal data class WidgetFingerprintInputs(
    val localDate: String,
    val minuteOfDay: Int,
    val zoneId: String,
    val location: String,
    val modelSettings: String,
    val windows: String,
    val recommendation: String,
    val fetchedAt: String,
    val latestSignalAt: String?,
    val widgets: String,
    val dimensions: String,
)

private data class RenderFiles(val dir: File) {
    val rhythmLight = File(dir, "rhythm.png")
    val rhythmDark = File(dir, "rhythm_dark.png")
    val coastLight = File(dir, "coast.png")
    val coastDark = File(dir, "coast_dark.png")
    val primaryLight = File(dir, "primary.png")
    val primaryDark = File(dir, "primary_dark.png")
    val rhythm = listOf(rhythmLight, rhythmDark)
    val coast = listOf(coastLight, coastDark)
    val primary = listOf(primaryLight, primaryDark)
}

class WidgetRefreshException(val causes: List<Exception>) : Exception("${causes.size} widget operation(s) failed")
