package com.circadiano.app.alarm

import java.time.Instant
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OccurrenceIdentityTest {
    @Test
    fun `parent identity is stable and includes definition trigger and zone`() {
        val at = Instant.parse("2026-09-03T06:00:00Z")
        val value = OccurrenceIdentity.parent("wake-sunrise", at, "Atlantic/Canary")
        assertEquals(value, OccurrenceIdentity.parent("wake-sunrise", at, "Atlantic/Canary"))
        assertNotEquals(value, OccurrenceIdentity.parent("wake-sunrise", at.plusSeconds(1), "Atlantic/Canary"))
        assertNotEquals(value, OccurrenceIdentity.parent("wake-sunrise", at, "Europe/Berlin"))
    }

    @Test
    fun `repeated snooze keeps one child identity without nesting`() {
        val parent = OccurrenceIdentity.parent("ordinary-reminder", Instant.EPOCH, "UTC")
        val child = OccurrenceIdentity.snooze(parent)
        assertEquals(child, OccurrenceIdentity.snooze(parent))
        assertTrue(child.startsWith("snooze-"))
        assertFalse(child.removePrefix("snooze-").contains("snooze-"))
    }

    @Test
    fun `request code is positive stable and not String hashCode`() {
        val id = "parent-stable-identity"
        val code = OccurrenceIdentity.requestCode(id)
        assertTrue(code >= 0)
        assertEquals(code, OccurrenceIdentity.requestCode(id))
        assertNotEquals(id.hashCode(), code)
    }

    @Test
    fun `legacy cleanup enumerates parent and bounded nested snoozes`() {
        val ids = LegacyAlarmCleanup.legacyOccurrenceIds("wake")

        assertEquals("wake", ids.first())
        assertEquals("snooze-wake", ids[1])
        assertEquals("snooze-snooze-wake", ids[2])
        assertEquals(65, ids.size)
    }
}
