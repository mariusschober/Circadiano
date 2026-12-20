package com.circadiano.app.data

import com.circadiano.app.BuildConfig
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.MarineSnapshot
import com.circadiano.core.model.MarineTrend
import com.circadiano.core.model.TideExtremum
import com.circadiano.core.model.TideKind
import com.circadiano.core.model.TimedValue
import com.circadiano.core.model.WeatherSnapshot
import java.io.ByteArrayOutputStream
import java.net.HttpURLConnection
import java.net.URL
import java.time.Duration
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.round
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject

// Widgets redraw local time/model state every 30 minutes; provider refresh is deliberately slower.
private const val WEATHER_CACHE_FRESH_MINUTES = 180L
private const val AQI_CACHE_FRESH_MINUTES = 360L

fun interface ForecastHttpClient {
    suspend fun get(url: String): String
    suspend fun request(url: String, modified: String?): ForecastResponse = ForecastResponse(get(url))
}

data class ForecastResponse(
    val body: String?,
    val expires: Long = 0,
    val modified: String? = null,
)

class SafeForecastHttpClient(private val cache: CacheDao? = null) : ForecastHttpClient {
    override suspend fun get(url: String) = requireNotNull(request(url, null).body)

    override suspend fun request(url: String, modified: String?): ForecastResponse = withContext(Dispatchers.IO) {
        val parsed = URL(url)
        require(parsed.protocol == "https") { "Forecast transport must use HTTPS" }
        val limitKey = "cooldown:${parsed.host}"
        val previous = cache?.get(limitKey)
        val now = System.currentTimeMillis()
        val until = previous?.payload?.substringBefore(',')?.toLongOrNull() ?: 0L
        if (now < until) error("Provider is rate limited")
        val connection = parsed.openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.requestMethod = "GET"
            connection.instanceFollowRedirects = false
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", "Circadiano/${BuildConfig.VERSION_NAME} (https://github.com/mariusschober/Circadiano)")
            if (!modified.isNullOrBlank()) connection.setRequestProperty("If-Modified-Since", modified)
            val status = connection.responseCode
            if (status == 429 || status == 503) {
                val count = if (previous != null && now - previous.fetchedAtEpochMillis < 86_400_000L) {
                    previous.payload.substringAfter(',').toIntOrNull() ?: 0
                } else 0
                val next = retryAt(now, count, connection.getHeaderField("Retry-After"))
                cache?.put(ForecastCacheEntity(limitKey, "$next,${count + 1}", now))
            }
            if (status == 304 && modified != null) {
                return@withContext ForecastResponse(null, connection.expiration, modified)
            }
            if (status !in 200..299) error("Provider returned $status")
            val contentType = connection.contentType.orEmpty().lowercase()
            require(contentType.startsWith("application/json") || contentType.contains("+json")) {
                "Unexpected forecast content type"
            }
            val declared = connection.contentLengthLong
            require(declared < 0 || declared <= MAX_RESPONSE_BYTES) { "Forecast response is too large" }
            connection.inputStream.use { input ->
                val output = ByteArrayOutputStream(minOf(declared.coerceAtLeast(0L), 32_768L).toInt())
                val buffer = ByteArray(8_192)
                var total = 0
                while (true) {
                    val read = input.read(buffer)
                    if (read < 0) break
                    total += read
                    require(total <= MAX_RESPONSE_BYTES) { "Forecast response exceeded size limit" }
                    output.write(buffer, 0, read)
                }
                ForecastResponse(
                    output.toString(Charsets.UTF_8.name()), connection.expiration,
                    connection.getHeaderField("Last-Modified"),
                )
            }
        } finally {
            connection.disconnect()
        }
    }

    companion object {
        const val MAX_RESPONSE_BYTES = 2 * 1024 * 1024
    }
}

internal fun retryAt(now: Long, failures: Int, header: String?): Long {
    val backoff = now + minOf(3_600_000L, 60_000L shl failures.coerceIn(0, 6))
    val delaySeconds = header?.trim()?.toLongOrNull()
    val server = if (delaySeconds != null) now + delaySeconds.coerceIn(0L, 604800L) * 1000
    else runCatching {
        java.time.ZonedDateTime.parse(header, java.time.format.DateTimeFormatter.RFC_1123_DATE_TIME)
            .toInstant().toEpochMilli()
    }.getOrDefault(0L)
    return maxOf(backoff, server)
}

