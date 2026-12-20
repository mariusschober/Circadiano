package com.circadiano.app.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.circadiano.core.model.LocationSnapshot
import com.circadiano.core.model.LocationSource
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.rhythm.SleepScheduleMode
import java.time.Instant
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.first

private val Context.dataStore by preferencesDataStore(name = "circadiano_preferences")

enum class ThemePreference { SYSTEM, LIGHT, DARK }

data class AppPreferences(
    val forecastProvider: ForecastProvider = ForecastProvider.OPEN_METEO,
    val theme: ThemePreference = ThemePreference.SYSTEM,
    val fastingHours: Int = 18,
    val eatingHours: Int = 6,
    val recommendedActionsEnabled: Boolean = true,
    val protocolOptIn: Boolean = false,
    val fastingStartedAt: Instant? = null,
    val lastMorningCheckInDate: String? = null,
    val wakeAlarmEnabled: Boolean = false,
    val wakeAlarmSoundUri: String? = null,
    val alarmSnoozeMinutes: Int = 10,
    val preferredSleepHours: Double = 7.5,
    val sleepScheduleMode: SleepScheduleMode = SleepScheduleMode.WAKE_AT_SUNRISE,
    val sleepWakeOffsetMinutes: Int = 0,
    val fixedBedMinuteOfDay: Int = 22 * 60,
    val firstMealOffsetMinutesAfterSunrise: Int = 120,
    val lastWakeAlarmFireDate: String? = null,
    val savedLocation: LocationSnapshot? = null,
    val reminders: List<RelativeReminder> = emptyList(),
    val reminderStorageDiagnostic: String? = null,
)

class PreferencesRepository(private val context: Context) {
    private object Keys {
        val provider = stringPreferencesKey("forecast_provider")
        val theme = stringPreferencesKey("theme")
        val fastingHours = intPreferencesKey("fasting_hours")
        val eatingHours = intPreferencesKey("eating_hours")
        val actions = booleanPreferencesKey("actions_enabled")
        val protocol = booleanPreferencesKey("protocol_opt_in")
        val fastingStarted = longPreferencesKey("fasting_started")
        val morningCheckInDate = stringPreferencesKey("morning_check_in_date")
        val wakeAlarmEnabled = booleanPreferencesKey("wake_alarm_enabled")
        val wakeAlarmSound = stringPreferencesKey("wake_alarm_sound")
        val alarmSnoozeMinutes = intPreferencesKey("alarm_snooze_minutes")
        val preferredSleepHours = doublePreferencesKey("preferred_sleep_hours")
        val sleepScheduleMode = stringPreferencesKey("sleep_schedule_mode")
        val sleepWakeOffset = intPreferencesKey("sleep_wake_offset")
        val fixedBedMinute = intPreferencesKey("fixed_bed_minute")
        val firstMealOffset = intPreferencesKey("first_meal_offset_sunrise")
        val lastWakeFireDate = stringPreferencesKey("last_wake_alarm_fire_date")
        val latitude = doublePreferencesKey("latitude")
        val longitude = doublePreferencesKey("longitude")
        val timeZone = stringPreferencesKey("time_zone")
        val locationName = stringPreferencesKey("location_name")
        val locationSource = stringPreferencesKey("location_source")
        val locationCaptured = longPreferencesKey("location_captured")
        val accuracy = doublePreferencesKey("location_accuracy")
        val reminders = stringPreferencesKey("relative_reminders")
        val remindersJson = stringPreferencesKey("relative_reminders_json")
        val remindersCorrupt = stringPreferencesKey("relative_reminders_corrupt")
        val legacyAlarmCleanupDone = booleanPreferencesKey("legacy_alarm_cleanup_v2_done")
    }

