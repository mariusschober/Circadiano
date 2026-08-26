package com.circadiano.core.rhythm

import com.circadiano.core.model.CircadianWindows
import com.circadiano.core.model.SpectralWindows
import com.circadiano.core.model.TimeWindow
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NextWindowFinderTest {
    private val zone = ZoneId.of("UTC")
    private fun at(hour: Int, minute: Int = 0) = LocalDate.of(2026, 7, 18).atTime(hour, minute).atZone(zone)

    private fun windows(
        eating: TimeWindow = TimeWindow("Eating", at(8), at(16)),
        focusMorning: TimeWindow = TimeWindow("Focus AM", at(9), at(11)),
        sleep: TimeWindow = TimeWindow("Sleep", at(23), at(7)),
    ) = CircadianWindows(
        eating = eating,
        focusMorning = focusMorning,
        focusAfternoon = TimeWindow("Focus PM", at(14), at(17)),
        workoutMorning = TimeWindow("Workout AM", at(9), at(10)),
        workoutAfternoon = TimeWindow("Workout PM", at(15), at(18)),
        windDown = TimeWindow("Wind-down", at(22), at(23)),
        sleep = sleep,
        fastingHours = 18,
        eatingHours = 6,
    )

    private fun spectral() = SpectralWindows(uva = null, uvb = null, dEffective = null)

    @Test
    fun `prefers the soonest opening window`() {
        val now = at(7, 30)
        val event = NextWindowFinder.next(now, windows(), spectral())
        assertEquals("Eating", event?.label)
        assertEquals("opens", event?.kind)
        assertEquals(at(8), event?.at)
    }

    @Test
    fun `falls back to the soonest closing window when everything is open`() {
        val allOpen = CircadianWindows(
            eating = TimeWindow("Eating", at(6), at(16)),
            focusMorning = TimeWindow("Focus AM", at(7), at(9)),
            focusAfternoon = TimeWindow("Focus PM", at(10), at(13)),
            workoutMorning = TimeWindow("Workout AM", at(7), at(8)),
            workoutAfternoon = TimeWindow("Workout PM", at(11), at(14)),
            windDown = TimeWindow("Wind-down", at(6), at(7)),
            sleep = TimeWindow("Sleep", at(6), at(14)),
            fastingHours = 18,
            eatingHours = 6,
        )
        val now = at(12, 0)
        val event = NextWindowFinder.next(now, allOpen, spectral())
        assertEquals("Focus PM", event?.label)
        assertEquals("closes", event?.kind)
        assertEquals(at(13), event?.at)
    }

    @Test
    fun `ignores windows that ended in the past`() {
        val now = at(20, 0)
        val event = NextWindowFinder.next(now, windows(sleep = TimeWindow("Sleep", at(23), at(7))), spectral())
        assertEquals("Wind-down", event?.label)
        assertEquals("opens", event?.kind)
        assertEquals(at(22), event?.at)
    }

    @Test
    fun `returns null when nothing relevant remains`() {
        val late = windows(
            eating = TimeWindow("Eating", at(0), at(6)),
            sleep = TimeWindow("Sleep", at(0), at(6)),
        )
        assertNull(NextWindowFinder.next(at(23, 59), late, spectral()))
    }

    @Test
    fun `next event flips exactly at the window boundary`() {
        val before = NextWindowFinder.next(at(7, 59, 59), windows(), spectral())
        val after = NextWindowFinder.next(at(8, 0, 1), windows(), spectral())
        assertEquals("Eating", before?.label)
        assertEquals("opens", before?.kind)
        assertEquals("Focus AM", after?.label)
        assertEquals("opens", after?.kind)
    }

    private fun at(hour: Int, minute: Int, second: Int) =
        LocalDate.of(2026, 7, 18).atTime(hour, minute, second).atZone(zone)
}
