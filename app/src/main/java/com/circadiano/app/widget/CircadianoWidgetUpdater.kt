package com.circadiano.app.widget

import android.appwidget.AppWidgetManager
import android.content.Context
import android.graphics.Bitmap
import androidx.glance.appwidget.updateAll
import com.circadiano.app.R
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.app.ui.DisplayUnits
import com.circadiano.core.model.TideExtremum
import com.circadiano.core.model.TideKind
import java.time.ZonedDateTime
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
    private const val KEY_FINGERPRINT = "render_fingerprint_v4"
    private const val KEY_LAST_REPAINT_AT = "last_repaint_at"
    private val clock = DateTimeFormatter.ofPattern("HH:mm")

    internal fun nextTideLabel(events: List<TideExtremum>, now: ZonedDateTime): String {
        val next = events.filter { it.at.isAfter(now) }.minByOrNull { it.at } ?: return ""
        val at = next.at.withZoneSameInstant(now.zone)
        val label = if (next.kind == TideKind.HIGH) "High" else "Low"
        val day = if (at.toLocalDate() == now.toLocalDate()) "" else at.format(DateTimeFormatter.ofPattern("EEE "))
        return "$label tide · $day${at.format(clock)}"
    }

    suspend fun updateInstalled(
        context: Context,
        state: CircadianoUiState,
        installed: InstalledWidgets = AndroidWidgetInventory(context).installed(),
        forcePng: Boolean = false,
    ) {
        if (!installed.needsPeriodicUpdate) return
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
        val primarySize = renderSize(appContext, installed.ids[CircadianoWidgetType.PRIMARY] ?: intArrayOf(), 1080, 300)
        val rhythmSize = renderSize(appContext, installed.ids[CircadianoWidgetType.RHYTHM] ?: intArrayOf(), 1080, 460)
        val fingerprint = if (installed.needsPrimaryBitmap || installed.needsRhythmBitmap) {
            WidgetRenderFingerprint.compute(state, installed, primarySize, rhythmSize)
        } else null
        val persistent = appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val requiredFilesExist = (!installed.needsPrimaryBitmap || files.primary.all(File::exists)) &&
            (!installed.needsRhythmBitmap || files.rhythm.all(File::exists))
        val redraw = forcePng || !requiredFilesExist || persistent.getString(KEY_FINGERPRINT, null) != fingerprint
        val errors = mutableListOf<Exception>()
        var repaintAt = persistent.getLong(KEY_LAST_REPAINT_AT, 0L).takeIf { it > 0L }

        if (redraw && fingerprint != null) {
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
                fun chart(palette: WidgetRailRenderer.WidgetPalette) = WidgetRailRenderer.renderDay(
                    state.solar, state.now, palette, primarySize.width, primarySize.height,
                )
                render(errors, files.primaryLight) { chart(WidgetRailRenderer.light) }
                render(errors, files.primaryDark) { chart(WidgetRailRenderer.dark) }
            }
            if (errors.isEmpty()) {
                persistent.edit().putString(KEY_FINGERPRINT, fingerprint).putLong(KEY_LAST_REPAINT_AT, renderedAt).commit()
                repaintAt = renderedAt
            }
        }

        removeOrphans(files, installed)
        val marine = state.marine
        val coast = marine?.takeIf { installed.needsMarine && state.coastAvailable }
        // A marine refresh must never advance the displayed weather timestamp.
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
                dayDescription = listOfNotNull(
                    state.solar.sunrise?.let { "Sunrise ${it.format(clock)}" },
                    state.solar.sunset?.let { "Sunset ${it.format(clock)}" },
                ).joinToString(", ").ifBlank { state.phaseName },
                rhythmDescription = with(state.windows) {
                    listOf(eating, focusMorning, focusAfternoon, workoutMorning, workoutAfternoon, windDown, sleep)
                        .joinToString(", ") { "${it.label} ${it.start.format(clock)} to ${it.end.format(clock)}" }
                },
                nextTide = coast?.let { nextTideLabel(it.tideExtrema, state.now) }.orEmpty(),
                uvCurrent = uvCurrent,
                provider = state.preferences.forecastProvider.label,
                airQuality = state.weather?.airQualityIndex?.toString().orEmpty(),
                uvPeak = uvPeak,
                phaseLine = state.phaseName,
                temperature = state.weather?.currentTemperatureC?.let(DisplayUnits::temperatureWhole) ?: unavailable,
                nextWindowLine = state.nextWindowEvent?.let {
                    appContext.getString(R.string.widget_next_window_line, it.at.format(clock), it.label, it.kind)
                } ?: unavailable,
                coastAvailable = coast != null,
                coastSea = marine?.seaSurfaceTemperatureC?.let(DisplayUnits::temperature) ?: unavailable,
                coastWaves = marine?.significantWaveHeightM?.let(DisplayUnits::waveHeight) ?: unavailable,
                coastTrend = marine?.seaLevelTrend?.name?.lowercase()?.replaceFirstChar(Char::uppercase).orEmpty(),
                rhythmImagePath = files.rhythmLight.absolutePath.takeIf { installed.needsRhythmBitmap && files.rhythmLight.exists() },
                primaryImagePath = files.primaryLight.absolutePath.takeIf { installed.needsPrimaryBitmap && files.primaryLight.exists() },
                rhythmImageDarkPath = files.rhythmDark.absolutePath.takeIf { installed.needsRhythmBitmap && files.rhythmDark.exists() },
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
            } catch (cancelled: kotlinx.coroutines.CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                errors += error
            }
        }
        update(installed.has(CircadianoWidgetType.NEXT)) { NextActionWidget().updateAll(appContext) }
        update(installed.has(CircadianoWidgetType.UV)) { UvIndexWidget().updateAll(appContext) }
        update(installed.has(CircadianoWidgetType.RHYTHM)) { RhythmWidget().updateAll(appContext) }
        update(installed.has(CircadianoWidgetType.COAST)) { CoastWidget().updateAll(appContext) }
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
        val maxWidth = ids.maxOf {
            manager.getAppWidgetOptions(it).getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH)
        }
        return chartSize((maxWidth * density).toInt(), defaultWidth, defaultHeight)
    }

    private fun removeOrphans(files: RenderFiles, installed: InstalledWidgets) {
        if (!installed.needsRhythmBitmap) files.rhythm.forEach(File::delete)
        if (!installed.needsPrimaryBitmap) files.primary.forEach(File::delete)
        val allowed = (if (installed.needsRhythmBitmap) files.rhythm else emptyList()) +
            (if (installed.needsPrimaryBitmap) files.primary else emptyList())
        files.dir.listFiles()?.filterNot { it in allowed }?.forEach(File::delete)
    }
}

