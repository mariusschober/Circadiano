package com.circadiano.app.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.circadiano.app.MainActivity
import com.circadiano.app.R
import com.circadiano.app.notifications.NotificationChannels
import com.circadiano.core.model.DeliveryType

class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val id = intent.getStringExtra(EXTRA_ID) ?: "circadiano"
        val label = intent.getStringExtra(EXTRA_LABEL) ?: "Circadian event"
        val delivery = intent.getStringExtra(EXTRA_DELIVERY)?.let { runCatching { DeliveryType.valueOf(it) }.getOrNull() }
            ?: DeliveryType.NOTIFICATION
        val sound = intent.getBooleanExtra(EXTRA_SOUND, true)
        val vibrate = intent.getBooleanExtra(EXTRA_VIBRATE, true)
        val soundUri = intent.getStringExtra(EXTRA_SOUND_URI)

        // Cancel this exact alarm so it cannot re-fire while the UI is up.
        ReminderScheduler(context).cancel(id)

        NotificationChannels.create(context)
        val alarmIntent = Intent(context, AlarmActivity::class.java).apply {
            putExtra(EXTRA_ID, id)
            putExtra(EXTRA_LABEL, label)
            putExtra(EXTRA_SOUND, sound)
            putExtra(EXTRA_VIBRATE, vibrate)
            putExtra(EXTRA_SOUND_URI, soundUri)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val contentIntent = PendingIntent.getActivity(
            context,
            id.hashCode() xor 0x1234,
            if (delivery == DeliveryType.ALARM) alarmIntent else Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val channel = NotificationChannels.channelFor(delivery == DeliveryType.ALARM, sound, vibrate)
        val builder = Notification.Builder(context, channel)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(label)
            .setContentText("Circadiano • local solar timing")
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(if (delivery == DeliveryType.ALARM) Notification.CATEGORY_ALARM else Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
        if (delivery == DeliveryType.ALARM) {
            builder.setFullScreenIntent(contentIntent, true)
                .setOngoing(false)
            // Launch activity directly; do not reschedule here (that caused the re-fire loop).
            runCatching { context.startActivity(alarmIntent) }
        }
        context.getSystemService(NotificationManager::class.java).notify(id.hashCode(), builder.build())
    }

    companion object {
        const val EXTRA_ID = "reminder_id"
        const val EXTRA_LABEL = "reminder_label"
        const val EXTRA_DELIVERY = "reminder_delivery"
        const val EXTRA_SOUND = "reminder_sound"
        const val EXTRA_VIBRATE = "reminder_vibrate"
        const val EXTRA_SOUND_URI = "reminder_sound_uri"
    }
}
