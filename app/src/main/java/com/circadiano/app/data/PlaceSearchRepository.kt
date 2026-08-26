package com.circadiano.app.data

import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import org.json.JSONObject

data class PlaceResult(
    val displayName: String,
    val latitude: Double,
    val longitude: Double,
    val timeZoneId: String,
)

class PlaceSearchRepository {
    fun search(query: String): Result<List<PlaceResult>> = runCatching {
        val encoded = URLEncoder.encode(query.trim(), StandardCharsets.UTF_8.name())
        val connection = URL("https://geocoding-api.open-meteo.com/v1/search?name=$encoded&count=5&language=en&format=json").openConnection() as HttpURLConnection
        val payload = try {
            connection.connectTimeout = 8_000
            connection.readTimeout = 8_000
            connection.setRequestProperty("Accept", "application/json")
            if (connection.responseCode !in 200..299) error("Search provider returned ${connection.responseCode}")
            connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
        val results = JSONObject(payload).optJSONArray("results") ?: return@runCatching emptyList()
        (0 until results.length()).map { index ->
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
    }
}