data class RenderSize(val width: Int, val height: Int)

internal fun chartSize(requestedWidth: Int, designWidth: Int, designHeight: Int): RenderSize {
    val width = requestedWidth.takeIf { it > 0 }?.coerceIn(320, designWidth) ?: designWidth
    return RenderSize(width, width * designHeight / designWidth)
}

object WidgetRenderFingerprint {
    fun compute(
        state: CircadianoUiState,
        installed: InstalledWidgets,
        primary: RenderSize,
        rhythm: RenderSize,
    ): String {
        return compute(
            WidgetFingerprintInputs(
                localDate = state.now.toLocalDate().toString(),
                minuteOfDay = state.now.hour * 60 + state.now.minute,
                zoneId = state.now.zone.id,
                location = "${state.location.latitude},${state.location.longitude},${state.location.timeZoneId}",
                modelSettings = "${state.preferences}|${Locale.getDefault().toLanguageTag()}",
                windows = "${state.windows}|${state.spectral}",
                recommendation = "${state.recommendation}|${state.nextWindowEvent}",
                fetchedAt = "${state.weather?.fetchedAt}|${state.weather?.airQualityFetchedAt}|${state.marine?.fetchedAt}",
                latestSignalAt = state.signals.maxOfOrNull { it.recordedAt }?.toString(),
                widgets = installed.ids.mapValues { it.value.sorted() }.toString(),
                dimensions = "$primary|$rhythm",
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
    val primaryLight = File(dir, "primary.png")
    val primaryDark = File(dir, "primary_dark.png")
    val rhythm = listOf(rhythmLight, rhythmDark)
    val primary = listOf(primaryLight, primaryDark)
}

class WidgetRefreshException(val causes: List<Exception>) : Exception("${causes.size} widget operation(s) failed")
