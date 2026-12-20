package com.circadiano.app

import android.app.Application
import android.util.Log
import androidx.room.Room
import com.circadiano.app.alarm.AlarmOperationLock
import com.circadiano.app.alarm.LegacyAlarmCleanup
import com.circadiano.app.alarm.OccurrenceStore
import com.circadiano.app.alarm.ReminderRescheduler
import com.circadiano.app.alarm.ReminderScheduler
import com.circadiano.app.alarm.RoomOccurrenceStore
import com.circadiano.app.data.AppDatabase
import com.circadiano.app.data.MarineRepository
import com.circadiano.app.data.PlaceSearchRepository
import com.circadiano.app.data.PreferencesRepository
import com.circadiano.app.data.ProtocolRepository
import com.circadiano.app.data.SignalRepository
import com.circadiano.app.data.WeatherRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

class CircadianoApplication : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        val database = Room.databaseBuilder(this, AppDatabase::class.java, "circadiano.db")
            .addMigrations(*AppDatabase.MIGRATIONS.toTypedArray())
            .build()
        val http = com.circadiano.app.data.SafeForecastHttpClient(database.cacheDao())
        container = AppContainer(
            preferences = PreferencesRepository(this),
            signals = SignalRepository(database.signalDao()),
            weather = WeatherRepository(database.cacheDao(), http),
            marine = MarineRepository(database.cacheDao(), http),
            protocols = ProtocolRepository(this),
            places = PlaceSearchRepository(http),
            cities = com.circadiano.app.data.OfflineCities { assets.open("cities.tsv") },
            occurrences = RoomOccurrenceStore(database.alarmOccurrenceDao()),
            caches = database.cacheDao(),
        )
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                container.preferences.migrateReminderStorageIfNeeded()
                if (!container.preferences.legacyAlarmCleanupDone()) {
                    AlarmOperationLock.run {
                        val definitions = container.preferences.preferences.first().reminders.map { it.id } +
                            ReminderScheduler.WAKE_ALARM_ID
                        LegacyAlarmCleanup.cancelKnown(this@CircadianoApplication, definitions)
                        container.preferences.markLegacyAlarmCleanupDone()
                    }
                }
            } catch (error: Exception) {
                Log.e(TAG, "Reminder storage migration failed", error)
            }
            try {
                container.signals.prune()
                container.occurrences.prune()
                database.cacheDao().prune(java.time.Instant.now().minus(java.time.Duration.ofDays(7)).toEpochMilli())
            } catch (error: Exception) {
                Log.e(TAG, "Startup retention maintenance failed", error)
            }
            try {
                // A process recreated after a received/ringing state must recover without waiting
                // for an Activity or a future date-change broadcast.
                ReminderRescheduler.rescheduleAll(this@CircadianoApplication)
            } catch (error: Exception) {
                Log.e(TAG, "Startup alarm recovery failed", error)
            }
        }
        com.circadiano.app.data.SignalMaintenance.schedule(this)
    }

    private companion object {
        const val TAG = "CircadianoApplication"
    }

}

data class AppContainer(
    val preferences: PreferencesRepository,
    val signals: SignalRepository,
    val weather: WeatherRepository,
    val marine: MarineRepository,
    val protocols: ProtocolRepository,
    val places: PlaceSearchRepository,
    val cities: com.circadiano.app.data.OfflineCities,
    val occurrences: OccurrenceStore,
    val caches: com.circadiano.app.data.CacheDao,
)
