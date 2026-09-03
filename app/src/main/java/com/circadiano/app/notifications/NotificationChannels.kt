package com.circadiano.app.notifications

import android.app.NotificationChannel
import android.app.NotificationManager
import android.content.Context
import android.media.AudioAttributes
import android.media.RingtoneManager
import com.circadiano.app.R

object NotificationChannels {
    const val EVENTS = "circadian_events_sound_vibrate"
    const val RINGING = "circadian_ringing_service_v1"

    fun eventChannelFor(sound: Boolean, vibrate: Boolean): String = buildString {
        append("circadian_events")
        append(if (sound) "_sound" else "_silent")
        append(if (vibrate) "_vibrate" else "_still")
    }

    fun alarmFallbackChannelFor(sound: Boolean, vibrate: Boolean): String = buildString {
        append("circadian_alarm_fallback_v1")
        append(if (sound) "_sound" else "_silent")
        append(if (vibrate) "_vibrate" else "_still")
    }

    fun create(context: Context) {
        val manager = context.getSystemService(NotificationManager::class.java)
        val channels = buildList {
            add(
                NotificationChannel(
                    RINGING,
                    context.getString(R.string.notification_channel_ringing),
                    NotificationManager.IMPORTANCE_HIGH,
                ).apply {
                    description = context.getString(R.string.notification_channel_ringing_description)
                    setSound(null, null)
                    enableVibration(false)
                    lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                },
            )
            listOf(false, true).forEach { sound ->
                listOf(false, true).forEach { vibrate ->
                    add(
                        NotificationChannel(
                            eventChannelFor(sound, vibrate),
                            context.getString(R.string.notification_channel_events),
                            NotificationManager.IMPORTANCE_DEFAULT,
                        ).apply {
                            description = context.getString(R.string.notification_channel_events_description)
                            enableVibration(vibrate)
                            if (sound) {
                                setSound(
                                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).build(),
                                )
                            } else {
                                setSound(null, null)
                            }
                            lockscreenVisibility = android.app.Notification.VISIBILITY_PUBLIC
                        },
                    )
                    add(
                        NotificationChannel(
                            alarmFallbackChannelFor(sound, vibrate),
                            context.getString(R.string.notification_channel_alarm_fallback),
                            NotificationManager.IMPORTANCE_HIGH,
                        ).apply {
                            description = context.getString(R.string.notification_channel_alarm_fallback_description)
                            enableVibration(vibrate)
                            if (sound) {
                                setSound(
                                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM),
                                    AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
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
        manager.createNotificationChannels(channels)
    }
}
