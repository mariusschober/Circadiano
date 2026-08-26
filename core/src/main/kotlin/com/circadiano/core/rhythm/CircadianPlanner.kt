package com.circadiano.core.rhythm

import com.circadiano.core.model.CircadianWindows
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.SolarSnapshot
import com.circadiano.core.model.SpectralWindows
import com.circadiano.core.model.TimeWindow
import com.circadiano.core.solar.SolarCalculator
import java.time.Duration
import java.time.ZonedDateTime

data class FastingProtocol(val fastingHours: Int, val eatingHours: Int) {
    init {
        require(fastingHours + eatingHours == 24)
        require(eatingHours in 1..23)
    }

    val label: String get() = "$fastingHours:$eatingHours"

    companion object {
        val Common = listOf(
            FastingProtocol(12, 12),
            FastingProtocol(14, 10),
            FastingProtocol(16, 8),
            FastingProtocol(18, 6),
            FastingProtocol(20, 4),
        )
    }
}

enum class SleepScheduleMode {
    WAKE_AT_SUNRISE,
    WAKE_AT_DAWN,
    FIXED_BEDTIME,
}

/** Solar-anchored product windows for the day compass. */
class CircadianPlanner(private val solarCalculator: SolarCalculator = SolarCalculator()) {
    fun plan(
        solar: SolarSnapshot,
        protocol: FastingProtocol = FastingProtocol(18, 6),
        loggedFirstMeal: ZonedDateTime? = null,
        preferredSleepHours: Double = 7.5,
        sleepScheduleMode: SleepScheduleMode = SleepScheduleMode.WAKE_AT_SUNRISE,
        sleepWakeOffsetMinutes: Int = 0,
        fixedBedMinuteOfDay: Int = 22 * 60,
        firstMealOffsetMinutesAfterSunrise: Int = 120,
    ): CircadianWindows {
        val sunrise = solar.sunrise ?: solar.solarNoon.minusHours(6)
        val sunset = solar.sunset ?: solar.solarNoon.plusHours(6)
        val dawn = solar.civilDawn ?: sunrise.minusMinutes(30)
        val mealStart = loggedFirstMeal
            ?: sunrise.plusMinutes(firstMealOffsetMinutesAfterSunrise.coerceIn(0, 6 * 60).toLong())
        val sleepMinutes = (preferredSleepHours.coerceIn(5.0, 10.0) * 60).toLong()

        val (bedStart, bedEnd) = when (sleepScheduleMode) {
            SleepScheduleMode.WAKE_AT_SUNRISE -> {
                val wake = sunrise.plusMinutes(sleepWakeOffsetMinutes.toLong())
                wake.minusMinutes(sleepMinutes) to wake
            }
            SleepScheduleMode.WAKE_AT_DAWN -> {
                val wake = dawn.plusMinutes(sleepWakeOffsetMinutes.toLong())
                wake.minusMinutes(sleepMinutes) to wake
            }
            SleepScheduleMode.FIXED_BEDTIME -> {
                val start = solar.solarNoon.toLocalDate()
                    .atStartOfDay(solar.solarNoon.zone)
                    .plusMinutes(fixedBedMinuteOfDay.toLong().coerceIn(0, 24 * 60 - 1L))
                // If fixed bed is after noon projection on same calendar morning, keep evening bed
                val bed = if (start.isBefore(solar.solarNoon)) start.plusDays(1) else start
                bed to bed.plusMinutes(sleepMinutes)
            }
        }
        val windDownEnd = bedStart
        val windDownStart = minOf(sunset.minusMinutes(35), windDownEnd.minusMinutes(60))
        val windDown = TimeWindow("Wind-down", windDownStart, windDownEnd)

        return CircadianWindows(
            eating = TimeWindow("Eating", mealStart, mealStart.plusHours(protocol.eatingHours.toLong())),
            focusMorning = TimeWindow("Focus AM", sunrise.plusMinutes(85), sunrise.plusMinutes(250)),
            focusAfternoon = TimeWindow("Focus PM", solar.solarNoon.plusMinutes(67), solar.solarNoon.plusMinutes(207)),
            workoutMorning = TimeWindow("Workout AM", sunrise.plusMinutes(15), sunrise.plusMinutes(60)),
            workoutAfternoon = TimeWindow("Workout PM", sunset.minusMinutes(305), sunset.minusMinutes(155)),
            windDown = windDown,
            sleep = TimeWindow("Sleep", bedStart, bedEnd),
            fastingHours = protocol.fastingHours,
            eatingHours = protocol.eatingHours,
        )
    }

    fun spectralWindows(solar: SolarSnapshot, location: LocationSnapshot): SpectralWindows = SpectralWindows(
        uva = thresholdWindow(solar, location, "UVA", 10.0),
        uvb = thresholdWindow(solar, location, "UVB", 35.0),
        dEffective = thresholdWindow(solar, location, "D-effective UV", 45.0),
    )

    private fun thresholdWindow(
        solar: SolarSnapshot,
        location: LocationSnapshot,
        label: String,
        elevationThreshold: Double,
    ): TimeWindow? {
        val startBound = (solar.civilDawn ?: solar.solarNoon.minusHours(12)).withSecond(0).withNano(0)
        val endBound = (solar.civilDusk ?: solar.solarNoon.plusHours(12)).withSecond(0).withNano(0)
        val noon = solar.solarNoon
        if (elevation(noon, location) < elevationThreshold) return null

        val start = if (elevation(startBound, location) >= elevationThreshold) {
            startBound
        } else {
            crossing(startBound, noon, location, elevationThreshold, rising = true).ceilToMinute()
        }
        val end = if (elevation(endBound, location) >= elevationThreshold) {
            endBound
        } else {
            crossing(noon, endBound, location, elevationThreshold, rising = false).withSecond(0).withNano(0)
        }
        return if (Duration.between(start, end).toMinutes() > 0) TimeWindow(label, start, end) else null
    }

    private fun crossing(
        lowerBound: ZonedDateTime,
        upperBound: ZonedDateTime,
        location: LocationSnapshot,
        threshold: Double,
        rising: Boolean,
    ): ZonedDateTime {
        var lower = lowerBound
        var upper = upperBound
        while (Duration.between(lower, upper).seconds > 30) {
            val midpoint = lower.plusSeconds(Duration.between(lower, upper).seconds / 2)
            val above = elevation(midpoint, location) >= threshold
            if (above == rising) upper = midpoint else lower = midpoint
        }
        return if (rising) upper else lower
    }

    private fun elevation(time: ZonedDateTime, location: LocationSnapshot): Double =
        solarCalculator.position(time.toInstant(), location.latitude, location.longitude).elevationDegrees

    private fun ZonedDateTime.ceilToMinute(): ZonedDateTime =
        if (second == 0 && nano == 0) this else plusMinutes(1).withSecond(0).withNano(0)
}
