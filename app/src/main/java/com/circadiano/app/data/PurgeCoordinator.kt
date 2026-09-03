package com.circadiano.app.data

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import androidx.glance.appwidget.updateAll
import androidx.work.WorkManager
import com.circadiano.app.CircadianoApplication
import com.circadiano.app.alarm.AndroidAlarmScheduleGateway
import com.circadiano.app.alarm.AlarmOperationLock
import com.circadiano.app.alarm.LegacyAlarmCleanup
import com.circadiano.app.alarm.ReminderScheduler
import com.circadiano.app.alarm.RingingService
import com.circadiano.app.widget.AndroidWidgetInventory
import com.circadiano.app.widget.CircadianoWidgetType
import com.circadiano.app.widget.CircadianoWidgetUpdater
import com.circadiano.app.widget.CoastWidget
import com.circadiano.app.widget.NextActionWidget
import com.circadiano.app.widget.PrimaryDayWidgetReceiver
import com.circadiano.app.widget.RhythmWidget
import com.circadiano.app.widget.SignalWidget
import com.circadiano.app.widget.UvIndexWidget
import com.circadiano.app.widget.WidgetRefreshLock
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext

data class PurgePostcondition(
    val occurrenceCount: Int,
    val signalCount: Int,
    val cacheCount: Int,
    val remindersEmpty: Boolean,
    val locationCleared: Boolean,
    val protocolDisabled: Boolean,
    val wakeAlarmDisabled: Boolean,
    val widgetDirectoryAbsent: Boolean,
    val widgetPreferencesEmpty: Boolean,
    val cacheDirectoryEmpty: Boolean,
    val exportStagingAbsent: Boolean,
) {
    val satisfied: Boolean get() = occurrenceCount == 0 && signalCount == 0 && cacheCount == 0 &&
        remindersEmpty && locationCleared && protocolDisabled && wakeAlarmDisabled && widgetDirectoryAbsent &&
        widgetPreferencesEmpty && cacheDirectoryEmpty && exportStagingAbsent
}

/** Owns the complete, awaited Delete Personal Data transaction and its inspectable postcondition. */
class PurgeCoordinator(private val context: Context) {
    private val app = context.applicationContext as CircadianoApplication

    suspend fun purge(): PurgePostcondition = withContext(Dispatchers.IO) {
        AlarmOperationLock.run {
            WidgetRefreshLock.run {
                context.stopService(Intent(context, RingingService::class.java))
                val gateway = AndroidAlarmScheduleGateway(context)
                val preferencesBeforePurge = app.container.preferences.preferences.first()
                LegacyAlarmCleanup.cancelKnown(
                    context,
                    preferencesBeforePurge.reminders.map { it.id } + ReminderScheduler.WAKE_ALARM_ID,
                )
                app.container.occurrences.all().forEach(gateway::cancel)
                app.container.occurrences.deleteAll()
                context.getSystemService(NotificationManager::class.java).cancelAll()

                val workManager = WorkManager.getInstance(context)
                workManager.cancelUniqueWork(BackgroundWidgetWork.WORK_NAME).result.get()
                workManager.cancelUniqueWork(BackgroundWidgetWork.NETWORK_WORK_NAME).result.get()
                workManager.cancelAllWork().result.get()

                app.container.signals.deleteAll()
                app.container.caches.deleteAll()
                app.container.preferences.clearPersonalPreferences()
                CircadianoWidgetUpdater.clear(context)
                context.getSharedPreferences("circadiano_widget_refresh", Context.MODE_PRIVATE).edit().clear().commit()
                clearDerivedFiles()
                repaintEmptyWidgets()
                context.stopService(Intent(context, RingingService::class.java))

                postcondition()
            }
        }
    }

    suspend fun postcondition(): PurgePostcondition {
        val preferences = app.container.preferences.preferences.first()
        val widgetDirectory = java.io.File(context.filesDir, "widgets")
        val widgetPreferencesEmpty = listOf("circadiano_widget_persist", "circadiano_widget_refresh")
            .all { context.getSharedPreferences(it, Context.MODE_PRIVATE).all.isEmpty() }
        val stagingDirectories = listOf(
            java.io.File(context.filesDir, "export-staging"),
            java.io.File(context.noBackupFilesDir, "export-staging"),
        )
        return PurgePostcondition(
            occurrenceCount = app.container.occurrences.all().size,
            signalCount = app.container.signals.count(),
            cacheCount = app.container.caches.count(),
            remindersEmpty = preferences.reminders.isEmpty(),
            locationCleared = preferences.savedLocation == null,
            protocolDisabled = !preferences.protocolOptIn,
            wakeAlarmDisabled = !preferences.wakeAlarmEnabled,
            widgetDirectoryAbsent = !widgetDirectory.exists() || widgetDirectory.listFiles().isNullOrEmpty(),
            widgetPreferencesEmpty = widgetPreferencesEmpty,
            cacheDirectoryEmpty = context.cacheDir.listFiles().isNullOrEmpty(),
            exportStagingAbsent = stagingDirectories.none(java.io.File::exists),
        )
    }

    private fun clearDerivedFiles() {
        context.cacheDir.listFiles()?.forEach(java.io.File::deleteRecursively)
        java.io.File(context.filesDir, "export-staging").deleteRecursively()
        java.io.File(context.noBackupFilesDir, "export-staging").deleteRecursively()
    }

    private suspend fun repaintEmptyWidgets() {
        val installed = AndroidWidgetInventory(context).installed()
        if (installed.has(CircadianoWidgetType.NEXT)) NextActionWidget().updateAll(context)
        if (installed.has(CircadianoWidgetType.UV)) UvIndexWidget().updateAll(context)
        if (installed.has(CircadianoWidgetType.RHYTHM)) RhythmWidget().updateAll(context)
        if (installed.has(CircadianoWidgetType.COAST)) CoastWidget().updateAll(context)
        if (installed.has(CircadianoWidgetType.SIGNAL)) SignalWidget().updateAll(context)
        if (installed.has(CircadianoWidgetType.PRIMARY)) PrimaryDayWidgetReceiver.renderAll(context)
    }
}
