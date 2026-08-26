package com.circadiano.core.astro

import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals

class MoonPhaseTest {
    @Test
    fun `reference new moon is new`() {
        assertEquals("New moon", MoonPhase.name(LocalDate.of(2000, 1, 6)))
    }

    @Test
    fun `known astronomical events land in the expected phase`() {
        assertEquals("New moon", MoonPhase.name(LocalDate.of(2024, 4, 8)))
        assertEquals("First quarter", MoonPhase.name(LocalDate.of(2024, 9, 11)))
        assertEquals("Full moon", MoonPhase.name(LocalDate.of(2024, 9, 18)))
        assertEquals("Last quarter", MoonPhase.name(LocalDate.of(2024, 9, 24)))
    }

    @Test
    fun `one cycle later returns to the same phase`() {
        val base = MoonPhase.name(LocalDate.of(2024, 9, 18))
        val shifted = MoonPhase.name(LocalDate.of(2024, 9, 18).plusDays(30))
        assertEquals(base, shifted)
    }
}