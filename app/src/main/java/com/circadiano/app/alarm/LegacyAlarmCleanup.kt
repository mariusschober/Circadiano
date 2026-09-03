package com.circadiano.app.alarm

import android.app.AlarmManager
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent

/**
 * Cancels operations created by the pre-ledger scheduler during an in-place source upgrade.
 * That scheduler used the raw definition ID (and repeatedly prefixed snooze IDs) as identity.
 */
object LegacyAlarmCleanup {
    private const val LEGACY_ACTION = "com.circadiano.app.action.REMINDER"
    private const val MAX_SNOOZE_DEPTH = 64

    fun cancelKnown(context: Context, definitionIds: Collection<String>) {
        val alarms = context.getSystemService(AlarmManager::class.java)
        val notifications = context.getSystemService(NotificationManager::class.java)
        definitionIds.flatMap(::legacyOccurrenceIds).distinct().forEach { id ->
            val operation = PendingIntent.getBroadcast(
                context,
                id.hashCode(),
                Intent(context, AlarmReceiver::class.java).apply { action = LEGACY_ACTION },
                PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
            )
            if (operation != null) {
                alarms.cancel(operation)
                operation.cancel()
            }
            notifications.cancel(id.hashCode())
        }
    }

    internal fun legacyOccurrenceIds(definitionId: String): List<String> = buildList {
        var id = definitionId
        add(id)
        repeat(MAX_SNOOZE_DEPTH) {
            id = "snooze-$id"
            add(id)
        }
    }
}
