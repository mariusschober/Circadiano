package com.circadiano.app.alarm

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AlarmSoundFallbackTest {
    @Test
    fun `custom sound is followed by audible system fallbacks`() {
        val custom = "content://missing/alarm"
        val alarm = "content://settings/system/alarm_alert"
        val notification = "content://settings/system/notification_sound"

        assertEquals(
            listOf(custom, alarm, notification),
            AlarmSoundFallback.candidates(custom, alarm, notification),
        )
    }

    @Test
    fun `duplicate system fallback is attempted only once`() {
        val same = "content://settings/system/tone"
        assertEquals(listOf(same), AlarmSoundFallback.candidates(null, same, same))
    }

    @Test
    fun `bundled generated fallback contains an audible pulse and bounded silence`() {
        val samples = AlarmFallbackTone.samples()

        assertEquals(AlarmFallbackTone.SAMPLE_RATE, samples.size)
        assertTrue(samples.take(samples.size / 2).any { it != 0.toShort() })
        assertTrue(samples.drop(samples.size / 2).all { it == 0.toShort() })
        assertTrue(samples.all { it.toInt() in Short.MIN_VALUE..Short.MAX_VALUE })
    }
}
