package com.circadiano.app.data

import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import kotlinx.coroutines.CancellationException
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
        val places = if (results == null) emptyList() else (0 until results.length()).map { index ->
            val item = results.getJSONObject(index)
            val name = listOf(
                item.getString("name"),
                item.optString("admin1").takeIf { it.isNotBlank() },
                item.optString("country").takeIf { it.isNotBlank() },
            ).filterNotNull().distinct().joinToString(", ")
            PlaceResult(
                displayName = name,
                latitude = item.getDouble("latitude"),
                longitude = item.getDouble("longitude"),
                timeZoneId = item.getString("timezone"),
            )
        }
        Result.success(places)
    } catch (cancellation: CancellationException) {
        throw cancellation
    } catch (error: Exception) {
        Result.failure(error)
    }
}