    val preferences: Flow<AppPreferences> = context.dataStore.data.map { values ->
        val lat = values[Keys.latitude]
        val lon = values[Keys.longitude]
        val location = if (lat != null && lon != null) {
            LocationSnapshot(
                latitude = lat,
                longitude = lon,
                timeZoneId = values[Keys.timeZone] ?: java.time.ZoneId.systemDefault().id,
                source = values[Keys.locationSource]?.let { runCatching { LocationSource.valueOf(it) }.getOrNull() }
                    ?: LocationSource.TIMEZONE_ESTIMATE,
                accuracyMeters = values[Keys.accuracy]?.toFloat(),
                displayName = values[Keys.locationName] ?: "Estimated region",
                capturedAt = Instant.ofEpochMilli(values[Keys.locationCaptured] ?: 0L),
            )
        } else null
        AppPreferences(
            forecastProvider = ForecastProvider.restore(values[Keys.provider]),
            theme = values[Keys.theme]?.let { runCatching { ThemePreference.valueOf(it) }.getOrNull() } ?: ThemePreference.SYSTEM,
            fastingHours = values[Keys.fastingHours] ?: 18,
            eatingHours = values[Keys.eatingHours] ?: 6,
            recommendedActionsEnabled = values[Keys.actions] ?: true,
            protocolOptIn = values[Keys.protocol] ?: false,
            fastingStartedAt = values[Keys.fastingStarted]?.let(Instant::ofEpochMilli),
            lastMorningCheckInDate = values[Keys.morningCheckInDate],
            wakeAlarmEnabled = values[Keys.wakeAlarmEnabled] ?: false,
            wakeAlarmSoundUri = values[Keys.wakeAlarmSound],
            alarmSnoozeMinutes = (values[Keys.alarmSnoozeMinutes] ?: 10).coerceIn(1, 60),
            preferredSleepHours = values[Keys.preferredSleepHours] ?: 7.5,
            sleepScheduleMode = values[Keys.sleepScheduleMode]?.let {
                runCatching { SleepScheduleMode.valueOf(it) }.getOrNull()
            } ?: SleepScheduleMode.WAKE_AT_SUNRISE,
            sleepWakeOffsetMinutes = values[Keys.sleepWakeOffset] ?: 0,
            fixedBedMinuteOfDay = values[Keys.fixedBedMinute] ?: (22 * 60),
            firstMealOffsetMinutesAfterSunrise = values[Keys.firstMealOffset] ?: 120,
            lastWakeAlarmFireDate = values[Keys.lastWakeFireDate],
            savedLocation = location,
            reminders = values[Keys.remindersJson]?.let(ReminderCodec::decode)?.reminders
                ?: ReminderCodec.decodeLegacy(values[Keys.reminders]).reminders,
            reminderStorageDiagnostic = values[Keys.remindersCorrupt],
        )
    }

    suspend fun setProvider(provider: ForecastProvider) = context.dataStore.edit { it[Keys.provider] = provider.name }

    suspend fun setTheme(theme: ThemePreference) = context.dataStore.edit { it[Keys.theme] = theme.name }

    suspend fun setFastingProtocol(fastingHours: Int, eatingHours: Int) = context.dataStore.edit {
        it[Keys.fastingHours] = fastingHours
        it[Keys.eatingHours] = eatingHours
    }

    suspend fun setActionsEnabled(enabled: Boolean) = context.dataStore.edit { it[Keys.actions] = enabled }
    suspend fun setProtocolOptIn(enabled: Boolean) = context.dataStore.edit { it[Keys.protocol] = enabled }
    suspend fun setFastingStartedAt(value: Instant?) = context.dataStore.edit { prefs ->
        if (value == null) prefs.remove(Keys.fastingStarted) else prefs[Keys.fastingStarted] = value.toEpochMilli()
    }

    suspend fun setMorningCheckInDate(isoDate: String) = context.dataStore.edit {
        it[Keys.morningCheckInDate] = isoDate
    }

    suspend fun setWakeAlarm(enabled: Boolean, soundUri: String?) = context.dataStore.edit {
        it[Keys.wakeAlarmEnabled] = enabled
        if (soundUri.isNullOrBlank()) it.remove(Keys.wakeAlarmSound) else it[Keys.wakeAlarmSound] = soundUri
    }

    suspend fun setAlarmSnoozeMinutes(minutes: Int) = context.dataStore.edit {
        it[Keys.alarmSnoozeMinutes] = minutes.coerceIn(1, 60)
    }