class WeatherRepository(
    private val cacheDao: CacheDao,
    private val http: ForecastHttpClient = SafeForecastHttpClient(),
    private val clock: () -> Instant = Instant::now,
) {
    private val loadMutex = Mutex()

    private val met = MetNorway(cacheDao, http, clock)

    suspend fun loadCached(
        location: LocationSnapshot, provider: ForecastProvider = ForecastProvider.OPEN_METEO,
    ): WeatherSnapshot? {
        when (provider) {
            ForecastProvider.OFFLINE -> return null
            ForecastProvider.MET_NORWAY -> return met.cached(location)
            ForecastProvider.OPEN_METEO -> Unit
        }
        val roundedLat = round(location.latitude * 50.0) / 50.0
        val roundedLon = round(location.longitude * 50.0) / 50.0
        val cached = cacheDao.get(weatherKey(roundedLat, roundedLon, location.timeZoneId))?.takeIf { it.isFresh(clock(), 48 * 60L) } ?: return null
        return parseWeather(
            cached.payload,
            location.timeZoneId,
            Instant.ofEpochMilli(cached.fetchedAtEpochMillis),
            readCachedAirQuality(roundedLat, roundedLon),
        )
    }

    suspend fun load(
        location: LocationSnapshot, force: Boolean = false,
        provider: ForecastProvider = ForecastProvider.OPEN_METEO,
    ): Result<WeatherSnapshot> = loadMutex.withLock { forecastResult {
        when (provider) {
            ForecastProvider.OFFLINE -> error("Forecast access disabled")
            ForecastProvider.MET_NORWAY -> return@forecastResult met.load(location, force)
            ForecastProvider.OPEN_METEO -> Unit
        }
        val roundedLat = round(location.latitude * 50.0) / 50.0
        val roundedLon = round(location.longitude * 50.0) / 50.0
        val key = weatherKey(roundedLat, roundedLon, location.timeZoneId)
        val cached = cacheDao.get(key)
        val fresh = cached.isFresh(clock(), WEATHER_CACHE_FRESH_MINUTES)
        if (!force && fresh && cached != null) {
            val aqi = loadAirQuality(roundedLat, roundedLon, force = false)
            return@forecastResult parseWeather(cached.payload, location.timeZoneId, Instant.ofEpochMilli(cached.fetchedAtEpochMillis), aqi)
        }

        val fetchedAt = clock()
        forecastResult {
            coroutineScope {
                val aqi = async { loadAirQuality(roundedLat, roundedLon, force) }
                val payload = http.get(weatherUrl(roundedLat, roundedLon))
                val parsed = parseWeather(payload, location.timeZoneId, fetchedAt, aqi.await())
                cacheDao.put(ForecastCacheEntity(key, payload, fetchedAt.toEpochMilli()))
                parsed
            }
        }.getOrElse { error ->
            val fallback = cached?.takeIf { it.isFresh(clock(), 48 * 60L) } ?: throw error
            parseWeather(
                fallback.payload,
                location.timeZoneId,
                Instant.ofEpochMilli(fallback.fetchedAtEpochMillis),
                readCachedAirQuality(roundedLat, roundedLon),
            )
        }
    } }

    private suspend fun loadAirQuality(lat: Double, lon: Double, force: Boolean): AirQualityValue? {
        val key = airQualityKey(lat, lon)
        val cached = cacheDao.get(key)
        if (!force && cached.isFresh(clock(), AQI_CACHE_FRESH_MINUTES) && cached != null) return parseAirQuality(cached)
        return forecastResult {
            val fetchedAt = clock()
            val payload = http.get(airQualityUrl(lat, lon))
            val entry = ForecastCacheEntity(key, payload, fetchedAt.toEpochMilli())
            requireNotNull(parseAirQuality(entry)).also { cacheDao.put(entry) }
        }.getOrElse { cached?.let(::parseAirQuality) }
    }

    private suspend fun readCachedAirQuality(lat: Double, lon: Double): AirQualityValue? =
        cacheDao.get(airQualityKey(lat, lon))?.let(::parseAirQuality)

    private fun parseAirQuality(entry: ForecastCacheEntity): AirQualityValue? {
        if (!entry.isFresh(clock(), 24 * 60L)) return null
        val current = JSONObject(entry.payload).optJSONObject("current") ?: return null
        val european = current.nullableDouble("european_aqi")?.toInt()
        val value = if (european != null) european to "EAQI" else {
            val us = current.nullableDouble("us_aqi")?.toInt() ?: return null
            us to "US AQI"
        }
        return AirQualityValue(value.first, value.second, Instant.ofEpochMilli(entry.fetchedAtEpochMillis))
    }

    private fun parseWeather(payload: String, fallbackZone: String, fetchedAt: Instant, aqi: AirQualityValue?): WeatherSnapshot {
        val root = JSONObject(payload)
        val zone = ZoneId.of(root.optString("timezone", fallbackZone))
        val current = root.getJSONObject("current")
        val daily = root.optJSONObject("daily")
        val hourly = root.optJSONObject("hourly")
        val observedAt = clock()
        val hour = observedAt.atZone(zone).withMinute(0).withSecond(0).withNano(0)
        val hourIndex = hourly?.optJSONArray("time")?.let { times ->
            (0 until times.length()).find { times.optString(it) == hour.toLocalDateTime().toString() }
        }
        fun hourlyValue(key: String) = hourIndex?.let { hourly.optJSONArray(key)?.nullableDouble(it) }
        val dayIndex = daily?.optJSONArray("time")?.let { days ->
            (0 until days.length()).find { days.optString(it) == hour.toLocalDate().toString() } ?: -1
        } ?: 0
        return WeatherSnapshot(
            observedAt = observedAt,
            fetchedAt = fetchedAt,
            currentTemperatureC = hourlyValue("temperature_2m") ?: current.nullableDouble("temperature_2m"),
            minimumTemperatureC = daily?.optJSONArray("temperature_2m_min")?.nullableDouble(dayIndex),
            maximumTemperatureC = daily?.optJSONArray("temperature_2m_max")?.nullableDouble(dayIndex),
            weatherCode = hourlyValue("weather_code")?.toInt() ?: current.nullableInt("weather_code"),
            cloudPercent = hourlyValue("cloud_cover")?.toInt() ?: current.nullableInt("cloud_cover"),
            precipitationProbabilityPercent = hourlyValue("precipitation_probability")?.toInt() ?: current.nullableInt("precipitation_probability"),
            hourlyCloudPercent = hourly.timedValues("time", "cloud_cover", zone),
            hourlyUvi = hourly.timedValues("time", "uv_index", zone).takeIf { values ->
                values.any { Duration.between(it.at.toInstant(), observedAt).abs() <= Duration.ofHours(1) }
            }.orEmpty(),
            airQualityIndex = aqi?.value,
            airQualityScale = aqi?.scale,
            airQualityFetchedAt = aqi?.fetchedAt,
            providerTimeZoneId = zone.id,
        )
    }

    private fun weatherUrl(lat: Double, lon: Double) = "${BuildConfig.WEATHER_BASE_URL}/v1/forecast?latitude=$lat&longitude=$lon" +
        "&current=temperature_2m,weather_code,cloud_cover" +
        "&hourly=uv_index,cloud_cover,temperature_2m,weather_code,precipitation_probability&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=2"

    private fun airQualityUrl(lat: Double, lon: Double) = "${BuildConfig.AIR_QUALITY_BASE_URL}/v1/air-quality?latitude=$lat&longitude=$lon" +
        "&current=european_aqi,us_aqi&timezone=auto"

    private fun airQualityKey(lat: Double, lon: Double) = "air-quality:$lat,$lon"
    private fun weatherKey(lat: Double, lon: Double, zoneId: String) = "weather:$lat,$lon:$zoneId"
}

