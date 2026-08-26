package com.circadiano.app.widget

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val Context.widgetStore by preferencesDataStore("circadiano_widgets")

object WidgetStateStore {
    private val nextTitle = stringPreferencesKey("next_title")
    private val uvCurrent = stringPreferencesKey("uv_current")
    private val uvPeak = stringPreferencesKey("uv_peak")
    private val phaseLine = stringPreferencesKey("phase_line")
    private val temperature = stringPreferencesKey("temperature")
    private val nextWindow = stringPreferencesKey("next_window")
    private val coastAvailable = stringPreferencesKey("coast_available")
    private val coastSea = stringPreferencesKey("coast_sea")
    private val coastWaves = stringPreferencesKey("coast_waves")
    private val coastTrend = stringPreferencesKey("coast_trend")
    private val rhythmPath = stringPreferencesKey("rhythm_path")
    private val coastPath = stringPreferencesKey("coast_path")
    private val primaryPath = stringPreferencesKey("primary_path")
    private val rhythmDarkPath = stringPreferencesKey("rhythm_dark_path")
    private val coastDarkPath = stringPreferencesKey("coast_dark_path")
    private val primaryDarkPath = stringPreferencesKey("primary_dark_path")
    private val timeZone = stringPreferencesKey("time_zone")
    private val updatedAt = longPreferencesKey("updated_at")

    suspend fun read(context: Context): WidgetSnapshot {
        val values = withTimeoutOrNull(4000) {
            withContext(Dispatchers.IO) { context.widgetStore.data.first() }
        } ?: return WidgetSnapshot(
            nextTitle = "Open Circadiano",
            uvCurrent = "—",
            uvPeak = "",
            phaseLine = "Solar day",
            temperature = "—",
            nextWindowLine = "—",
            coastAvailable = false,
            coastSea = "—",
            coastWaves = "—",
            coastTrend = "",
            rhythmImagePath = null,
            coastImagePath = null,
            primaryImagePath = null,
            rhythmImageDarkPath = null,
            coastImageDarkPath = null,
            primaryImageDarkPath = null,
            timeZoneId = null,
            lastUpdatedAtMillis = null,
        )
        return WidgetSnapshot(
            nextTitle = values[nextTitle] ?: "Open Circadiano",
            uvCurrent = values[uvCurrent] ?: "—",
            uvPeak = values[uvPeak] ?: "",
            phaseLine = values[phaseLine] ?: "Solar day",
            temperature = values[temperature] ?: "—",
            nextWindowLine = values[nextWindow] ?: "—",
            coastAvailable = values[coastAvailable] == "1",
            coastSea = values[coastSea] ?: "—",
            coastWaves = values[coastWaves] ?: "—",
            coastTrend = values[coastTrend] ?: "",
            rhythmImagePath = values[rhythmPath],
            coastImagePath = values[coastPath],
            primaryImagePath = values[primaryPath],
            rhythmImageDarkPath = values[rhythmDarkPath],
            coastImageDarkPath = values[coastDarkPath],
            primaryImageDarkPath = values[primaryDarkPath],
            timeZoneId = values[timeZone],
            lastUpdatedAtMillis = values[updatedAt],
        )
    }

    fun readBlocking(context: Context): WidgetSnapshot = runBlocking {
        runCatching { read(context) }.getOrElse {
            WidgetSnapshot(
                nextTitle = "Open Circadiano",
                uvCurrent = "—",
                uvPeak = "",
                phaseLine = "Solar day",
                temperature = "—",
                nextWindowLine = "—",
                coastAvailable = false,
                coastSea = "—",
                coastWaves = "—",
                coastTrend = "",
                rhythmImagePath = null,
                coastImagePath = null,
                primaryImagePath = null,
                rhythmImageDarkPath = null,
                coastImageDarkPath = null,
                primaryImageDarkPath = null,
                timeZoneId = null,
                lastUpdatedAtMillis = null,
            )
        }
    }

    suspend fun write(context: Context, snapshot: WidgetSnapshot) {
        context.widgetStore.edit {
            it[nextTitle] = snapshot.nextTitle
            it[uvCurrent] = snapshot.uvCurrent
            it[uvPeak] = snapshot.uvPeak
            it[phaseLine] = snapshot.phaseLine
            it[temperature] = snapshot.temperature
            it[nextWindow] = snapshot.nextWindowLine
            it[coastAvailable] = if (snapshot.coastAvailable) "1" else "0"
            it[coastSea] = snapshot.coastSea
            it[coastWaves] = snapshot.coastWaves
            it[coastTrend] = snapshot.coastTrend
            snapshot.rhythmImagePath?.let { path -> it[rhythmPath] = path } ?: it.remove(rhythmPath)
            snapshot.coastImagePath?.let { path -> it[coastPath] = path } ?: it.remove(coastPath)
            snapshot.primaryImagePath?.let { path -> it[primaryPath] = path } ?: it.remove(primaryPath)
            snapshot.rhythmImageDarkPath?.let { path -> it[rhythmDarkPath] = path } ?: it.remove(rhythmDarkPath)
            snapshot.coastImageDarkPath?.let { path -> it[coastDarkPath] = path } ?: it.remove(coastDarkPath)
            snapshot.primaryImageDarkPath?.let { path -> it[primaryDarkPath] = path } ?: it.remove(primaryDarkPath)
            snapshot.timeZoneId?.let { zone -> it[timeZone] = zone } ?: it.remove(timeZone)
            snapshot.lastUpdatedAtMillis?.let { ts -> it[updatedAt] = ts } ?: it.remove(updatedAt)
        }
    }
}

data class WidgetSnapshot(
    val nextTitle: String,
    val uvCurrent: String,
    val uvPeak: String,
    val phaseLine: String,
    val temperature: String,
    val nextWindowLine: String,
    val coastAvailable: Boolean,
    val coastSea: String,
    val coastWaves: String,
    val coastTrend: String,
    val rhythmImagePath: String?,
    val coastImagePath: String?,
    val primaryImagePath: String?,
    val rhythmImageDarkPath: String?,
    val coastImageDarkPath: String?,
    val primaryImageDarkPath: String?,
    val timeZoneId: String?,
    val lastUpdatedAtMillis: Long?,
)
