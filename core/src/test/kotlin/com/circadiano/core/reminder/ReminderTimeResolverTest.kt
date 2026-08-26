package com.circadiano.core.reminder

import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import com.circadiano.core.model.CircadianWindows
import com.circadiano.core.rhythm.CircadianPlanner
import com.circadiano.core.solar.SolarCalculator
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals

class ReminderTimeResolverTest {
    private val location = LocationSnapshot(28.367, -16.722, "Atlantic/Canary", LocationSource.SAVED_PLACE, displayName = "Test", capturedAt = Instant.EPOCH)
    private val solar = SolarCalculator().calculate(LocalDate.of(2026, 7, 18), location)
    private val planner = CircadianPlanner()
    private val spectral = planner.spectralWindows(solar, location)
    private val windows = planner.plan(solar)
    private val reference = LocalDate.of(2026, 7, 18).atStartOfDay(ZoneId.of("Atlantic/Canary"))

    @Test
    fun `solar and rhythm anchors resolve to today's calculated times`() {
        assertEquals(solar.sunrise, resolve(ReminderAnchor.SUNRISE))
        assertEquals(windows.focusAfternoon.start, resolve(ReminderAnchor.FOCUS_PM_START))
        assertEquals(windows.workoutMorning.start, resolve(ReminderAnchor.WORKOUT_AM_START))
        assertEquals(windows.windDown.start, resolve(ReminderAnchor.WIND_DOWN_START))
    }

    @Test
    fun `custom daily anchor uses the reference local date and zone`() {
        val reminder = reminder(ReminderAnchor.CUSTOM_TIME).copy(customMinuteOfDay = 7 * 60 + 45)
        assertEquals(LocalTime.of(7, 45), ReminderTimeResolver.resolve(reminder, reference, solar, spectral, windows)?.toLocalTime())
    }

    private fun resolve(anchor: ReminderAnchor) = ReminderTimeResolver.resolve(reminder(anchor), reference, solar, spectral, windows)

    @Test
    fun `next wake uses today's wake when it is still in the future`() {
        val now = LocalDate.of(2026, 7, 18).atTime(6, 0).atZone(zone)
        assertEquals(LocalDate.of(2026, 7, 18).atTime(7, 0).atZone(zone), ReminderTimeResolver.nextWake(now, planForWakeAt(7)))
    }

    @Test
    fun `next wake rolls to tomorrow once today has passed`() {
        val now = LocalDate.of(2026, 7, 18).atTime(8, 0, 1).atZone(zone)
        assertEquals(LocalDate.of(2026, 7, 19).atTime(7, 0).atZone(zone), ReminderTimeResolver.nextWake(now, planForWakeAt(7)))
    }

    @Test
    fun `next wake honours the forty five second minimum future`() {
        val now = LocalDate.of(2026, 7, 18).atTime(6, 59, 20).atZone(zone)
        assertEquals(LocalDate.of(2026, 7, 19).atTime(7, 0).atZone(zone), ReminderTimeResolver.nextWake(now, planForWakeAt(7)))
    }

    @Test
    fun `forced next day skips today's wake entirely`() {
        val now = LocalDate.of(2026, 7, 18).atTime(5, 0).atZone(zone)
        assertEquals(
            LocalDate.of(2026, 7, 19).atTime(7, 0).atZone(zone),
            ReminderTimeResolver.nextWake(now, planForWakeAt(7), forceNextDay = true),
        )
    }

    private val zone = ZoneId.of("Atlantic/Canary")

    private fun planForWakeAt(hour: Int): (LocalDate) -> CircadianWindows = { date ->
        val end = date.atTime(hour, 0).atZone(zone)
        windows.copy(sleep = windows.sleep.copy(start = end.minusHours(8), end = end))
    }

    private fun reminder(anchor: ReminderAnchor) = RelativeReminder(
        id = anchor.name,
        label = anchor.name,
        anchor = anchor,
        offsetMinutes = 0,
        deliveryType = DeliveryType.NOTIFICATION,
        enabled = true,
    )
}
