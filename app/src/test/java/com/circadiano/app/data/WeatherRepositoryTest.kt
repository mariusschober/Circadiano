package com.circadiano.app.data

import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import java.io.IOException
import java.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class WeatherRepositoryTest {
    @Test
    fun `malformed responses preserve last valid weather AQI and coast`() = runBlocking {
        val cache = FakeCacheDao()
        var broken = false
        val client = ForecastHttpClient { url ->
            when {
                broken -> "{}"
                "air-quality" in url -> AQI_JSON
                "marine" in url -> """{"latitude":1,"longitude":2,"current":{"wave_height":1.5}}"""
                else -> WEATHER_JSON
            }
        }
        val weather = WeatherRepository(cache, client) { now }
        val coast = MarineRepository(cache, client) { now }
        val before = weather.load(location).getOrThrow()
        val sea = coast.load(location).getOrThrow()
        broken = true
        assertEquals(before, weather.load(location, force = true).getOrThrow())
        assertEquals(before, weather.loadCached(location))
        assertEquals(sea, coast.load(location, force = true).getOrThrow())
        assertEquals(sea, coast.loadCached(location))
    }

    @Test
    fun `MET respects expiry even on forced refresh and revalidates using Last-Modified`() = runBlocking {
        var time = now
        val cache = FakeCacheDao()
        val calls = mutableListOf<String?>()
        val client = object : ForecastHttpClient {
            override suspend fun get(url: String): String = error("Unexpected endpoint")
            override suspend fun request(url: String, modified: String?): ForecastResponse {
                assertEquals("https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=1.00&lon=2.00", url)
                calls += modified
                return ForecastResponse(
                    if (calls.size == 1) MET_JSON else null, time.plusSeconds(600).toEpochMilli(), "validator",
                )
            }
        }
        val repository = WeatherRepository(cache, client) { time }
        val met = ForecastProvider.MET_NORWAY
        val oslo = location.copy(timeZoneId = "Europe/Oslo")
        val initial = repository.load(oslo, provider = met).getOrThrow()
        assertEquals("MET Norway", initial.providerName)
        assertEquals(12, initial.hourlyUvi.first().at.hour)
        assertEquals(3.2, initial.currentUvi)
        assertEquals(null, initial.airQualityIndex)
        assertEquals(null, initial.providerTimeZoneId)
        assertEquals(initial, repository.loadCached(oslo, met))
        assertEquals(null, repository.loadCached(oslo))
        assertEquals(null, repository.loadCached(oslo, ForecastProvider.OFFLINE))
        repository.load(oslo, true, met).getOrThrow()
        assertEquals(1, calls.size)
        time = now.plusSeconds(601)
        val renewed = repository.load(oslo, true, met).getOrThrow()
        assertEquals(listOf(null, "validator"), calls)
        assertEquals(time, renewed.fetchedAt)
        assertEquals(13.5, renewed.currentTemperatureC)
    }

    @Test
    fun `offline mode has no request path even when manually forced`() = runBlocking {
        val http = CountingForecastClient()
        val repository = WeatherRepository(FakeCacheDao(), http) { now }
        assertTrue(repository.load(location, true, ForecastProvider.OFFLINE).isFailure)
        assertEquals(0, http.weatherRequests + http.airQualityRequests)
        assertTrue(ForecastProvider.entries.filter { it.allowsBackgroundNetwork } == listOf(ForecastProvider.OPEN_METEO))
        assertEquals(ForecastProvider.OFFLINE, ForecastProvider.restore("obsolete"))
    }

    @Test
    fun `three hour forecast and six hour AQI caches have independent budgets`() = runBlocking {
        var time = now
        val http = CountingForecastClient()
        val repository = WeatherRepository(FakeCacheDao(), http) { time }
        for (hour in 0..5) {
            time = now.plusSeconds(hour * 3600L)
            repository.load(location).getOrThrow()
        }
        assertEquals(2, http.weatherRequests)
        assertEquals(1, http.airQualityRequests)
    }

    @Test
    fun `cached hourly weather follows the clock across midnight without another call`() = runBlocking {
        var time = Instant.parse("2026-09-03T23:15:00Z")
        var requests = 0
        val client = ForecastHttpClient { url ->
            requests++
            if ("air-quality" in url) AQI_JSON else """{
                "timezone":"UTC","current":{"temperature_2m":18},
                "daily":{"time":["2026-09-03","2026-09-04"],"temperature_2m_max":[22,25]},
                "hourly":{"time":["2026-09-03T23:00","2026-09-04T00:00"],"temperature_2m":[18,15],"uv_index":[1,0]}
            }"""
        }
        val repository = WeatherRepository(FakeCacheDao(), client) { time }
        repository.load(location).getOrThrow()
        time = time.plusSeconds(3600)
        val next = requireNotNull(repository.loadCached(location))
        assertEquals(15.0, next.currentTemperatureC)
        assertEquals(25.0, next.maximumTemperatureC)
        assertEquals(0.0, next.currentUvi)
        assertEquals(2, requests)
    }

    @Test
    fun `retry delay increases and respects both Retry-After formats`() {
        assertEquals(60_000L, retryAt(0, 0, null))
        assertEquals(120_000L, retryAt(0, 1, "invalid"))
        assertEquals(600_000L, retryAt(0, 1, "600"))
        assertEquals(600_000L, retryAt(0, 1, "Thu, 1 Jan 1970 00:10:00 GMT"))
        assertEquals(3_600_000L, retryAt(0, 100, null))
    }

    @Test
    fun `offline city matches accents and prioritizes exact names`() = runBlocking {
        val cities = OfflineCities {
            "sao paulo do sul\tSão Paulo do Sul\tBR\t1\t2\tUTC\nsao paulo\tSão Paulo\tBR\t3\t4\tAmerica/Sao_Paulo".byteInputStream()
        }
        assertEquals("São Paulo, BR", cities.search("SAO PAULO").first().displayName)
        assertEquals("America/Sao_Paulo", cities.search("São Paulo").first().timeZoneId)
    }

    @Test
    fun `tides use the selected city day and retain the next day for upcoming events`() = runBlocking {
        val client = ForecastHttpClient {
            """{"latitude":1,"longitude":2,"timezone":"UTC","hourly":{
                "time":["2026-09-03T20:00","2026-09-03T21:00","2026-09-03T22:00","2026-09-03T23:00"],
                "sea_level_height_msl":[0,1,-1,0]}}"""
        }
        val coast = MarineRepository(FakeCacheDao(), client) { now }
        val marine = coast.load(location.copy(timeZoneId = "Europe/Berlin")).getOrThrow()
        assertEquals(listOf(3, 4), marine.tideExtrema.map { it.at.dayOfMonth })
        assertEquals(4, marine.nextLow?.at?.dayOfMonth)
    }

    private val now = Instant.parse("2026-09-03T10:00:00Z")
    private val location = LocationSnapshot(1.0, 2.0, "UTC", LocationSource.SAVED_PLACE, displayName = "Test", capturedAt = now)

    @Test
    fun `weather and AQI caches prevent repeat requests`() = runBlocking {
        val cache = FakeCacheDao()
        val http = CountingForecastClient()
        val repository = WeatherRepository(cache, http) { now }

        assertTrue(repository.load(location).isSuccess)
        assertTrue(repository.load(location).isSuccess)

        assertEquals(1, http.weatherRequests)
        assertEquals(1, http.airQualityRequests)
    }

    @Test
    fun `failed weather request uses cache without starting second AQI request`() = runBlocking {
        val cache = FakeCacheDao()
        cache.put(ForecastCacheEntity("weather:1.0,2.0:UTC", WEATHER_JSON, now.minusSeconds(181 * 60).toEpochMilli()))
        val http = CountingForecastClient(failWeather = true)
        val repository = WeatherRepository(cache, http) { now }

        assertTrue(repository.load(location).isSuccess)

        assertEquals(1, http.weatherRequests)
        assertTrue(http.airQualityRequests <= 1)
    }

    @Test
    fun `canceled location request cannot write a stale cache`() = runBlocking {
        val cache = FakeCacheDao()
        val started = CompletableDeferred<Unit>()
        val repository = WeatherRepository(
            cache,
            ForecastHttpClient {
                started.complete(Unit)
                awaitCancellation()
            },
        ) { now }

        val request = launch { repository.load(location) }
        started.await()
        request.cancelAndJoin()

        assertEquals(0, cache.count())
    }

    @Test
    fun `future dated cache after clock rollback is not treated as fresh`() = runBlocking {
        val cache = FakeCacheDao()
        cache.put(ForecastCacheEntity("weather:1.0,2.0:UTC", WEATHER_JSON, now.plusSeconds(60).toEpochMilli()))
        val http = CountingForecastClient()
        val repository = WeatherRepository(cache, http) { now }

        assertTrue(repository.load(location).isSuccess)

        assertEquals(1, http.weatherRequests)
    }

    @Test
    fun `cache only widget redraw performs no provider request even when stale`() = runBlocking {
        val cache = FakeCacheDao()
        cache.put(ForecastCacheEntity("weather:1.0,2.0:UTC", WEATHER_JSON, now.minusSeconds(24 * 60 * 60).toEpochMilli()))
        val http = CountingForecastClient()
        val repository = WeatherRepository(cache, http) { now }

        assertTrue(repository.loadCached(location) != null)

        assertEquals(0, http.weatherRequests)
        assertEquals(0, http.airQualityRequests)
    }

    @Test
    fun `concurrent normal loads share one provider refresh`() = runBlocking {
        val cache = FakeCacheDao()
        val delegate = CountingForecastClient()
        val repository = WeatherRepository(cache, ForecastHttpClient { url ->
            delay(20)
            delegate.get(url)
        }) { now }

        val results = coroutineScope {
            listOf(async { repository.load(location) }, async { repository.load(location) }).awaitAll()
        }

        assertTrue(results.all { it.isSuccess })
        assertEquals(1, delegate.weatherRequests)
        assertEquals(1, delegate.airQualityRequests)
    }
}

