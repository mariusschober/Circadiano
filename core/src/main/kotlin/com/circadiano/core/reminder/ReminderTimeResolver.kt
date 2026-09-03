package com.circadiano.core.reminder

import com.circadiano.core.model.CircadianWindows
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import com.circadiano.core.model.SolarSnapshot
import com.circadiano.core.model.SpectralWindows
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZonedDateTime

object ReminderTimeResolver {
    /**
     * The next future wake time for the sleep schedule.
     *
     * [planFor] computes the planned windows for a plan date. A fixed-bedtime plan can start on
     * that date and end on the following date, so the next wake is not necessarily produced by
     * the plan whose date equals [now]'s local date. Adjacent plans are therefore considered and
     * the earliest wake at least [minimumFuture] ahead is returned.
     */
    fun nextWake(
        now: ZonedDateTime,
        planFor: (LocalDate) -> CircadianWindows,
        minimumFuture: Duration = Duration.ofSeconds(45),
        afterOccurrence: Instant? = null,
    ): ZonedDateTime = nextDailyOccurrence(now, minimumFuture, afterOccurrence) { date ->
        planFor(date).sleep.end
    }

    /**
     * Resolves a daily value without assuming its plan date and occurrence date are identical.
     * The extra future day is a defensive bound for unusual zone transitions and plan functions.
     */
    fun nextDailyOccurrence(
        now: ZonedDateTime,
        minimumFuture: Duration = Duration.ofSeconds(45),
        afterOccurrence: Instant? = null,
        occurrenceFor: (LocalDate) -> ZonedDateTime?,
    ): ZonedDateTime = findNextDailyOccurrence(now, minimumFuture, afterOccurrence, occurrenceFor)
        ?: error("No future occurrence resolved within adjacent plan dates")

    /** Nullable form for anchors which legitimately do not exist during polar day/night. */
    fun findNextDailyOccurrence(
        now: ZonedDateTime,
        minimumFuture: Duration = Duration.ofSeconds(45),
        afterOccurrence: Instant? = null,
        occurrenceFor: (LocalDate) -> ZonedDateTime?,
    ): ZonedDateTime? {
        val threshold = now.toInstant().plus(minimumFuture)
        val base = now.toLocalDate()
        return (-1L..2L)
            .mapNotNull { offset -> occurrenceFor(base.plusDays(offset)) }
            .filter { candidate -> candidate.toInstant().isAfter(threshold) }
            .filter { candidate -> afterOccurrence == null || candidate.toInstant().isAfter(afterOccurrence) }
            .minByOrNull { candidate -> candidate.toInstant() }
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
