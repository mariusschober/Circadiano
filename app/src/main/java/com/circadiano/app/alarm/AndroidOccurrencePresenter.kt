package com.circadiano.app.alarm

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.circadiano.app.MainActivity
import com.circadiano.app.R
import com.circadiano.app.notifications.NotificationChannels

class AndroidOccurrencePresenter(private val context: Context) : OccurrencePresenter {
    private val notifications = context.getSystemService(NotificationManager::class.java)

    override suspend fun presentNotification(occurrence: AlarmOccurrence) {
        NotificationChannels.create(context)
        val content = PendingIntent.getActivity(
            context,
            OccurrenceIdentity.requestCode("notification:${occurrence.occurrenceId}"),
            Intent(context, MainActivity::class.java).apply {
                action = AndroidAlarmScheduleGateway.ACTION_SHOW_OCCURRENCE
                data = AndroidAlarmScheduleGateway.occurrenceUri(occurrence.occurrenceId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val notification = Notification.Builder(
            context,
            NotificationChannels.eventChannelFor(sound = occurrence.sound, vibrate = occurrence.vibrate),
        )
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(occurrence.label)
            .setContentText(context.getString(R.string.notification_local_solar_timing))
            .setContentIntent(content)
            .setAutoCancel(true)
            .setCategory(Notification.CATEGORY_REMINDER)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .build()
        notifications.notify(occurrence.requestCode, notification)
    }

    override suspend fun startRinging(occurrence: AlarmOccurrence): AlarmPresentation {
        NotificationChannels.create(context)
        return try {
            context.startForegroundService(RingingService.startIntent(context, occurrence.occurrenceId))
            AlarmPresentation.SERVICE_REQUESTED
        } catch (_: IllegalStateException) {
            presentAlarmFallback(occurrence)
            AlarmPresentation.FALLBACK_NOTIFICATION
        } catch (_: SecurityException) {
            presentAlarmFallback(occurrence)
            AlarmPresentation.FALLBACK_NOTIFICATION
        }
    }

    override suspend fun cancelPresentation(occurrence: AlarmOccurrence) {
        notifications.cancel(occurrence.requestCode)
        if (occurrence.deliveryType == com.circadiano.core.model.DeliveryType.ALARM &&
            occurrence.state in setOf(OccurrenceState.RECEIVED, OccurrenceState.RINGING)
        ) {
            try {
                context.startForegroundService(RingingService.syncIntent(context))
            } catch (_: IllegalStateException) {
                // No service can still be ringing if Android rejects this background start.
            } catch (_: SecurityException) {
                // The persisted terminal state and canceled notification remain authoritative.
            }
        }
    }

    /**
     * Android can reject a foreground-service start from an inexact background alarm. This
     * high-priority notification is deliberately on a separate alarm-sound channel and is only
     * posted after that synchronous rejection, so service audio and channel audio cannot overlap.
     */
    private fun presentAlarmFallback(occurrence: AlarmOccurrence) {
        val activity = PendingIntent.getActivity(
            context,
            OccurrenceIdentity.requestCode("fallback-activity:${occurrence.occurrenceId}"),
            AlarmActivity.intent(context, occurrence),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        val builder = Notification.Builder(
            context,
            NotificationChannels.alarmFallbackChannelFor(occurrence.sound, occurrence.vibrate),
        )
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle(occurrence.label)
            .setContentText(context.getString(R.string.alarm_fallback_notification))
            .setContentIntent(activity)
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setTimeoutAfter(RingingService.MAX_RING_DURATION.toMillis())
            .addAction(action(occurrence, AlarmActionReceiver.ACTION_SNOOZE, R.string.alarm_snooze))
            .addAction(action(occurrence, AlarmActionReceiver.ACTION_DISMISS, R.string.alarm_dismiss))
        if (AndroidAlarmScheduleGateway(context).capabilities().fullScreenGranted) {
            builder.setFullScreenIntent(activity, true)
        }
        notifications.notify(occurrence.requestCode, builder.build())
    }

    private fun action(occurrence: AlarmOccurrence, action: String, label: Int): Notification.Action {
        val intent = PendingIntent.getBroadcast(
            context,
            OccurrenceIdentity.requestCode("fallback-$action:${occurrence.occurrenceId}"),
            Intent(context, AlarmActionReceiver::class.java).apply {
                this.action = action
                data = AndroidAlarmScheduleGateway.occurrenceUri("$action-${occurrence.occurrenceId}")
                putExtra(AlarmActionReceiver.EXTRA_OCCURRENCE_ID, occurrence.occurrenceId)
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        return Notification.Action.Builder(null, context.getString(label), intent).build()
    }
}
