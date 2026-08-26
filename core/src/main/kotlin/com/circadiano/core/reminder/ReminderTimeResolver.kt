package com.circadiano.core.reminder

import com.circadiano.core.model.CircadianWindows
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import com.circadiano.core.model.SolarSnapshot
import com.circadiano.core.model.SpectralWindows
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

object ReminderTimeResolver {
    /**
     * The next future wake time for the sleep schedule.
     *
     * [planFor] computes the planned windows for a given calendar date. Today's wake is used only
     * when it is at least 45 seconds in the future; otherwise (or when [forceNextDay] is set,
     * e.g. right after dismissing today's wake) the next calendar day's wake is returned.
     */
    fun nextWake(
        now: ZonedDateTime,
        planFor: (LocalDate) -> CircadianWindows,
        forceNextDay: Boolean = false,
    ): ZonedDateTime {
        var date = now.toLocalDate()
        if (forceNextDay) date = date.plusDays(1)
        var fire = planFor(date).sleep.end
        if (!forceNextDay && !fire.isAfter(now.plusSeconds(45))) {
            date = date.plusDays(1)
            fire = planFor(date).sleep.end
        }
        return fire
    }
    fun resolve(
        reminder: RelativeReminder,
        dateReference: ZonedDateTime,
        solar: SolarSnapshot,
        spectral: SpectralWindows,
        windows: CircadianWindows,
    ): ZonedDateTime? = when (reminder.anchor) {
        ReminderAnchor.CIVIL_DAWN -> solar.civilDawn
        ReminderAnchor.SUNRISE -> solar.sunrise
        ReminderAnchor.UVA_START -> spectral.uva?.start
        ReminderAnchor.UVB_START -> spectral.uvb?.start
        ReminderAnchor.D_EFFECTIVE_START -> spectral.dEffective?.start
        ReminderAnchor.SOLAR_NOON -> solar.solarNoon
        ReminderAnchor.SUNSET -> solar.sunset
        ReminderAnchor.CIVIL_DUSK -> solar.civilDusk
        ReminderAnchor.EATING_START -> windows.eating.start
        ReminderAnchor.EATING_END -> windows.eating.end
        ReminderAnchor.FOCUS_AM_START -> windows.focusMorning.start
        ReminderAnchor.FOCUS_PM_START -> windows.focusAfternoon.start
        ReminderAnchor.WORKOUT_AM_START -> windows.workoutMorning.start
        ReminderAnchor.WORKOUT_PM_START -> windows.workoutAfternoon.start
        ReminderAnchor.WIND_DOWN_START -> windows.windDown.start
        ReminderAnchor.CUSTOM_TIME -> reminder.customMinuteOfDay?.let { minute ->
            dateReference.toLocalDate().atTime(LocalTime.of(minute / 60, minute % 60)).atZone(dateReference.zone)
        }
    }
}
