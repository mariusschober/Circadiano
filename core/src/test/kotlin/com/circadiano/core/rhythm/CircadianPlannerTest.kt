package com.circadiano.core.rhythm

import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import com.circadiano.core.solar.SolarCalculator
import java.time.Instant
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CircadianPlannerTest {
    private val location = LocationSnapshot(28.367, -16.722, "Atlantic/Canary", LocationSource.SAVED_PLACE, displayName = "Icod", capturedAt = Instant.EPOCH)
    private val solar = SolarCalculator().calculate(LocalDate.of(2026, 7, 18), location)
    private val planner = CircadianPlanner()

    @Test
    fun `18 to 6 protocol projects a six hour eating band`() {
        val windows = planner.plan(solar, FastingProtocol(18, 6))
        assertEquals(6, java.time.Duration.between(windows.eating.start, windows.eating.end).toHours())
        assertEquals(18, windows.fastingHours)
    }

    @Test
    fun `spectral model maintains UVA UVB D-effective ordering`() {
        val result = planner.spectralWindows(solar, location)
        val uva = assertNotNull(result.uva)
        val uvb = assertNotNull(result.uvb)
        val dEffective = assertNotNull(result.dEffective)
        assertTrue(uva.start < uvb.start)
        assertTrue(uvb.start < dEffective.start)
        assertTrue(dEffective.end < uvb.end)
        assertTrue(uvb.end < uva.end)
    }

    @Test
    fun `first meal defaults to two hours after sunrise`() {
        val windows = planner.plan(solar, FastingProtocol(18, 6))
        val sunrise = solar.sunrise ?: solar.solarNoon
        assertEquals(120, java.time.Duration.between(sunrise, windows.eating.start).toMinutes())
    }

    @Test
    fun `zero offset anchors first meal exactly at sunrise`() {
        val windows = planner.plan(solar, FastingProtocol(18, 6), firstMealOffsetMinutesAfterSunrise = 0)
        assertEquals(solar.sunrise ?: solar.solarNoon, windows.eating.start)
    }

    @Test
    fun `logged first meal overrides the projected offset`() {
        val logged = (solar.sunrise ?: solar.solarNoon).plusMinutes(45)
        val windows = planner.plan(solar, FastingProtocol(18, 6), loggedFirstMeal = logged)
        assertEquals(logged, windows.eating.start)
        assertEquals(6, java.time.Duration.between(windows.eating.start, windows.eating.end).toHours())
    }

    @Test
    fun `dawn wake lands before sunrise wake`() {
        val sunriseWake = planner.plan(solar, sleepScheduleMode = SleepScheduleMode.WAKE_AT_SUNRISE).sleep.end
        val dawnWake = planner.plan(solar, sleepScheduleMode = SleepScheduleMode.WAKE_AT_DAWN).sleep.end
        assertTrue(dawnWake.isBefore(sunriseWake))
    }

    @Test
    fun `fixed bedtime keeps the requested clock time`() {
        val windows = planner.plan(
            solar,
            sleepScheduleMode = SleepScheduleMode.FIXED_BEDTIME,
            fixedBedMinuteOfDay = 22 * 60,
        )
        assertEquals(java.time.LocalTime.of(22, 0), windows.sleep.start.toLocalTime())
    }
}

