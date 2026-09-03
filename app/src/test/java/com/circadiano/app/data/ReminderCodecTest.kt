package com.circadiano.app.data

import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderCodecTest {
    @Test
    fun `json round trip preserves delimiters unicode and custom sound uri`() {
        val original = reminder.copy(
            id = "id|with\nseparators",
            label = "Mañana ☀️ | 起床\nslowly",
            soundUri = "content://sounds/custom?id=a|b&name=å",
        )

        val decoded = ReminderCodec.decode(ReminderCodec.encode(listOf(original)))

        assertTrue(decoded.isClean)
        assertEquals(listOf(original), decoded.reminders)
    }

    @Test
    fun `unknown future fields are ignored`() {
        val raw = ReminderCodec.encode(listOf(reminder)).replace(
            "\"label\":\"Morning\"",
            "\"label\":\"Morning\",\"futureField\":{\"nested\":true}",
        )
        assertEquals(listOf(reminder), ReminderCodec.decode(raw).reminders)
    }

    @Test
    fun `unknown future schema is retained as a diagnostic instead of misread`() {
        val result = ReminderCodec.decode("""{"schemaVersion":2,"reminders":[]}""")

        assertTrue(result.reminders.isEmpty())
        assertTrue(result.errors.single().contains("Unsupported reminder schema version 2"))
    }

    @Test
    fun `missing optional fields use safe defaults`() {
        val raw = """{"schemaVersion":1,"reminders":[{"id":"a","label":"A","anchor":"SUNRISE","deliveryType":"NOTIFICATION"}]}"""
        val value = ReminderCodec.decode(raw).reminders.single()
        assertEquals(0, value.offsetMinutes)
        assertTrue(value.enabled)
        assertTrue(value.sound)
        assertTrue(value.vibrate)
    }

    @Test
    fun `corrupt row does not erase valid rows and reports diagnostics`() {
        val valid = ReminderCodec.encode(listOf(reminder)).substringAfter("\"reminders\":[").substringBeforeLast("]}")
        val raw = """{"schemaVersion":1,"reminders":[$valid,{"id":"future","label":"Future","anchor":"NEW_ANCHOR","deliveryType":"NOTIFICATION"}]}"""
        val decoded = ReminderCodec.decode(raw)
        assertEquals(listOf(reminder), decoded.reminders)
        assertFalse(decoded.isClean)
        assertTrue(decoded.errors.single().contains("row 1"))
    }

    @Test
    fun `invalid total payload is retained as a reported failure`() {
        val decoded = ReminderCodec.decode("{not-json")
        assertTrue(decoded.reminders.isEmpty())
        assertFalse(decoded.isClean)
    }

    @Test
    fun `legacy pipe payload migrates every valid definition`() {
        val legacy = "id|Morning|SUNRISE|-10||ALARM|true|false|true|content://tone%7Cchosen"
        val decoded = ReminderCodec.decodeLegacy(legacy)
        assertTrue(decoded.isClean)
        assertEquals("content://tone|chosen", decoded.reminders.single().soundUri)
        assertEquals(decoded.reminders, ReminderCodec.decode(ReminderCodec.encode(decoded.reminders)).reminders)
    }

    private val reminder = RelativeReminder(
        id = "morning",
        label = "Morning",
        anchor = ReminderAnchor.SUNRISE,
        offsetMinutes = -10,
        deliveryType = DeliveryType.ALARM,
        enabled = true,
        vibrate = false,
        sound = true,
        soundUri = null,
    )
}
