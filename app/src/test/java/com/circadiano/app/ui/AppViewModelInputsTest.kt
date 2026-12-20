package com.circadiano.app.ui

import com.circadiano.app.data.AppPreferences
import com.circadiano.app.data.ForecastProvider
import com.circadiano.app.data.ThemePreference
import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import com.circadiano.core.model.SignalType
import com.circadiano.core.model.UserSignal
import com.circadiano.core.rhythm.SleepScheduleMode
import java.time.Instant
import java.time.ZonedDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppViewModelInputsTest {
    private val location = LocationSnapshot(
        52.52, 13.41, "Europe/Berlin", LocationSource.SAVED_PLACE,
        displayName = "Saved place", capturedAt = Instant.EPOCH,
    )
    private val sunrise = RelativeReminder(
        id = "sunrise", label = "Light", anchor = ReminderAnchor.SUNRISE, offsetMinutes = 0,
        deliveryType = DeliveryType.NOTIFICATION, enabled = true,
    )
    private val meal = UserSignal(type = SignalType.FIRST_MEAL, recordedAt = Instant.EPOCH)

    @Test
    fun `cosmetic preferences location metadata and unrelated signals leave schedule unchanged`() {
        val prefs = AppPreferences(wakeAlarmEnabled = true, reminders = listOf(sunrise))
        val edited = prefs.copy(
            theme = ThemePreference.DARK,
            forecastProvider = ForecastProvider.OFFLINE,
            lastMorningCheckInDate = "2026-12-20",
            alarmSnoozeMinutes = 5,
            firstMealOffsetMinutesAfterSunrise = 90,
        )
        val previous = alarmScheduleInputs(prefs, emptyList(), location)
        val updated = alarmScheduleInputs(edited, listOf(meal), location.copy(displayName = "Berlin"))

        assertEquals(previous, updated)
    }

    @Test
    fun `configured meal reminders use the same last first meal as the alarm coordinator`() {
        val prefs = AppPreferences(reminders = listOf(sunrise.copy(anchor = ReminderAnchor.EATING_END)))
        val previous = alarmScheduleInputs(prefs, listOf(meal), location)
        val nextMeal = meal.copy(recordedAt = Instant.EPOCH.plusSeconds(60))

        assertNotEquals(previous, alarmScheduleInputs(prefs, listOf(meal, nextMeal), location))
        assertEquals(previous, alarmScheduleInputs(prefs, listOf(meal.copy(textValue = "Notes")), location))
        assertNotEquals(
            previous,
            alarmScheduleInputs(prefs.copy(fastingHours = 16, eatingHours = 8), listOf(meal), location),
        )
    }

    @Test
    fun `active wake changes and reminder removal require reconciliation`() {
        val prefs = AppPreferences(wakeAlarmEnabled = true, reminders = listOf(sunrise))
        val previous = alarmScheduleInputs(prefs, emptyList(), location)

        assertNotEquals(previous, alarmScheduleInputs(prefs.copy(reminders = emptyList()), emptyList(), location))
        assertNotEquals(previous, alarmScheduleInputs(prefs.copy(wakeAlarmSoundUri = "content://tone"), emptyList(), location))
        assertNotEquals(
            previous,
            alarmScheduleInputs(prefs.copy(sleepScheduleMode = SleepScheduleMode.FIXED_BEDTIME), emptyList(), location),
        )
        assertNotEquals(previous, alarmScheduleInputs(prefs, emptyList(), location.copy(timeZoneId = "UTC")))
    }

    @Test
    fun `forecast selection changes on provider location or zone change`() {
        val selection = ForecastSelection(ForecastProvider.OPEN_METEO, location)

        assertEquals(selection, ForecastSelection(ForecastProvider.OPEN_METEO, location.copy(displayName = "Berlin")))
        assertNotEquals(selection, ForecastSelection(ForecastProvider.MET_NORWAY, location))
        assertNotEquals(selection, ForecastSelection(ForecastProvider.OPEN_METEO, location.copy(latitude = 48.14)))
        assertNotEquals(selection, ForecastSelection(ForecastProvider.OPEN_METEO, location.copy(timeZoneId = "UTC")))
    }

    @Test
    fun `foreground clock rebuilds after a missed transition day rollover or backward time change`() {
        val previous = ZonedDateTime.parse("2026-12-20T08:00:00+01:00[Europe/Berlin]")
        val transition = previous.plusMinutes(5)

        assertFalse(dayModelNeedsRebuild(previous, transition, previous.plusMinutes(1)))
        assertTrue(dayModelNeedsRebuild(previous, transition, transition))
        assertTrue(dayModelNeedsRebuild(previous, null, previous.plusDays(1)))
        assertTrue(dayModelNeedsRebuild(previous, transition, previous.minusMinutes(1)))
        assertTrue(dayModelNeedsRebuild(previous, transition, previous.withFixedOffsetZone()))
    }
}
