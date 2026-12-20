package com.circadiano.app.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.circadiano.app.CircadianoApplication
import com.circadiano.app.alarm.AlarmOccurrence
import com.circadiano.app.alarm.OccurrenceIdentity
import com.circadiano.app.alarm.OccurrenceKind
import com.circadiano.app.alarm.OccurrenceState
import com.circadiano.app.widget.WidgetStateStore
import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import com.circadiano.core.model.SignalType
import java.io.File
import java.time.Instant
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PurgeCoordinatorTest {
    @Test
    fun purge_meets_every_inspectable_postcondition_and_preserves_theme() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        org.junit.Assume.assumeTrue("Only run purge in isolated QA", context.packageName == "com.circadiano.app.public.qa")
        val app = context.applicationContext as CircadianoApplication
        PurgeCoordinator(context).purge()
        app.container.preferences.setProvider(ForecastProvider.OFFLINE)
        app.container.preferences.setTheme(ThemePreference.DARK)
        app.container.preferences.setProtocolOptIn(true)
        app.container.preferences.setWakeAlarm(true, "content://test/alarm")
        app.container.preferences.setLocation(
            LocationSnapshot(52.52, 13.405, "Europe/Berlin", LocationSource.SAVED_PLACE, displayName = "Private place", capturedAt = Instant.now()),
        )
        app.container.preferences.setReminders(
            listOf(RelativeReminder("private", "Private reminder", ReminderAnchor.SUNRISE, 0, deliveryType = DeliveryType.ALARM, enabled = true)),
        )
        app.container.signals.add(SignalType.MOOD, numericValue = 4.0)
        app.container.caches.put(ForecastCacheEntity("private-cache", "{}", Instant.now().toEpochMilli()))
        val occurrenceId = OccurrenceIdentity.parent("private", Instant.now().plusSeconds(600), "Europe/Berlin")
        app.container.occurrences.put(
            AlarmOccurrence(
                occurrenceId, "private", null, OccurrenceKind.PARENT, DeliveryType.ALARM, false,
                Instant.now().plusSeconds(600), "Europe/Berlin", OccurrenceIdentity.requestCode(occurrenceId),
                "Private reminder", true, true, null, OccurrenceState.PENDING, null, Instant.now(), Instant.now(), null,
            ),
        )
        val widgetDir = File(context.filesDir, "widgets").apply { mkdirs() }
        File(widgetDir, "private.png").writeBytes(byteArrayOf(1, 2, 3))
        context.getSharedPreferences("circadiano_widget_persist", Context.MODE_PRIVATE).edit().putString("private", "value").commit()
        context.getSharedPreferences("circadiano_widget_refresh", Context.MODE_PRIVATE).edit().putLong("private", 1L).commit()
        File(context.cacheDir, "private.tmp").writeText("private")
        File(context.noBackupFilesDir, "export-staging").apply { mkdirs() }
            .resolve("private.json").writeText("private")

        val result = PurgeCoordinator(context).purge()

        assertTrue(result.satisfied)
        assertEquals(ForecastProvider.OFFLINE, app.container.preferences.preferences.first().forecastProvider)
        assertEquals(ThemePreference.DARK, app.container.preferences.preferences.first().theme)
        assertEquals("Open Circadiano", WidgetStateStore.read(context).nextTitle)
        assertFalse(widgetDir.exists() && !widgetDir.listFiles().isNullOrEmpty())
        assertTrue(context.getSharedPreferences("circadiano_widget_persist", Context.MODE_PRIVATE).all.isEmpty())
        assertTrue(context.getSharedPreferences("circadiano_widget_refresh", Context.MODE_PRIVATE).all.isEmpty())
        assertTrue(context.cacheDir.listFiles().isNullOrEmpty())
        assertFalse(File(context.noBackupFilesDir, "export-staging").exists())
        listOf(
            BackgroundWidgetWork.WORK_NAME,
            BackgroundWidgetWork.NETWORK_WORK_NAME,
            SignalMaintenance.WORK_NAME,
        ).forEach { workName ->
            val work = WorkManager.getInstance(context).getWorkInfosForUniqueWork(workName).get()
            assertTrue(work.none { it.state !in setOf(WorkInfo.State.SUCCEEDED, WorkInfo.State.FAILED, WorkInfo.State.CANCELLED) })
        }
    }
}
