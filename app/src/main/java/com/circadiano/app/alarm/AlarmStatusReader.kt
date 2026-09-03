package com.circadiano.app.alarm

import com.circadiano.app.data.AppPreferences
import com.circadiano.core.location.TimezoneFallback

class AlarmStatusReader(
    private val occurrences: OccurrenceStore,
    private val scheduler: AlarmScheduleGateway,
    private val planner: ReminderOccurrencePlanner,
    private val wakeLabel: String,
) {
    suspend fun read(preferences: AppPreferences): AlarmStatus {
        val capabilities = scheduler.capabilities()
        if (!preferences.wakeAlarmEnabled) {
            return AlarmStatus.DISABLED.copy(capabilities = capabilities)
        }
        val definition = planner.definitions(preferences, wakeLabel).firstOrNull { it.isWake }
        val location = preferences.savedLocation ?: TimezoneFallback.current()
        val calculated = definition?.let { planner.next(it, preferences, location) }
        val all = occurrences.all().filter { it.definitionId == ReminderScheduler.WAKE_ALARM_ID }
        val armed = all.filter { it.kind == OccurrenceKind.PARENT && it.state == OccurrenceState.ARMED }
            .minByOrNull { it.triggerAt }
        val latestFailure = all.filter { it.state == OccurrenceState.FAILED && it.lastError != null }
            .maxByOrNull { it.updatedAt }
        val lastSuccess = all.mapNotNull { it.scheduledAt }.maxOrNull()
        val error = latestFailure?.takeIf { failure ->
            lastSuccess == null || failure.updatedAt.isAfter(lastSuccess)
        }
        val lastFired = all.mapNotNull { occurrence ->
            occurrence.receivedAt?.let { receivedAt -> receivedAt to occurrence }
        }.maxByOrNull { it.first }?.second
        val ringing = all.filter {
            it.state == OccurrenceState.RINGING || it.state == OccurrenceState.RECEIVED ||
                it.state == OccurrenceState.FALLBACK_NOTIFIED
        }
            .minByOrNull { it.triggerAt }

        val action = when {
            !capabilities.notificationsGranted -> AlarmActionRequired.ENABLE_NOTIFICATIONS
            !capabilities.fullScreenGranted -> AlarmActionRequired.ALLOW_FULL_SCREEN
            error != null -> AlarmActionRequired.FIX_SCHEDULING_ERROR
            armed == null || calculated == null -> AlarmActionRequired.ARM_OCCURRENCE
            !capabilities.exactAlarmGranted -> AlarmActionRequired.ALLOW_EXACT_ALARMS
            else -> AlarmActionRequired.NONE
        }
        val readiness = when {
            action == AlarmActionRequired.ENABLE_NOTIFICATIONS || action == AlarmActionRequired.ALLOW_FULL_SCREEN ||
                action == AlarmActionRequired.ARM_OCCURRENCE -> AlarmReadiness.NEEDS_ATTENTION
            action == AlarmActionRequired.FIX_SCHEDULING_ERROR -> AlarmReadiness.SCHEDULING_ERROR
            !capabilities.exactAlarmGranted || armed?.scheduleMode == AlarmScheduleMode.APPROXIMATE -> AlarmReadiness.DEGRADED
            else -> AlarmReadiness.READY
        }
        return AlarmStatus(
            userEnabled = true,
            capabilities = capabilities,
            readiness = readiness,
            calculatedNext = calculated,
            armedOccurrence = armed,
            scheduleZoneId = armed?.scheduleZoneId ?: location.timeZoneId,
            lastSchedulingSuccess = lastSuccess,
            lastSchedulingError = error?.lastError,
            lastFiredOccurrence = lastFired,
            activeRinging = ringing,
            actionRequired = action,
        )
    }
}