    suspend fun setPreferredSleepHours(hours: Double) = context.dataStore.edit {
        it[Keys.preferredSleepHours] = hours.coerceIn(5.0, 10.0)
    }

    suspend fun setSleepSchedule(
        mode: SleepScheduleMode,
        wakeOffsetMinutes: Int,
        fixedBedMinuteOfDay: Int,
        preferredSleepHours: Double,
    ) = context.dataStore.edit {
        it[Keys.sleepScheduleMode] = mode.name
        it[Keys.sleepWakeOffset] = wakeOffsetMinutes.coerceIn(-180, 180)
        it[Keys.fixedBedMinute] = fixedBedMinuteOfDay.coerceIn(0, 24 * 60 - 1)
        it[Keys.preferredSleepHours] = preferredSleepHours.coerceIn(5.0, 10.0)
    }

    suspend fun setFirstMealOffsetMinutesAfterSunrise(minutes: Int) = context.dataStore.edit {
        it[Keys.firstMealOffset] = minutes.coerceIn(0, 6 * 60)
    }

    suspend fun setLastWakeAlarmFireDate(isoDate: String) = context.dataStore.edit {
        it[Keys.lastWakeFireDate] = isoDate
    }

    suspend fun setProtocolOptInWithMealDefault(enabled: Boolean) = context.dataStore.edit {
        it[Keys.protocol] = enabled
        // Kruse-style: first meal at sunrise when enabling pack (user can still change offset).
        if (enabled && it[Keys.firstMealOffset] == null) {
            it[Keys.firstMealOffset] = 0
        }
    }

    suspend fun setLocation(value: LocationSnapshot) = context.dataStore.edit {
        it[Keys.latitude] = value.latitude
        it[Keys.longitude] = value.longitude
        it[Keys.timeZone] = value.timeZoneId
        it[Keys.locationName] = value.displayName
        it[Keys.locationSource] = value.source.name
        it[Keys.locationCaptured] = value.capturedAt.toEpochMilli()
        value.accuracyMeters?.let { accuracy -> it[Keys.accuracy] = accuracy.toDouble() }
    }

    suspend fun setReminders(values: List<RelativeReminder>) = updateReminders { values }

    // Read inside the transaction so rapid edits cannot overwrite an unrelated pending change.
    suspend fun updateReminders(transform: (List<RelativeReminder>) -> List<RelativeReminder>) = context.dataStore.edit {
        val current = it[Keys.remindersJson]?.let(ReminderCodec::decode)?.reminders
            ?: ReminderCodec.decodeLegacy(it[Keys.reminders]).reminders
        it[Keys.remindersJson] = ReminderCodec.encode(transform(current))
        it.remove(Keys.reminders)
        // Preserve any previously unreadable payload for diagnostics until the owner purges data.
    }

    suspend fun migrateReminderStorageIfNeeded() {
        val current = context.dataStore.data.first()
        val jsonPayload = current[Keys.remindersJson]
        if (jsonPayload != null) {
            val decoded = ReminderCodec.decode(jsonPayload)
            if (!decoded.isClean) context.dataStore.edit { values ->
                values[Keys.remindersCorrupt] = jsonPayload
            }
            return
        }
        val legacy = current[Keys.reminders] ?: return
        val decoded = ReminderCodec.decodeLegacy(legacy)
        context.dataStore.edit { values ->
            values[Keys.remindersJson] = ReminderCodec.encode(decoded.reminders)
            values.remove(Keys.reminders)
            if (!decoded.isClean) values[Keys.remindersCorrupt] = legacy
        }
    }

    suspend fun legacyAlarmCleanupDone(): Boolean =
        context.dataStore.data.first()[Keys.legacyAlarmCleanupDone] ?: false

    suspend fun markLegacyAlarmCleanupDone() = context.dataStore.edit {
        it[Keys.legacyAlarmCleanupDone] = true
    }

    suspend fun clearPersonalPreferences() = context.dataStore.edit { values ->
        val theme = values[Keys.theme]
        val provider = values[Keys.provider]
        values.clear()
        if (provider != null) values[Keys.provider] = provider
        if (theme != null) values[Keys.theme] = theme
    }

}
