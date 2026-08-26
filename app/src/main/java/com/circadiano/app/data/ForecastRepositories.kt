package com.circadiano.app.data

import com.circadiano.app.BuildConfig
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.MarineSnapshot
import com.circadiano.core.model.MarineTrend
import com.circadiano.core.model.TideExtremum
import com.circadiano.core.model.TideKind
import com.circadiano.core.model.TimedValue
import com.circadiano.core.model.WeatherSnapshot
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import org.json.JSONObject

private const val CACHE_FRESH_MINUTES = 30L

class WeatherRepository(private val cacheDao: CacheDao) {
    suspend fun load(location: LocationSnapshot, force: Boolean = false): Result<WeatherSnapshot> = runCatching {
        val roundedLat = round(location.latitude * 50.0) / 50.0
        val roundedLon = round(location.longitude * 50.0) / 50.0
        val key = "weather:$roundedLat,$roundedLon:${location.timeZoneId}"
        val cached = cacheDao.get(key)
        val fresh = cached != null && Duration.between(Instant.ofEpochMilli(cached.fetchedAtEpochMillis), Instant.now()).toMinutes() < CACHE_FRESH_MINUTES
        val loadedAt: Instant
        val payload = if (!force && fresh) {
            loadedAt = Instant.ofEpochMilli(cached!!.fetchedAtEpochMillis)
            cached.payload
        } else {
            val url = "${BuildConfig.WEATHER_BASE_URL}/v1/forecast?latitude=$roundedLat&longitude=$roundedLon" +
                "&current=temperature_2m,weather_code,cloud_cover,precipitation_probability" +
                "&hourly=uv_index,cloud_cover&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=2"
            loadedAt = Instant.now()
            fetch(url).also { cacheDao.put(ForecastCacheEntity(key, it, loadedAt.toEpochMilli())) }
        }
        val aqi = runCatching { fetchAirQuality(roundedLat, roundedLon) }.getOrNull()
        parseWeather(payload, location.timeZoneId, loadedAt, aqi)
    }.recoverCatching { error ->
        val roundedLat = round(location.latitude * 50.0) / 50.0
        val roundedLon = round(location.longitude * 50.0) / 50.0
        val cached = cacheDao.get("weather:$roundedLat,$roundedLon:${location.timeZoneId}") ?: throw error
        val aqi = runCatching { fetchAirQuality(roundedLat, roundedLon) }.getOrNull()
        parseWeather(cached.payload, location.timeZoneId, Instant.ofEpochMilli(cached.fetchedAtEpochMillis), aqi)
    }

    private fun fetchAirQuality(lat: Double, lon: Double): Pair<Int, String>? {
        val url = "${BuildConfig.AIR_QUALITY_BASE_URL}/v1/air-quality?latitude=$lat&longitude=$lon" +
            "&current=european_aqi,us_aqi&timezone=auto"
        val root = JSONObject(fetch(url))
        val current = root.optJSONObject("current") ?: return null
        val european = current.nullableDouble("european_aqi")?.toInt()
        if (european != null) return european to "EAQI"
        val us = current.nullableDouble("us_aqi")?.toInt() ?: return null
        return us to "US AQI"
    }

    private fun parseWeather(
        payload: String,
        fallbackZone: String,
        fetchedAt: Instant,
        aqi: Pair<Int, String>?,
    ): WeatherSnapshot {
        val root = JSONObject(payload)
        val zone = ZoneId.of(root.optString("timezone", fallbackZone))
        val current = root.optJSONObject("current")
        val daily = root.optJSONObject("daily")
        val hourly = root.optJSONObject("hourly")
        val observedAt = current?.optString("time")?.takeIf { it.isNotBlank() }
            ?.let { LocalDateTime.parse(it).atZone(zone).toInstant() } ?: Instant.now()
        return WeatherSnapshot(
            observedAt = observedAt,
            fetchedAt = fetchedAt,
            currentTemperatureC = current?.nullableDouble("temperature_2m"),
            minimumTemperatureC = daily?.optJSONArray("temperature_2m_min")?.nullableDouble(0),
            maximumTemperatureC = daily?.optJSONArray("temperature_2m_max")?.nullableDouble(0),
            weatherCode = current?.nullableInt("weather_code"),
            cloudPercent = current?.nullableInt("cloud_cover"),
            precipitationProbabilityPercent = current?.nullableInt("precipitation_probability"),
            hourlyCloudPercent = hourly.timedValues("time", "cloud_cover", zone),
            hourlyUvi = hourly.timedValues("time", "uv_index", zone),
            airQualityIndex = aqi?.first,
            airQualityScale = aqi?.second,
        )
    }
}

