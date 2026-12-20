package com.circadiano.app.widget

import android.content.Context
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.circadiano.app.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull

private val Context.widgetStore by preferencesDataStore("circadiano_widgets")

object WidgetStateStore {
    private val nextTide = stringPreferencesKey("nextTide")
    private val dayDescription = stringPreferencesKey("dayDescription")
    private val rhythmDescription = stringPreferencesKey("rhythmDescription")
    private val nextTitle = stringPreferencesKey("next_title")
    private val uvCurrent = stringPreferencesKey("uv_current")
    private val provider = stringPreferencesKey("provider")
    private val airQuality = stringPreferencesKey("aqi")
    private val uvPeak = stringPreferencesKey("uv_peak")
    private val phaseLine = stringPreferencesKey("phase_line")
    private val temperature = stringPreferencesKey("temperature")
    private val nextWindow = stringPreferencesKey("next_window")
    private val coastAvailable = stringPreferencesKey("coast_available")
    private val coastSea = stringPreferencesKey("coast_sea")
    private val coastWaves = stringPreferencesKey("coast_waves")
    private val coastTrend = stringPreferencesKey("coast_trend")
    private val rhythmPath = stringPreferencesKey("rhythm_path")
    private val primaryPath = stringPreferencesKey("primary_path")
    private val rhythmDarkPath = stringPreferencesKey("rhythm_dark_path")
    private val primaryDarkPath = stringPreferencesKey("primary_dark_path")
    private val timeZone = stringPreferencesKey("time_zone")
    private val renderedAt = longPreferencesKey("rendered_at")
    private val dataFetchedAt = longPreferencesKey("data_fetched_at")

    suspend fun read(context: Context): WidgetSnapshot {
        val values = try {
            withTimeoutOrNull(4000) {
                withContext(Dispatchers.IO) { context.widgetStore.data.first() }
            }
        } catch (cancellation: CancellationException) {
            throw cancellation
        } catch (error: Exception) {
            Log.w(TAG, "Could not read widget snapshot", error)
            null
        } ?: return emptySnapshot(context)
        return decode(context, values)
    }

    // Glance can keep provideContent alive across updateAll calls. Observe replacements
    // and purges instead of retaining the snapshot captured at session startup.
    fun observe(context: Context) = context.widgetStore.data
        .map { decode(context, it) }
        .catch { error ->
            if (error !is java.io.IOException) throw error
            emit(emptySnapshot(context))
        }

    private fun decode(context: Context, values: Preferences): WidgetSnapshot {
        return WidgetSnapshot(
            nextTide = values[nextTide].orEmpty(),
            dayDescription = values[dayDescription].orEmpty(),
            rhythmDescription = values[rhythmDescription].orEmpty(),
            nextTitle = values[nextTitle] ?: context.getString(R.string.widget_open_circadiano),
            uvCurrent = values[uvCurrent] ?: context.getString(R.string.value_unavailable),
            provider = values[provider].orEmpty(),
            airQuality = values[airQuality].orEmpty(),
            uvPeak = values[uvPeak] ?: "",
            phaseLine = values[phaseLine] ?: context.getString(R.string.widget_solar_day),
            temperature = values[temperature] ?: context.getString(R.string.value_unavailable),
            nextWindowLine = values[nextWindow] ?: context.getString(R.string.value_unavailable),
            coastAvailable = values[coastAvailable] == "1",
            coastSea = values[coastSea] ?: context.getString(R.string.value_unavailable),
            coastWaves = values[coastWaves] ?: context.getString(R.string.value_unavailable),
            coastTrend = values[coastTrend] ?: "",
            rhythmImagePath = values[rhythmPath],
            primaryImagePath = values[primaryPath],
            rhythmImageDarkPath = values[rhythmDarkPath],
            primaryImageDarkPath = values[primaryDarkPath],
            timeZoneId = values[timeZone],
            renderedAtMillis = values[renderedAt],
            dataFetchedAtMillis = values[dataFetchedAt],
        )
    }

    suspend fun write(context: Context, snapshot: WidgetSnapshot) {
        context.widgetStore.edit {
            it[nextTide] = snapshot.nextTide
            it[dayDescription] = snapshot.dayDescription
            it[rhythmDescription] = snapshot.rhythmDescription
            it[nextTitle] = snapshot.nextTitle
            it[uvCurrent] = snapshot.uvCurrent
            it[provider] = snapshot.provider
            it[airQuality] = snapshot.airQuality
            it[uvPeak] = snapshot.uvPeak
            it[phaseLine] = snapshot.phaseLine
            it[temperature] = snapshot.temperature
            it[nextWindow] = snapshot.nextWindowLine
            it[coastAvailable] = if (snapshot.coastAvailable) "1" else "0"
            it[coastSea] = snapshot.coastSea
            it[coastWaves] = snapshot.coastWaves
            it[coastTrend] = snapshot.coastTrend
            snapshot.rhythmImagePath?.let { path -> it[rhythmPath] = path } ?: it.remove(rhythmPath)
            snapshot.primaryImagePath?.let { path -> it[primaryPath] = path } ?: it.remove(primaryPath)
            snapshot.rhythmImageDarkPath?.let { path -> it[rhythmDarkPath] = path } ?: it.remove(rhythmDarkPath)
            snapshot.primaryImageDarkPath?.let { path -> it[primaryDarkPath] = path } ?: it.remove(primaryDarkPath)
            snapshot.timeZoneId?.let { zone -> it[timeZone] = zone } ?: it.remove(timeZone)
            snapshot.renderedAtMillis?.let { ts -> it[renderedAt] = ts } ?: it.remove(renderedAt)
            snapshot.dataFetchedAtMillis?.let { ts -> it[dataFetchedAt] = ts } ?: it.remove(dataFetchedAt)
        }
    }

    suspend fun clear(context: Context) {
        context.widgetStore.edit { it.clear() }
    }

    private fun emptySnapshot(context: Context) = WidgetSnapshot(
        nextTitle = context.getString(R.string.widget_open_circadiano),
        uvCurrent = context.getString(R.string.value_unavailable),
        uvPeak = "",
        phaseLine = context.getString(R.string.widget_solar_day),
        temperature = context.getString(R.string.value_unavailable),
        nextWindowLine = context.getString(R.string.value_unavailable),
        coastAvailable = false,
        coastSea = context.getString(R.string.value_unavailable),
        coastWaves = context.getString(R.string.value_unavailable),
        coastTrend = "",
        rhythmImagePath = null,
        primaryImagePath = null,
        rhythmImageDarkPath = null,
        primaryImageDarkPath = null,
        timeZoneId = null,
        renderedAtMillis = null,
        dataFetchedAtMillis = null,
    )

    private const val TAG = "WidgetStateStore"
}

data class WidgetSnapshot(
    val nextTide: String = "",
    val dayDescription: String = "",
    val rhythmDescription: String = "",
    val nextTitle: String,
    val uvCurrent: String,
    val uvPeak: String,
    val provider: String = "",
    val airQuality: String = "",
    val phaseLine: String,
    val temperature: String,
    val nextWindowLine: String,
    val coastAvailable: Boolean,
    val coastSea: String,
    val coastWaves: String,
    val coastTrend: String,
    val rhythmImagePath: String?,
    val primaryImagePath: String?,
    val rhythmImageDarkPath: String?,
    val primaryImageDarkPath: String?,
    val timeZoneId: String?,
    val renderedAtMillis: Long?,
    val dataFetchedAtMillis: Long?,
)
