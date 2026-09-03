package com.circadiano.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmActionReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val occurrenceId = intent.getStringExtra(EXTRA_OCCURRENCE_ID) ?: return
        when (intent.action) {
            ACTION_DISMISS -> context.startForegroundService(RingingService.dismissIntent(context, occurrenceId))
            ACTION_SNOOZE -> context.startForegroundService(RingingService.snoozeIntent(context, occurrenceId))
        }
    }

    companion object {
        const val ACTION_DISMISS = "com.circadiano.app.action.DISMISS_OCCURRENCE"
        const val ACTION_SNOOZE = "com.circadiano.app.action.SNOOZE_OCCURRENCE"
        const val EXTRA_OCCURRENCE_ID = "occurrence_id"
    }
}
