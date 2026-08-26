package com.circadiano.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import com.circadiano.app.R

object NotificationChannels {
    const val EVENTS = "circadian_events_sound_vibrate"
    const val ALARMS = "circadian_alarms_sound_vibrate"

    fun channelFor(alarm: Boolean, sound: Boolean, vibrate: Boolean): String = buildString {
        append(if (alarm) "circadian_alarms" else "circadian_events")
        append(if (sound) "_sound" else "_silent")
        append(if (vibrate) "_vibrate" else "_still")
    }

    fun create(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channels = buildList {
            listOf(false, true).forEach { alarm ->
                listOf(false, true).forEach { sound ->
                    listOf(false, true).forEach { vibrate ->
                        add(
                            NotificationChannel(
                                channelFor(alarm, sound, vibrate),
                                if (alarm) context.getString(R.string.notification_channel_alarms) else context.getString(R.string.notification_channel_events),
                                if (alarm) NotificationManager.IMPORTANCE_HIGH else NotificationManager.IMPORTANCE_DEFAULT,
                            ).apply {
                                description = if (alarm) "User-created circadian alarms" else "Solar and circadian timing reminders"
                                enableVibration(vibrate)
                                if (sound) {
                                    setSound(
                                        RingtoneManager.getDefaultUri(if (alarm) RingtoneManager.TYPE_ALARM else RingtoneManager.TYPE_NOTIFICATION),
                                        AudioAttributes.Builder().setUsage(if (alarm) AudioAttributes.USAGE_ALARM else AudioAttributes.USAGE_NOTIFICATION).build(),
                                    )
                                } else {
                                    setSound(null, null)
                                }
                                lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                            },
                        )
                    }
                }
            }
        }
        manager.createNotificationChannels(channels)
    }
}
