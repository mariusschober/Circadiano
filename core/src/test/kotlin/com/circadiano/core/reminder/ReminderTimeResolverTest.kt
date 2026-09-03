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
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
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
        assertEquals(spectral.uva?.start, resolve(ReminderAnchor.UVA_START))
        assertEquals(spectral.uvb?.start, resolve(ReminderAnchor.UVB_START))
        assertEquals(spectral.dEffective?.start, resolve(ReminderAnchor.D_EFFECTIVE_START))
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
    fun `after occurrence skips an already handled wake`() {
        val now = LocalDate.of(2026, 7, 18).atTime(5, 0).atZone(zone)
        assertEquals(
            LocalDate.of(2026, 7, 19).atTime(7, 0).atZone(zone),
            ReminderTimeResolver.nextWake(
                now,
                planForWakeAt(7),
                afterOccurrence = LocalDate.of(2026, 7, 18).atTime(7, 0).atZone(zone).toInstant(),
            ),
        )
    }

    @Test
    fun `fixed bedtime at 02 during yesterday sleep selects the coming morning`() {
        val realPlanner = CircadianPlanner()
        val now = LocalDate.of(2026, 7, 19).atTime(2, 0).atZone(zone)
        val result = ReminderTimeResolver.nextWake(now, planFor = { date ->
            realPlanner.plan(
                SolarCalculator().calculate(date, location, now.toInstant()),
                preferredSleepHours = 7.5,
                sleepScheduleMode = com.circadiano.core.rhythm.SleepScheduleMode.FIXED_BEDTIME,
                fixedBedMinuteOfDay = 22 * 60,
            )
        })

        assertEquals(LocalDate.of(2026, 7, 19).atTime(5, 30).atZone(zone), result)
    }

    @Test
    fun `real fixed bedtime resolver crosses month year and leap boundaries`() {
        listOf(
            Triple(location, ZoneId.of("Atlantic/Canary"), LocalDate.of(2026, 1, 1)),
            Triple(location.copy(latitude = 52.52, longitude = 13.405), ZoneId.of("Europe/Berlin"), LocalDate.of(2028, 2, 29)),
            Triple(location.copy(latitude = 40.7128, longitude = -74.006), ZoneId.of("America/New_York"), LocalDate.of(2026, 12, 31)),
            Triple(location.copy(latitude = -33.8688, longitude = 151.2093), ZoneId.of("Australia/Sydney"), LocalDate.of(2027, 1, 1)),
        ).forEach { (baseLocation, testZone, date) ->
            val testLocation = baseLocation.copy(timeZoneId = testZone.id)
            val now = date.atTime(2, 0).atZone(testZone)
            val result = nextRealFixedWake(now, testLocation, 22 * 60)
            assertEquals(date, result.toLocalDate(), "$testZone at $date")
            assertEquals(LocalTime.of(5, 30), result.toLocalTime(), "$testZone at $date")
        }
    }

    @Test
    fun `real fixed bedtime resolver handles spring gap and autumn overlap`() {
        val berlin = location.copy(latitude = 52.52, longitude = 13.405, timeZoneId = "Europe/Berlin")
        val springNow = LocalDate.of(2026, 3, 29).atTime(0, 30).atZone(ZoneId.of("Europe/Berlin"))
        val autumnNow = LocalDate.of(2026, 10, 25).atTime(0, 30).atZone(ZoneId.of("Europe/Berlin"))

        assertEquals(LocalDate.of(2026, 3, 29), nextRealFixedWake(springNow, berlin, 22 * 60).toLocalDate())
        assertEquals(LocalTime.of(6, 30), nextRealFixedWake(springNow, berlin, 22 * 60).toLocalTime())
        assertEquals(LocalDate.of(2026, 10, 25), nextRealFixedWake(autumnNow, berlin, 22 * 60).toLocalDate())
        assertEquals(LocalTime.of(4, 30), nextRealFixedWake(autumnNow, berlin, 22 * 60).toLocalTime())
    }

    @Test
    fun `fixed bedtimes on both sides of noon resolve from adjacent plans`() {
        val now = LocalDate.of(2026, 7, 19).atTime(1, 0).atZone(zone)
        assertEquals(LocalDate.of(2026, 7, 19).atTime(9, 30).atZone(zone), nextRealFixedWake(now, location, 2 * 60))
        assertEquals(LocalDate.of(2026, 7, 19).atTime(17, 30).atZone(zone), nextRealFixedWake(now, location, 10 * 60))
        assertEquals(LocalDate.of(2026, 7, 19).atTime(21, 30).atZone(zone), nextRealFixedWake(now, location, 14 * 60))
    }

    @Test
    fun `minimum future boundary is strictly later than forty five seconds`() {
        val now = LocalDate.of(2026, 7, 18).atTime(6, 59, 15).atZone(zone)
        assertEquals(
            LocalDate.of(2026, 7, 19).atTime(7, 0).atZone(zone),
            ReminderTimeResolver.nextWake(now, planForWakeAt(7), minimumFuture = Duration.ofSeconds(45)),
        )
    }

    private val zone = ZoneId.of("Atlantic/Canary")

    private fun planForWakeAt(hour: Int): (LocalDate) -> CircadianWindows = { date ->
        val end = date.atTime(hour, 0).atZone(zone)
        windows.copy(sleep = windows.sleep.copy(start = end.minusHours(8), end = end))
    }

    private fun nextRealFixedWake(
        now: ZonedDateTime,
        testLocation: LocationSnapshot,
        fixedBedMinute: Int,
    ): ZonedDateTime {
        val realPlanner = CircadianPlanner()
        val calculator = SolarCalculator()
        return ReminderTimeResolver.nextWake(now, planFor = { date ->
            realPlanner.plan(
                calculator.calculate(date, testLocation, now.toInstant()),
                preferredSleepHours = 7.5,
                sleepScheduleMode = com.circadiano.core.rhythm.SleepScheduleMode.FIXED_BEDTIME,
                fixedBedMinuteOfDay = fixedBedMinute,
            )
        })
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
