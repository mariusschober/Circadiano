package com.circadiano.app.alarm

import com.circadiano.core.model.DeliveryType
import java.nio.charset.StandardCharsets
import java.security.MessageDigest
import java.time.Instant

enum class OccurrenceKind { PARENT, SNOOZE }
enum class OccurrenceState {
    PENDING,
    ARMED,
    RECEIVED,
    RINGING,
    FALLBACK_NOTIFIED,
    DELIVERED,
    DISMISSED,
    SNOOZED,
    TIMED_OUT,
    CANCELED,
    FAILED,
}
enum class AlarmScheduleMode { EXACT, APPROXIMATE }

data class AlarmOccurrence(
    val occurrenceId: String,
    val definitionId: String,
    val parentOccurrenceId: String?,
    val kind: OccurrenceKind,
    val deliveryType: DeliveryType,
    val isWake: Boolean,
    val triggerAt: Instant,
    val scheduleZoneId: String,
    val requestCode: Int,
    val label: String,
    val sound: Boolean,
    val vibrate: Boolean,
    val soundUri: String?,
    val state: OccurrenceState,
    val scheduleMode: AlarmScheduleMode?,
    val createdAt: Instant,
    val updatedAt: Instant,
    val lastError: String?,
    val scheduledAt: Instant? = null,
    val receivedAt: Instant? = null,
)

object OccurrenceIdentity {
    private const val HEX = "0123456789abcdef"

    fun parent(definitionId: String, triggerAt: Instant, zoneId: String): String =
        "parent-${digest("$definitionId|${triggerAt.toEpochMilli()}|$zoneId")}"

    fun snooze(parentOccurrenceId: String): String = "snooze-${digest(parentOccurrenceId)}"

    fun requestCode(seed: String): Int {
        val digest = MessageDigest.getInstance("SHA-256").digest(seed.toByteArray(StandardCharsets.UTF_8))
        return ((digest[0].toInt() and 0x7f) shl 24) or
            ((digest[1].toInt() and 0xff) shl 16) or
            ((digest[2].toInt() and 0xff) shl 8) or
            (digest[3].toInt() and 0xff)
    }

    private fun digest(value: String): String = MessageDigest.getInstance("SHA-256")
        .digest(value.toByteArray(StandardCharsets.UTF_8))
        .joinToString("") { byte ->
            val unsigned = byte.toInt() and 0xff
            "${HEX[unsigned ushr 4]}${HEX[unsigned and 0x0f]}"
        }
}
