package com.circadiano.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action !in RECOVERY_ACTIONS) return
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                try {
                    ReminderRescheduler.rescheduleAll(context.applicationContext)
                } catch (error: Exception) {
                    Log.e(TAG, "Alarm reconciliation failed for ${intent.action}", error)
                }
                try {
                    com.circadiano.app.widget.WidgetRefreshCoordinator(context.applicationContext)
                        .refresh(forceNetwork = false, allowNetwork = false)
                } catch (error: Exception) {
                    Log.w(TAG, "Widget reconciliation failed for ${intent.action}", error)
                }
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private val RECOVERY_ACTIONS = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIMEZONE_CHANGED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_DATE_CHANGED,
            ACTION_EXACT_ALARM_PERMISSION_CHANGED,
        )
        private const val ACTION_EXACT_ALARM_PERMISSION_CHANGED =
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"
        private const val TAG = "RescheduleReceiver"
    }
}
