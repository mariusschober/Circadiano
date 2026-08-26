package com.circadiano.app.alarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class RescheduleReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            runCatching { ReminderRescheduler.rescheduleAll(context.applicationContext) }
            // Restore widgets from cached snapshot immediately after reboot/package replace — avoid
            // staying on widget_loading until the 30m updatePeriod fires
            runCatching { com.circadiano.app.widget.PrimaryDayWidgetReceiver.renderAll(context.applicationContext) }
            pending.finish()
        }
    }
}

