package com.circadiano.app.alarm

import android.content.Context

/**
 * Compatibility facade for UI call sites. Planning, persistence and AlarmManager ownership live
 * in [AlarmCoordinator], so the UI cannot compute a different wake occurrence.
 */
class ReminderScheduler(private val context: Context) {
    suspend fun cancel(definitionId: String) = AlarmOperationLock.run {
        AlarmCoordinator.create(context).cancelDefinition(definitionId)
    }

    fun canScheduleExact(): Boolean = AndroidAlarmScheduleGateway(context).capabilities().exactAlarmGranted

    companion object {
        const val WAKE_ALARM_ID = "wake-sunrise"
    }
}

object ReminderRescheduler {
    suspend fun rescheduleAll(context: Context) = AlarmOperationLock.run {
        val coordinator = AlarmCoordinator.create(context)
        coordinator.recoverPresentations()
        coordinator.reconcileAll()
    }
}
