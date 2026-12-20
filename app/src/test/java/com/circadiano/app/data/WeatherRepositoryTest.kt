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
        cache.put(ForecastCacheEntity("weather:1.0,2.0:UTC", WEATHER_JSON, now.minusSeconds(61 * 60).toEpochMilli()))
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
