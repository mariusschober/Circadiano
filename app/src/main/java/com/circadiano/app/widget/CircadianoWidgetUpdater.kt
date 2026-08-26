package com.circadiano.app.widget

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import androidx.glance.appwidget.updateAll
import com.circadiano.app.ui.CircadianoUiState
import com.circadiano.app.ui.DisplayUnits
import java.io.File
import java.io.FileOutputStream
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

object CircadianoWidgetUpdater {
    private const val TAG = "CircadianoWidgets"
    private const val PREFS = "circadiano_widget_persist"
    private const val KEY_LAST_PNG_MINUTE = "last_png_minute"
    private const val KEY_LAST_REPAINT_AT = "last_repaint_at"
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val clock = DateTimeFormatter.ofPattern("HH:mm")
    @Volatile private var lastPngMinute = -1
    @Volatile private var initialized = false

    private fun ensureInitialized(context: Context) {
        if (initialized) return
        synchronized(this) {
            if (initialized) return
            lastPngMinute = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getInt(KEY_LAST_PNG_MINUTE, -1)
            initialized = true
        }
    }

    private fun persistMinute(context: Context, minute: Int, repaintAt: Long) {
        lastPngMinute = minute
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_LAST_PNG_MINUTE, minute)
            .putLong(KEY_LAST_REPAINT_AT, repaintAt)
            .apply()
    }

    fun updateAll(context: Context, state: CircadianoUiState, forcePng: Boolean = false) {
        val appContext = context.applicationContext
        scope.launch {
            ensureInitialized(appContext)
            val next = state.recommendation?.displayTitle
                ?: state.nextSolarTransition?.let { "${it.first} ${it.second.format(clock)}" }
                ?: "Open Circadiano"
            val uvCurrent = state.weather?.currentUvi?.let { String.format("%.1f", it) } ?: "—"
            val uvPeak = state.weather?.peakUvi?.let {
                "peak ${String.format("%.1f", it.value)} · ${it.at.format(clock)}"
            }.orEmpty()

            val dir = File(appContext.filesDir, "widgets").apply { mkdirs() }
            val rhythmFile = File(dir, "rhythm.png")
            val coastFile = File(dir, "coast.png")
            val primaryFile = File(dir, "primary.png")
            val rhythmDarkFile = File(dir, "rhythm_dark.png")
            val coastDarkFile = File(dir, "coast_dark.png")
            val primaryDarkFile = File(dir, "primary_dark.png")

            val pngMinute = state.now.hour * 60 + state.now.minute
            val redraw = forcePng || pngMinute != lastPngMinute
            var repaintAt: Long? = null
            if (redraw) {
                val at = System.currentTimeMillis()
                var ok = true
                runCatching { writePng(WidgetRailRenderer.renderRhythm(state.windows, state.now), rhythmFile) }
                    .onFailure { Log.w(TAG, "rhythm png failed", it); ok = false }
                runCatching { writePng(WidgetRailRenderer.renderRhythm(state.windows, state.now, WidgetRailRenderer.dark), rhythmDarkFile) }
                    .onFailure { Log.w(TAG, "rhythm dark png failed", it); ok = false }
                runCatching {
                    writePng(
                        WidgetRailRenderer.renderPrimaryDay(
                            now = state.now,
                            temperatureC = state.weather?.currentTemperatureC,
                            uvIndex = state.weather?.currentUvi,
                            aqi = state.weather?.airQualityIndex,
                            nextTitle = next,
                            nextWindow = state.nextWindowEvent,
                            windows = state.windows,
                            spectral = state.spectral,
                        ), primaryFile,
                    )
                }.onFailure { Log.w(TAG, "primary png failed", it); ok = false }
                runCatching {
                    writePng(
                        WidgetRailRenderer.renderPrimaryDay(
                            now = state.now,
                            temperatureC = state.weather?.currentTemperatureC,
                            uvIndex = state.weather?.currentUvi,
                            aqi = state.weather?.airQualityIndex,
                            nextTitle = next,
                            nextWindow = state.nextWindowEvent,
                            windows = state.windows,
                            spectral = state.spectral,
                            palette = WidgetRailRenderer.dark,
                        ), primaryDarkFile,
                    )
                }.onFailure { Log.w(TAG, "primary dark png failed", it); ok = false }
                val marine = state.marine
                val coastOk = state.coastAvailable && marine != null
                if (coastOk) {
                    runCatching { writePng(WidgetRailRenderer.renderCoast(marine, state.solar, state.now), coastFile) }
                        .onFailure { Log.w(TAG, "coast png failed", it); ok = false }
                    runCatching { writePng(WidgetRailRenderer.renderCoast(marine, state.solar, state.now, WidgetRailRenderer.dark), coastDarkFile) }
                        .onFailure { Log.w(TAG, "coast dark png failed", it); ok = false }
                }
                if (ok) {
                    persistMinute(appContext, pngMinute, at)
                    repaintAt = at
                }
            }
            val marine = state.marine
            val coastOk = state.coastAvailable && marine != null
            val honestRepaintAt = repaintAt ?: appContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .getLong(KEY_LAST_REPAINT_AT, 0L).takeIf { it != 0L }
            val honestFetchedAt = listOfNotNull(state.weather?.fetchedAt, state.marine?.fetchedAt)
                .maxOrNull()?.toEpochMilli()
            val lastUpdatedAtMillis = honestRepaintAt ?: honestFetchedAt ?: System.currentTimeMillis()

            val snapshot = WidgetSnapshot(
                nextTitle = next,
                uvCurrent = uvCurrent,
                uvPeak = uvPeak,
                phaseLine = state.phaseName,
                temperature = state.weather?.currentTemperatureC?.let { DisplayUnits.temperatureWhole(it) } ?: "—",
                nextWindowLine = state.nextWindowEvent?.let {
                    val mins = java.time.Duration.between(state.now, it.at).toMinutes().coerceAtLeast(0)
                    val rel = if (mins >= 60) "${mins / 60}h ${mins % 60}m" else "${mins}m"
                    "$rel · ${it.label} ${it.kind}"
                } ?: "—",
                coastAvailable = coastOk,
                coastSea = marine?.seaSurfaceTemperatureC?.let { DisplayUnits.temperature(it) } ?: "—",
                coastWaves = marine?.significantWaveHeightM?.let { DisplayUnits.waveHeight(it) } ?: "—",
                coastTrend = marine?.seaLevelTrend?.name?.lowercase()?.replaceFirstChar(Char::uppercase).orEmpty(),
                rhythmImagePath = rhythmFile.absolutePath,
                coastImagePath = coastFile.absolutePath.takeIf { coastOk },
                primaryImagePath = primaryFile.absolutePath,
                rhythmImageDarkPath = rhythmDarkFile.absolutePath,
                coastImageDarkPath = coastDarkFile.absolutePath.takeIf { coastOk },
                primaryImageDarkPath = primaryDarkFile.absolutePath,
                timeZoneId = state.now.zone.id,
                lastUpdatedAtMillis = lastUpdatedAtMillis,
            )
            runCatching { WidgetStateStore.write(appContext, snapshot) }
                .onFailure { Log.w(TAG, "widget store write failed", it) }
            // Each Glance update isolated — one failure must not blank the others
            runCatching { NextActionWidget().updateAll(appContext) }.onFailure { Log.w(TAG, "Next widget failed", it) }
            runCatching { UvIndexWidget().updateAll(appContext) }.onFailure { Log.w(TAG, "UV widget failed", it) }
            runCatching { RhythmWidget().updateAll(appContext) }.onFailure { Log.w(TAG, "Rhythm widget failed", it) }
            runCatching { CoastWidget().updateAll(appContext) }.onFailure { Log.w(TAG, "Coast widget failed", it) }
            runCatching { SignalWidget().updateAll(appContext) }.onFailure { Log.w(TAG, "Signal widget failed", it) }
            runCatching { PrimaryDayWidgetReceiver.renderAll(appContext) }.onFailure { Log.w(TAG, "primary render failed", it) }
        }
    }

    private fun writePng(bitmap: Bitmap, file: File) {
        val tmp = File(file.parentFile, "${file.name}.tmp")
        try {
            FileOutputStream(tmp).use { out ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 92, out)
            }
            if (!tmp.renameTo(file)) {
                tmp.copyTo(file, overwrite = true)
                tmp.delete()
            }
        } finally {
            runCatching { bitmap.recycle() }
            if (tmp.exists()) runCatching { tmp.delete() }
        }
    }
}