private class CountingForecastClient(private val failWeather: Boolean = false) : ForecastHttpClient {
    var weatherRequests = 0
    var airQualityRequests = 0
    override suspend fun get(url: String): String = when {
        "air-quality" in url -> {
            airQualityRequests++
            AQI_JSON
        }
        else -> {
            weatherRequests++
            if (failWeather) throw IOException("timeout")
            WEATHER_JSON
        }
    }
}

private class FakeCacheDao : CacheDao {
    private val values = linkedMapOf<String, ForecastCacheEntity>()
    override suspend fun get(key: String) = values[key]
    override suspend fun put(value: ForecastCacheEntity) { values[value.cacheKey] = value }
    override suspend fun deleteAll() { values.clear() }
    override suspend fun prune(before: Long) { values.entries.removeAll { it.value.fetchedAtEpochMillis < before } }
    override suspend fun count(): Int = values.size
}

private const val WEATHER_JSON = """{"timezone":"UTC","current":{"time":"2026-09-03T10:00","temperature_2m":18.0,"weather_code":0,"cloud_cover":5},"daily":{"temperature_2m_min":[10.0],"temperature_2m_max":[20.0]},"hourly":{"time":["2026-09-03T10:00"],"uv_index":[2.0],"cloud_cover":[5]}}"""
private const val AQI_JSON = """{"current":{"european_aqi":21}}"""


private const val MET_JSON = """{"properties":{"timeseries":[
    {"time":"2026-09-03T10:00:00Z","data":{"instant":{"details":{
      "air_temperature":13.5,"cloud_area_fraction":20,"ultraviolet_index_clear_sky":3.2
    }}}}
]}}"""
