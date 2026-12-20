package com.circadiano.app.data

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CancellationException
import java.time.ZoneId
import org.json.JSONObject

data class PlaceResult(
    val displayName: String,
    val latitude: Double,
    val longitude: Double,
    val timeZoneId: String,
)

class PlaceSearchRepository(
    private val http: ForecastHttpClient = SafeForecastHttpClient(),
) {
    suspend fun search(query: String): Result<List<PlaceResult>> = try {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        val payload = http.get("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=en&format=json")
        val results = JSONObject(payload).optJSONArray("results")
        val places = if (results == null) emptyList() else (0 until results.length()).mapNotNull { index ->
            val item = results.optJSONObject(index) ?: return@mapNotNull null
            val zone = item.optString("timezone")
            val latitude = item.optDouble("latitude")
            val longitude = item.optDouble("longitude")
            if (item.optString("name").isBlank() || latitude !in -90.0..90.0 ||
                longitude !in -180.0..180.0 || runCatching { ZoneId.of(zone) }.isFailure
            ) return@mapNotNull null
            val name = listOf(
                item.getString("name"),
                item.optString("admin1").takeIf { it.isNotBlank() },
                item.optString("country").takeIf { it.isNotBlank() },
            ).filterNotNull().distinct().joinToString(", ")
            PlaceResult(
                displayName = name,
                latitude = latitude,
                longitude = longitude,
                timeZoneId = zone,
            )
        }
        Result.success(places)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        Result.failure(error)
    }
}
