package com.circadiano.core.location

import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import java.time.Instant
import java.time.ZoneId
import kotlin.math.round

object TimezoneFallback {
    private data class Region(val lat: Double, val lon: Double, val name: String)

    private val regions = mapOf(
        "Atlantic/Canary" to Region(28.29, -16.63, "Canary Islands"),
        "Europe/Berlin" to Region(52.52, 13.41, "Berlin region"),
        "Europe/London" to Region(51.51, -0.13, "London region"),
        "America/New_York" to Region(40.71, -74.01, "New York region"),
        "America/Los_Angeles" to Region(34.05, -118.24, "Los Angeles region"),
        "Australia/Sydney" to Region(-33.87, 151.21, "Sydney region"),
        "Asia/Tokyo" to Region(35.68, 139.69, "Tokyo region"),
    )

    private val regionalCentroids = mapOf(
        "Europe" to Region(50.0, 10.0, "Estimated Europe"),
        "America" to Region(39.0, -98.0, "Estimated Americas"),
        "Asia" to Region(30.0, 100.0, "Estimated Asia"),
        "Africa" to Region(0.0, 20.0, "Estimated Africa"),
        "Australia" to Region(-25.0, 135.0, "Estimated Australia"),
        "Pacific" to Region(0.0, -160.0, "Estimated Pacific region"),
        "Atlantic" to Region(0.0, -30.0, "Estimated Atlantic region"),
        "Indian" to Region(-10.0, 75.0, "Estimated Indian Ocean region"),
        "Antarctica" to Region(-75.0, 0.0, "Estimated Antarctica"),
    )

    fun current(now: Instant = Instant.now()): LocationSnapshot = forZone(ZoneId.systemDefault(), now)

    fun forZone(zoneId: ZoneId, now: Instant = Instant.now()): LocationSnapshot {
        val zone = zoneId.id
        val region = regions[zone]
            ?: regionalCentroids.entries.firstOrNull { zone.startsWith("${it.key}/") }?.value
            ?: run {
                val offsetHours = zoneId.rules.getOffset(now).totalSeconds / 3600.0
                val estimatedLongitude = (round(offsetHours * 15.0 * 100.0) / 100.0).coerceIn(-180.0, 180.0)
                Region(0.0, estimatedLongitude, "Estimated time-zone region")
            }
        return LocationSnapshot(
            latitude = region.lat,
            longitude = region.lon,
            timeZoneId = zone,
            source = LocationSource.TIMEZONE_ESTIMATE,
            displayName = region.name,
            capturedAt = now,
        )
    }
}
