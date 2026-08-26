package com.circadiano.core.astro

import java.time.LocalDate
import kotlin.math.floor

object MoonPhase {
    /**
     * Approximate synodic moon phase name for [date] (UTC-based day count).
     * Good enough for header display; not an ephemeris.
     */
    fun name(date: LocalDate): String {
        // Known new moon reference: 2000-01-06
        val ref = LocalDate.of(2000, 1, 6).toEpochDay()
        val days = (date.toEpochDay() - ref).toDouble()
        val cycle = 29.53058867
        val age = ((days % cycle) + cycle) % cycle
        val idx = floor((age / cycle) * 8.0 + 0.5).toInt() % 8
        return when (idx) {
            0 -> "New moon"
            1 -> "Waxing crescent"
            2 -> "First quarter"
            3 -> "Waxing gibbous"
            4 -> "Full moon"
            5 -> "Waning gibbous"
            6 -> "Last quarter"
            else -> "Waning crescent"
        }
    }
}
