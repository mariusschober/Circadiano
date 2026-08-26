package com.circadiano.core.solar

import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import com.circadiano.core.model.PolarState
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import java.time.Duration

class SolarCalculatorTest {
    private val calculator = SolarCalculator()

    @Test
    fun `Canary summer solar events are ordered and plausible`() {
        val location = location(28.367, -16.722, "Atlantic/Canary")
        val result = calculator.calculate(LocalDate.of(2026, 7, 18), location, Instant.parse("2026-07-18T10:00:00Z"))
        assertEquals(PolarState.NORMAL, result.polarState)
        val dawn = assertNotNull(result.civilDawn)
        val sunrise = assertNotNull(result.sunrise)
        val sunset = assertNotNull(result.sunset)
        val dusk = assertNotNull(result.civilDusk)
        assertTrue(dawn < sunrise)
        assertTrue(sunrise < result.solarNoon)
        assertTrue(result.solarNoon < sunset)
        assertTrue(sunset < dusk)
        assertTrue(result.dayLength.toHours() in 13..14)
        assertTrue(Duration.between(sunrise, java.time.LocalTime.of(7, 20).atDate(result.date).atZone(java.time.ZoneId.of("Atlantic/Canary"))).abs() < Duration.ofMinutes(10))
    }

    @Test
    fun `Berlin winter and summer day lengths differ`() {
        val location = location(52.52, 13.405, "Europe/Berlin")
        val winter = calculator.calculate(LocalDate.of(2026, 12, 21), location)
        val summer = calculator.calculate(LocalDate.of(2026, 6, 21), location)
        assertTrue(summer.dayLength > winter.dayLength)
    }

    @Test
    fun `Tromso midsummer is polar day`() {
        val result = calculator.calculate(LocalDate.of(2026, 6, 21), location(69.6492, 18.9553, "Europe/Oslo"))
        assertEquals(PolarState.POLAR_DAY, result.polarState)
    }

    @Test
    fun `Tromso midwinter is polar night`() {
        val result = calculator.calculate(LocalDate.of(2026, 12, 21), location(69.6492, 18.9553, "Europe/Oslo"))
        assertEquals(PolarState.POLAR_NIGHT, result.polarState)
    }

    @Test
    fun `events remain on the requested local date across DST changes`() {
        val berlin = location(52.52, 13.405, "Europe/Berlin")
        listOf(LocalDate.of(2026, 3, 29), LocalDate.of(2026, 10, 25)).forEach { date ->
            val result = calculator.calculate(date, berlin)
            assertEquals(date, assertNotNull(result.sunrise).toLocalDate())
            assertEquals(date, assertNotNull(result.sunset).toLocalDate())
        }
    }

    @Test
    fun `southern hemisphere summer produces a long Sydney day`() {
        val result = calculator.calculate(LocalDate.of(2026, 12, 21), location(-33.8688, 151.2093, "Australia/Sydney"))
        assertTrue(result.dayLength.toHours() >= 14)
    }

    @Test
    fun `leap day calculations remain finite in New York`() {
        val result = calculator.calculate(LocalDate.of(2028, 2, 29), location(40.7128, -74.0060, "America/New_York"))
        assertNotNull(result.sunrise)
        assertNotNull(result.sunset)
        assertTrue(result.position.elevationDegrees.isFinite())
    }

    private fun location(lat: Double, lon: Double, zone: String) = LocationSnapshot(
        latitude = lat,
        longitude = lon,
        timeZoneId = zone,
        source = LocationSource.SAVED_PLACE,
        displayName = "Test",
        capturedAt = Instant.EPOCH,
    )
}
