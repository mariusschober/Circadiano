package com.circadiano.app.data

import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.TimedValue
import com.circadiano.core.model.WeatherSnapshot
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale
import kotlin.math.round
import kotlin.math.roundToInt
import org.json.JSONObject

/** Called under WeatherRepository's load mutex. A widget may only read cached(). */
internal class MetNorway(
    private val cache: CacheDao,
    private val http: ForecastHttpClient,
    private val clock: () -> Instant,
) {
    private fun coordinates(place: LocationSnapshot): String {
        fun rounded(value: Double) = String.format(Locale.ROOT, "%.2f", round(value * 50) / 50)
        return "lat=${rounded(place.latitude)}&lon=${rounded(place.longitude)}"
    }

    suspend fun cached(place: LocationSnapshot): WeatherSnapshot? {
        val record = cache.get("met:${coordinates(place)}") ?: return null
        return forecastResult { parse(record, place.timeZoneId) }.getOrNull()
    }

    suspend fun load(place: LocationSnapshot, force: Boolean): WeatherSnapshot {
        val query = coordinates(place)
        val key = "met:$query"
        val previous = cache.get(key)
        val envelope = previous?.let { runCatching { JSONObject(it.payload) }.getOrNull() }
        val now = clock().toEpochMilli()
        if (previous != null && envelope != null) {
            // Even a manual refresh must respect the server's expiry time.
            if (now < envelope.optLong("expires") ||
                (!force && now - previous.fetchedAtEpochMillis in 0 until 3 * 3_600_000L)
            ) return parse(previous, place.timeZoneId)
        }
        return forecastResult {
            val response = http.request(
                "https://api.met.no/weatherapi/locationforecast/2.0/complete?$query",
                envelope?.optString("modified")?.takeIf { it.isNotBlank() },
            )
            val payload = response.body ?: requireNotNull(envelope).getString("body")
            val updated = JSONObject()
                .put("expires", maxOf(now + 60_000L, response.expires))
                .put("modified", response.modified.orEmpty())
                .put("body", payload)
            val record = ForecastCacheEntity(key, updated.toString(), now)
            parse(record, place.timeZoneId).also { cache.put(record) }
        }.getOrElse { failure -> parse(previous ?: throw failure, place.timeZoneId) }
    }

    private fun parse(record: ForecastCacheEntity, zoneId: String): WeatherSnapshot {
        val zone = ZoneId.of(zoneId)
        val now = clock()
        val payload = JSONObject(record.payload).getString("body")
        val series = JSONObject(payload).getJSONObject("properties").getJSONArray("timeseries")
        val temperatures = mutableListOf<TimedValue>()
        val clouds = mutableListOf<TimedValue>()
        val uv = mutableListOf<TimedValue>()
        val rain = mutableListOf<TimedValue>()
        for (i in 0 until series.length()) {
            val row = series.getJSONObject(i)
            val at = Instant.parse(row.getString("time")).atZone(zone)
            if (at.toLocalDate().isAfter(now.atZone(zone).toLocalDate().plusDays(1))) break
            val data = row.getJSONObject("data")
            val details = data.getJSONObject("instant").getJSONObject("details")
            fun value(name: String) = details.optDouble(name).takeIf { it.isFinite() }?.let { TimedValue(at, it) }
            value("air_temperature")?.let(temperatures::add)
            value("cloud_area_fraction")?.let(clouds::add)
            value("ultraviolet_index_clear_sky")?.let(uv::add)
            data.optJSONObject("next_1_hours")?.optJSONObject("details")
                ?.optDouble("probability_of_precipitation")?.takeIf { it.isFinite() }
                ?.let { rain += TimedValue(at, it) }
        }
        fun current(values: List<TimedValue>) = values.minByOrNull {
            Duration.between(now, it.at.toInstant()).abs()
        }?.takeIf { Duration.between(now, it.at.toInstant()).abs() <= Duration.ofHours(1) }?.value
        return WeatherSnapshot(
            observedAt = now,
            fetchedAt = Instant.ofEpochMilli(record.fetchedAtEpochMillis),
            currentTemperatureC = requireNotNull(current(temperatures)),
            // A series starting this hour does not describe the whole day's extremes.
            minimumTemperatureC = null, maximumTemperatureC = null, weatherCode = null,
            cloudPercent = current(clouds)?.roundToInt(),
            precipitationProbabilityPercent = current(rain)?.roundToInt(),
            hourlyCloudPercent = clouds, hourlyUvi = uv,
            providerName = ForecastProvider.MET_NORWAY.label,
        )
    }
}