class MarineRepository(private val cacheDao: CacheDao) {
    suspend fun load(location: LocationSnapshot, force: Boolean = false): Result<MarineSnapshot> = runCatching {
        val roundedLat = round(location.latitude * 50.0) / 50.0
        val roundedLon = round(location.longitude * 50.0) / 50.0
        val key = "marine:$roundedLat,$roundedLon:${location.timeZoneId}"
        val cached = cacheDao.get(key)
        val fresh = cached != null && Duration.between(Instant.ofEpochMilli(cached.fetchedAtEpochMillis), Instant.now()).toMinutes() < CACHE_FRESH_MINUTES
        val loadedAt: Instant
        val payload = if (!force && fresh) {
            loadedAt = Instant.ofEpochMilli(cached!!.fetchedAtEpochMillis)
            cached.payload
        } else {
            val url = "${BuildConfig.MARINE_BASE_URL}/v1/marine?latitude=$roundedLat&longitude=$roundedLon" +
                "&current=sea_surface_temperature,wave_height,wave_direction,wave_period,sea_level_height_msl" +
                "&hourly=sea_level_height_msl&timezone=auto&forecast_days=2"
            loadedAt = Instant.now()
            fetch(url).also { cacheDao.put(ForecastCacheEntity(key, it, loadedAt.toEpochMilli())) }
        }
        parseMarine(payload, location, loadedAt)
    }.recoverCatching { error ->
        val roundedLat = round(location.latitude * 50.0) / 50.0
        val roundedLon = round(location.longitude * 50.0) / 50.0
        val cached = cacheDao.get("marine:$roundedLat,$roundedLon:${location.timeZoneId}") ?: throw error
        parseMarine(cached.payload, location, Instant.ofEpochMilli(cached.fetchedAtEpochMillis))
    }

    private fun parseMarine(payload: String, location: LocationSnapshot, fetchedAt: Instant): MarineSnapshot {
        val root = JSONObject(payload)
        val modelLat = root.getDouble("latitude")
        val modelLon = root.getDouble("longitude")
        val zone = ZoneId.of(root.optString("timezone", location.timeZoneId))
        val current = root.optJSONObject("current")
        val allLevels = root.optJSONObject("hourly").timedValues("time", "sea_level_height_msl", zone)
        val now = Instant.now()
        val currentIndex = allLevels.indices.minByOrNull {
            abs(Duration.between(allLevels[it].at.toInstant(), now).toMinutes())
        }
        val next = currentIndex?.let { allLevels.getOrNull(it + 1) }
        val currentLevel = current?.nullableDouble("sea_level_height_msl") ?: currentIndex?.let { allLevels[it].value }
        val trend = when {
            currentLevel == null || next == null -> MarineTrend.UNKNOWN
            next.value > currentLevel + 0.01 -> MarineTrend.RISING
            next.value < currentLevel - 0.01 -> MarineTrend.FALLING
            else -> MarineTrend.STEADY
        }
        val extrema = detectTideExtrema(allLevels)
        val futureHigh = extrema.filter { it.kind == TideKind.HIGH && it.at.toInstant().isAfter(now.minusSeconds(60)) }
            .minByOrNull { it.at }
        val futureLow = extrema.filter { it.kind == TideKind.LOW && it.at.toInstant().isAfter(now.minusSeconds(60)) }
            .minByOrNull { it.at }
        return MarineSnapshot(
            fetchedAt = fetchedAt,
            modelLatitude = modelLat,
            modelLongitude = modelLon,
            modelDistanceKm = haversineKm(location.latitude, location.longitude, modelLat, modelLon),
            seaSurfaceTemperatureC = current?.nullableDouble("sea_surface_temperature"),
            significantWaveHeightM = current?.nullableDouble("wave_height"),
            wavePeriodSeconds = current?.nullableDouble("wave_period"),
            waveDirectionDegrees = current?.nullableDouble("wave_direction"),
            seaLevelMeters = currentLevel,
            seaLevelTrend = trend,
            tideExtrema = extrema,
            nextHigh = futureHigh?.let { TimedValue(it.at, it.levelMeters) },
            nextLow = futureLow?.let { TimedValue(it.at, it.levelMeters) },
        )
    }
}

internal fun detectTideExtrema(seaLevels: List<TimedValue>): List<TideExtremum> {
    if (seaLevels.size < 3) return emptyList()
    return seaLevels.windowed(3).mapNotNull { (a, b, c) ->
        when {
            b.value > a.value && b.value >= c.value -> TideExtremum(TideKind.HIGH, b.at, b.value)
            b.value < a.value && b.value <= c.value -> TideExtremum(TideKind.LOW, b.at, b.value)
            else -> null
        }
    }.distinctBy { it.at to it.kind }
}

private fun fetch(url: String): String {
    val connection = URL(url).openConnection() as HttpURLConnection
    return try {
        connection.connectTimeout = 8_000
        connection.readTimeout = 8_000
        connection.requestMethod = "GET"
        connection.setRequestProperty("Accept", "application/json")
        if (connection.responseCode !in 200..299) error("Provider returned ${connection.responseCode}")
        connection.inputStream.bufferedReader().use { it.readText() }
    } finally {
        connection.disconnect()
    }
}

private fun JSONObject?.timedValues(timeKey: String, valueKey: String, zone: ZoneId): List<TimedValue> {
    if (this == null) return emptyList()
    val times = optJSONArray(timeKey) ?: return emptyList()
    val values = optJSONArray(valueKey) ?: return emptyList()
    return (0 until minOf(times.length(), values.length())).mapNotNull { index ->
        val raw = values.opt(index)
        if (raw == null || raw == JSONObject.NULL) null else TimedValue(
            LocalDateTime.parse(times.getString(index)).atZone(zone),
            values.getDouble(index),
        )
    }
}

private fun JSONObject.nullableDouble(key: String): Double? = if (isNull(key) || !has(key)) null else getDouble(key)
private fun JSONObject.nullableInt(key: String): Int? = if (isNull(key) || !has(key)) null else getInt(key)
private fun org.json.JSONArray.nullableDouble(index: Int): Double? = if (index >= length() || isNull(index)) null else getDouble(index)

private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val radius = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * radius * asin(sqrt(a))
}