private data class AirQualityValue(val value: Int, val scale: String, val fetchedAt: Instant)

class MarineRepository(
    private val cacheDao: CacheDao,
    private val http: ForecastHttpClient = SafeForecastHttpClient(),
    private val clock: () -> Instant = Instant::now,
) {
    private val loadMutex = Mutex()

    suspend fun loadCached(location: LocationSnapshot): MarineSnapshot? {
        val roundedLat = round(location.latitude * 50.0) / 50.0
        val roundedLon = round(location.longitude * 50.0) / 50.0
        val cached = cacheDao.get(marineKey(roundedLat, roundedLon, location.timeZoneId))?.takeIf { it.isFresh(clock(), 48 * 60L) } ?: return null
        return parseMarine(cached.payload, location, Instant.ofEpochMilli(cached.fetchedAtEpochMillis))
    }

    suspend fun load(location: LocationSnapshot, force: Boolean = false): Result<MarineSnapshot> = loadMutex.withLock { forecastResult {
        val roundedLat = round(location.latitude * 50.0) / 50.0
        val roundedLon = round(location.longitude * 50.0) / 50.0
        val key = marineKey(roundedLat, roundedLon, location.timeZoneId)
        val cached = cacheDao.get(key)
        val fresh = cached.isFresh(clock(), WEATHER_CACHE_FRESH_MINUTES)
        if (!force && fresh && cached != null) {
            return@forecastResult parseMarine(cached.payload, location, Instant.ofEpochMilli(cached.fetchedAtEpochMillis))
        }
        forecastResult {
            val loadedAt = clock()
            val payload = http.get(marineUrl(roundedLat, roundedLon))
            parseMarine(payload, location, loadedAt).also {
                cacheDao.put(ForecastCacheEntity(key, payload, loadedAt.toEpochMilli()))
            }
        }.getOrElse { error ->
            val fallback = cached?.takeIf { it.isFresh(clock(), 48 * 60L) } ?: throw error
            parseMarine(fallback.payload, location, Instant.ofEpochMilli(fallback.fetchedAtEpochMillis))
        }
    } }

    private fun marineUrl(lat: Double, lon: Double) = "${BuildConfig.MARINE_BASE_URL}/v1/marine?latitude=$lat&longitude=$lon" +
        "&current=sea_surface_temperature,wave_height,wave_direction,wave_period,sea_level_height_msl" +
        "&hourly=sea_level_height_msl&timezone=auto&forecast_days=2"

    private fun marineKey(lat: Double, lon: Double, zoneId: String) = "marine:$lat,$lon:$zoneId"

    private fun parseMarine(payload: String, location: LocationSnapshot, fetchedAt: Instant): MarineSnapshot {
        val root = JSONObject(payload)
        val modelLat = root.getDouble("latitude")
        val modelLon = root.getDouble("longitude")
        val zone = ZoneId.of(root.optString("timezone", location.timeZoneId))
        val current = root.optJSONObject("current")
        val allLevels = root.optJSONObject("hourly").timedValues("time", "sea_level_height_msl", zone)
        val now = clock()
        val currentIndex = allLevels.indices.minByOrNull { abs(Duration.between(allLevels[it].at.toInstant(), now).toMinutes()) }
        val next = currentIndex?.let { allLevels.getOrNull(it + 1) }
        val currentLevel = current?.nullableDouble("sea_level_height_msl") ?: currentIndex?.let { allLevels[it].value }
        val trend = when {
            currentLevel == null || next == null -> MarineTrend.UNKNOWN
            next.value > currentLevel + 0.01 -> MarineTrend.RISING
            next.value < currentLevel - 0.01 -> MarineTrend.FALLING
            else -> MarineTrend.STEADY
        }
        val scheduleZone = ZoneId.of(location.timeZoneId)
        val extrema = detectTideExtrema(allLevels).map { it.copy(at = it.at.withZoneSameInstant(scheduleZone)) }
        val futureHigh = extrema.filter { it.kind == TideKind.HIGH && it.at.toInstant().isAfter(now.minusSeconds(60)) }.minByOrNull { it.at }
        val futureLow = extrema.filter { it.kind == TideKind.LOW && it.at.toInstant().isAfter(now.minusSeconds(60)) }.minByOrNull { it.at }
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

private fun ForecastCacheEntity?.isFresh(now: Instant, minutes: Long): Boolean {
    if (this == null) return false
    val age = Duration.between(Instant.ofEpochMilli(fetchedAtEpochMillis), now)
    return !age.isNegative && age < Duration.ofMinutes(minutes)
}

internal suspend fun <T> forecastResult(block: suspend () -> T): Result<T> = try {
    Result.success(block())
} catch (cancellation: CancellationException) {
    throw cancellation
} catch (error: Exception) {
    Result.failure(error)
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
private fun org.json.JSONArray.nullableDouble(index: Int): Double? = if (index < 0 || index >= length() || isNull(index)) null else getDouble(index)

private fun haversineKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val radius = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) + cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * radius * asin(sqrt(a))
}
