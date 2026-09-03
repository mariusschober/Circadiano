package com.circadiano.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != AndroidAlarmScheduleGateway.ACTION_DELIVER_OCCURRENCE) return
        val occurrenceId = intent.getStringExtra(EXTRA_OCCURRENCE_ID) ?: return
        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                AlarmOperationLock.run {
                    AlarmCoordinator.create(context.applicationContext).receive(occurrenceId)
                }
            } catch (error: Exception) {
                Log.e(TAG, "Occurrence receive failed for $occurrenceId", error)
            } finally {
                pendingResult.finish()
            }
        }
    }

    companion object {
        const val EXTRA_OCCURRENCE_ID = "occurrence_id"
        private const val TAG = "AlarmReceiver"
    }
}
