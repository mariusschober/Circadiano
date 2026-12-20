package com.circadiano.app.alarm

import com.circadiano.app.data.AppPreferences
import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import com.circadiano.core.reminder.ReminderTimeResolver
import com.circadiano.core.rhythm.CircadianPlanner
import com.circadiano.core.rhythm.FastingProtocol
import com.circadiano.core.solar.SolarCalculator
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

data class ReminderDefinition(
    val reminder: RelativeReminder,
    val isWake: Boolean,
)

class ReminderOccurrencePlanner(
    private val clock: AppClock,
    private val calculator: SolarCalculator = SolarCalculator(),
    private val planner: CircadianPlanner = CircadianPlanner(calculator),
) {
    fun definitions(preferences: AppPreferences, wakeLabel: String): List<ReminderDefinition> = buildList {
        preferences.reminders
            .filterNot { it.id == ReminderScheduler.WAKE_ALARM_ID }
            .forEach { add(ReminderDefinition(it, isWake = false)) }
        if (preferences.wakeAlarmEnabled) {
            add(
                ReminderDefinition(
                    reminder = RelativeReminder(
                        id = ReminderScheduler.WAKE_ALARM_ID,
                        label = wakeLabel,
                        anchor = ReminderAnchor.SUNRISE,
                        offsetMinutes = 0,
                        deliveryType = DeliveryType.ALARM,
                        enabled = true,
                        sound = true,
                        vibrate = true,
                        soundUri = preferences.wakeAlarmSoundUri,
                    ),
                    isWake = true,
                ),
            )
        }
    }

    fun next(
        definition: ReminderDefinition,
        preferences: AppPreferences,
        location: LocationSnapshot,
        afterOccurrence: Instant? = null,
        loggedFirstMeal: Instant? = null,
        minimumFuture: Duration = Duration.ofSeconds(45),
    ): Instant? {
        if (!definition.reminder.enabled) return null
        val zone = runCatching { ZoneId.of(location.timeZoneId) }.getOrElse { ZoneId.systemDefault() }
        val now = clock.now().atZone(zone)
        val protocol = runCatching { FastingProtocol(preferences.fastingHours, preferences.eatingHours) }
            .getOrDefault(FastingProtocol(18, 6))

        val result = if (definition.isWake) {
            ReminderTimeResolver.nextWake(
                now = now,
                minimumFuture = minimumFuture,
                planFor = { date -> windowsFor(date, now.toInstant(), location, preferences, protocol, null) },
                afterOccurrence = afterOccurrence,
            )
        } else {
            ReminderTimeResolver.findNextDailyOccurrence(
                now = now,
                minimumFuture = minimumFuture,
                afterOccurrence = afterOccurrence,
            ) { date ->
                val solar = calculator.calculate(date, location, now.toInstant())
                val meal = loggedFirstMeal?.atZone(zone)?.takeIf { it.toLocalDate() == date }
                val windows = windowsFor(date, now.toInstant(), location, preferences, protocol, meal)
                val spectral = planner.spectralWindows(solar, location)
                val dateReference = date.atStartOfDay(zone)
                ReminderTimeResolver.resolve(definition.reminder, dateReference, solar, spectral, windows)
                    ?.plusMinutes(definition.reminder.offsetMinutes.toLong())
            }
        }
        return result?.toInstant()
    }

    private fun windowsFor(
        date: LocalDate,
        now: Instant,
        location: LocationSnapshot,
        preferences: AppPreferences,
        protocol: FastingProtocol,
        loggedFirstMeal: java.time.ZonedDateTime?,
    ) = planner.plan(
        solar = calculator.calculate(date, location, now),
        protocol = protocol,
        loggedFirstMeal = loggedFirstMeal,
        preferredSleepHours = preferences.preferredSleepHours,
        sleepScheduleMode = preferences.sleepScheduleMode,
        sleepWakeOffsetMinutes = preferences.sleepWakeOffsetMinutes,
        fixedBedMinuteOfDay = preferences.fixedBedMinuteOfDay,
        firstMealOffsetMinutesAfterSunrise = preferences.firstMealOffsetMinutesAfterSunrise,
    )
}
