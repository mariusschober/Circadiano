package com.circadiano.app.alarm

import android.Manifest
import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import com.circadiano.app.MainActivity
import java.time.Instant

fun interface AppClock {
    fun now(): Instant
}

data class AlarmCapabilityState(
    val notificationsGranted: Boolean,
    val exactAlarmGranted: Boolean,
    val fullScreenGranted: Boolean,
)

enum class AlarmReadiness { OFF, READY, DEGRADED, NEEDS_ATTENTION, SCHEDULING_ERROR }

enum class AlarmActionRequired {
    NONE,
    ENABLE_NOTIFICATIONS,
    ALLOW_FULL_SCREEN,
    ALLOW_EXACT_ALARMS,
    ARM_OCCURRENCE,
    FIX_SCHEDULING_ERROR,
}

data class AlarmStatus(
    val userEnabled: Boolean,
    val capabilities: AlarmCapabilityState,
    val readiness: AlarmReadiness,
    val calculatedNext: Instant?,
    val armedOccurrence: AlarmOccurrence?,
    val scheduleZoneId: String?,
    val lastSchedulingSuccess: Instant?,
    val lastSchedulingError: String?,
    val lastFiredOccurrence: AlarmOccurrence?,
    val activeRinging: AlarmOccurrence?,
    val actionRequired: AlarmActionRequired,
) {
    companion object {
        val DISABLED = AlarmStatus(
            userEnabled = false,
            capabilities = AlarmCapabilityState(false, false, false),
            readiness = AlarmReadiness.OFF,
            calculatedNext = null,
            armedOccurrence = null,
            scheduleZoneId = null,
            lastSchedulingSuccess = null,
            lastSchedulingError = null,
            lastFiredOccurrence = null,
            activeRinging = null,
            actionRequired = AlarmActionRequired.NONE,
        )
    }
}

interface AlarmScheduleGateway {
    fun capabilities(): AlarmCapabilityState
    fun arm(occurrence: AlarmOccurrence): AlarmScheduleMode
    fun cancel(occurrence: AlarmOccurrence)
}

class AndroidAlarmScheduleGateway(private val context: Context) : AlarmScheduleGateway {
    private val alarms = context.getSystemService(AlarmManager::class.java)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    override fun capabilities() = AlarmCapabilityState(
        notificationsGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
            context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
        exactAlarmGranted = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarms.canScheduleExactAlarms(),
        fullScreenGranted = Build.VERSION.SDK_INT < 34 || notifications.canUseFullScreenIntent(),
    )

    override fun arm(occurrence: AlarmOccurrence): AlarmScheduleMode {
        val operation = deliveryIntent(occurrence, create = true) ?: error("Could not create alarm PendingIntent")
        val triggerMillis = occurrence.triggerAt.toEpochMilli()
        return if (capabilities().exactAlarmGranted) {
            if (occurrence.deliveryType == com.circadiano.core.model.DeliveryType.ALARM) {
                alarms.setAlarmClock(
                    AlarmManager.AlarmClockInfo(triggerMillis, showIntent(occurrence)),
                    operation,
                )
            } else {
                alarms.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, operation)
            }
            AlarmScheduleMode.EXACT
        } else {
            alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, triggerMillis, operation)
            AlarmScheduleMode.APPROXIMATE
        }
    }

    override fun cancel(occurrence: AlarmOccurrence) {
        deliveryIntent(occurrence, create = false)?.let { operation ->
            alarms.cancel(operation)
            operation.cancel()
        }
    }

    private fun deliveryIntent(occurrence: AlarmOccurrence, create: Boolean): PendingIntent? {
        val flags = (if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE) or
            PendingIntent.FLAG_IMMUTABLE
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_DELIVER_OCCURRENCE
            data = occurrenceUri(occurrence.occurrenceId)
            putExtra(AlarmReceiver.EXTRA_OCCURRENCE_ID, occurrence.occurrenceId)
        }
        return PendingIntent.getBroadcast(context, occurrence.requestCode, intent, flags)
    }

    private fun showIntent(occurrence: AlarmOccurrence): PendingIntent = PendingIntent.getActivity(
        context,
        OccurrenceIdentity.requestCode("show:${occurrence.occurrenceId}"),
        Intent(context, MainActivity::class.java).apply {
            action = ACTION_SHOW_OCCURRENCE
            data = occurrenceUri(occurrence.occurrenceId)
        },
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    companion object {
        const val ACTION_DELIVER_OCCURRENCE = "com.circadiano.app.action.DELIVER_OCCURRENCE"
        const val ACTION_SHOW_OCCURRENCE = "com.circadiano.app.action.SHOW_OCCURRENCE"

        fun occurrenceUri(id: String): Uri = Uri.Builder()
            .scheme("circadiano")
            .authority("alarm-occurrence")
            .appendPath(id)
            .build()
    }
}
