package com.circadiano.core.location

import java.time.Instant
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class TimezoneFallbackTest {
    @Test
    fun `known zone resolves to its packaged regional coordinate`() {
        val result = TimezoneFallback.forZone(ZoneId.of("Atlantic/Canary"), Instant.EPOCH)
        assertEquals("Canary Islands", result.displayName)
        assertTrue(result.latitude in 27.0..29.5)
    }

    @Test
    fun `unknown named zone uses a regional centroid instead of null island`() {
        val result = TimezoneFallback.forZone(ZoneId.of("Europe/Podgorica"), Instant.EPOCH)
        assertEquals("Estimated Europe", result.displayName)
        assertNotEquals(0.0, result.latitude)
        assertNotEquals(0.0, result.longitude)
    }

    @Test
    fun `fixed offset uses the matching solar longitude`() {
        val result = TimezoneFallback.forZone(ZoneId.of("UTC+05:30"), Instant.EPOCH)
        assertEquals(82.5, result.longitude)
        assertEquals("Estimated time-zone region", result.displayName)
    }
}
