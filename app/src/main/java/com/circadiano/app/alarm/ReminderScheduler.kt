package com.circadiano.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.circadiano.app.MainActivity
import com.circadiano.app.data.PreferencesRepository
import com.circadiano.core.location.TimezoneFallback
import com.circadiano.core.model.DeliveryType
import com.circadiano.core.model.RelativeReminder
import com.circadiano.core.model.ReminderAnchor
import com.circadiano.core.reminder.ReminderTimeResolver
import com.circadiano.core.rhythm.CircadianPlanner
import com.circadiano.core.rhythm.FastingProtocol
import com.circadiano.core.solar.SolarCalculator
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlinx.coroutines.flow.first

class ReminderScheduler(private val context: Context) {
    private val alarmManager = context.getSystemService(AlarmManager::class.java)

    fun schedule(reminder: RelativeReminder, at: Instant) {
        cancel(reminder.id)
        if (!reminder.enabled) return
        // Never arm an alarm that would fire immediately (causes dismiss loops).
        val earliest = Instant.now().plusSeconds(45)
        val fireAt = if (at.isBefore(earliest)) earliest else at
        val operation = pendingBroadcast(reminder.id, create = true, reminder = reminder) ?: return
        if (reminder.deliveryType == DeliveryType.ALARM && canScheduleExact()) {
            val show = PendingIntent.getActivity(
                context,
                reminder.id.hashCode() xor 0x55AA,
                Intent(context, MainActivity::class.java),
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            alarmManager.setAlarmClock(AlarmManager.AlarmClockInfo(fireAt.toEpochMilli(), show), operation)
        } else {
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, fireAt.toEpochMilli(), operation)
        }
    }

    fun scheduleSnooze(id: String, label: String, sound: Boolean, vibrate: Boolean, soundUri: String? = null, minutes: Long = 10) {
        // Cancel the original so it cannot re-fire while snoozing.
        cancel(id)
        schedule(
            RelativeReminder(
                id = "snooze-$id",
                label = label,
                anchor = ReminderAnchor.CUSTOM_TIME,
                offsetMinutes = 0,
                deliveryType = DeliveryType.ALARM,
                enabled = true,
                sound = sound,
                vibrate = vibrate,
                soundUri = soundUri,
            ),
            Instant.now().plusSeconds(minutes * 60),
        )
    }

    fun cancel(id: String) {
        val operation = pendingBroadcast(id, create = false, reminder = null)
        if (operation != null) {
            alarmManager.cancel(operation)
            operation.cancel()
        }
    }

    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()

    private fun pendingBroadcast(id: String, create: Boolean, reminder: RelativeReminder?): PendingIntent? {
        val flags = if (create) {
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        } else {
            PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE
        }
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = ACTION_REMINDER
            putExtra(AlarmReceiver.EXTRA_ID, id)
            if (reminder != null) {
                putExtra(AlarmReceiver.EXTRA_LABEL, reminder.label)
                putExtra(AlarmReceiver.EXTRA_DELIVERY, reminder.deliveryType.name)
                putExtra(AlarmReceiver.EXTRA_SOUND, reminder.sound)
                putExtra(AlarmReceiver.EXTRA_VIBRATE, reminder.vibrate)
                putExtra(AlarmReceiver.EXTRA_SOUND_URI, reminder.soundUri)
            }
        }
        return PendingIntent.getBroadcast(context, id.hashCode(), intent, flags)
    }

    companion object {
        const val ACTION_REMINDER = "com.circadiano.app.action.REMINDER"
        const val WAKE_ALARM_ID = "wake-sunrise"
    }
}

object ReminderRescheduler {
    suspend fun rescheduleAll(context: Context, afterDismissId: String? = null) {
        val prefsRepo = PreferencesRepository(context)
        val preferences = prefsRepo.preferences.first()
        val location = preferences.savedLocation ?: TimezoneFallback.current()
        val zone = ZoneId.of(location.timeZoneId)
        val now = ZonedDateTime.now(zone)
        val calculator = SolarCalculator()
        val planner = CircadianPlanner(calculator)
        val protocol = runCatching { FastingProtocol(preferences.fastingHours, preferences.eatingHours) }.getOrDefault(FastingProtocol(18, 6))
        val scheduler = ReminderScheduler(context)
        preferences.reminders.forEach { reminder ->
            if (!reminder.enabled) {
                scheduler.cancel(reminder.id)
                return@forEach
            }
            var date = now.toLocalDate()
            var solar = calculator.calculate(date, location, now.toInstant())
            var spectral = planner.spectralWindows(solar, location)
            var windows = planWindows(planner, solar, protocol, preferences)
            var anchor = ReminderTimeResolver.resolve(reminder, now, solar, spectral, windows)
            var fire = anchor?.plusMinutes(reminder.offsetMinutes.toLong())
            if (fire == null || !fire.isAfter(now.plusSeconds(45))) {
                date = date.plusDays(1)
                solar = calculator.calculate(date, location, now.toInstant())
                spectral = planner.spectralWindows(solar, location)
                windows = planWindows(planner, solar, protocol, preferences)
                anchor = ReminderTimeResolver.resolve(reminder, now.plusDays(1), solar, spectral, windows)
                fire = anchor?.plusMinutes(reminder.offsetMinutes.toLong())
            }
            fire?.let { scheduler.schedule(reminder, it.toInstant()) }
        }
        scheduleWakeAlarm(prefsRepo, preferences, location, now, calculator, planner, protocol, scheduler, afterDismissId)
    }

    private fun planWindows(
        planner: CircadianPlanner,
        solar: com.circadiano.core.model.SolarSnapshot,
        protocol: FastingProtocol,
        preferences: com.circadiano.app.data.AppPreferences,
    ) = planner.plan(
        solar = solar,
        protocol = protocol,
        preferredSleepHours = preferences.preferredSleepHours,
        sleepScheduleMode = preferences.sleepScheduleMode,
        sleepWakeOffsetMinutes = preferences.sleepWakeOffsetMinutes,
        fixedBedMinuteOfDay = preferences.fixedBedMinuteOfDay,
        firstMealOffsetMinutesAfterSunrise = preferences.firstMealOffsetMinutesAfterSunrise,
    )

    private suspend fun scheduleWakeAlarm(
        prefsRepo: PreferencesRepository,
        preferences: com.circadiano.app.data.AppPreferences,
        location: com.circadiano.core.model.LocationSnapshot,
        now: ZonedDateTime,
        calculator: SolarCalculator,
        planner: CircadianPlanner,
        protocol: FastingProtocol,
        scheduler: ReminderScheduler,
        afterDismissId: String?,
    ) {
        val wakeId = ReminderScheduler.WAKE_ALARM_ID
        if (!preferences.wakeAlarmEnabled) {
            scheduler.cancel(wakeId)
            return
        }
        // After dismiss of today's wake, force next calendar day.
        val forceNextDay = afterDismissId == wakeId ||
            preferences.lastWakeAlarmFireDate == now.toLocalDate().toString()

        var date = now.toLocalDate()
        if (forceNextDay) date = date.plusDays(1)
        var solar = calculator.calculate(date, location, now.toInstant())
        var windows = planWindows(planner, solar, protocol, preferences)
        var fire = windows.sleep.end
        if (!forceNextDay && !fire.isAfter(now.plusSeconds(45))) {
            date = date.plusDays(1)
            solar = calculator.calculate(date, location, now.toInstant())
            windows = planWindows(planner, solar, protocol, preferences)
            fire = windows.sleep.end
        }
        scheduler.schedule(
            RelativeReminder(
                id = wakeId,
                label = "Wake alarm",
                anchor = ReminderAnchor.SUNRISE,
                offsetMinutes = preferences.sleepWakeOffsetMinutes,
                deliveryType = DeliveryType.ALARM,
                enabled = true,
                sound = true,
                vibrate = true,
                soundUri = preferences.wakeAlarmSoundUri,
            ),
            fire.toInstant(),
        )
    }

    suspend fun markWakeFiredAndReschedule(context: Context) {
        val prefsRepo = PreferencesRepository(context)
        val zone = ZoneId.systemDefault()
        prefsRepo.setLastWakeAlarmFireDate(LocalDate.now(zone).toString())
        rescheduleAll(context, afterDismissId = ReminderScheduler.WAKE_ALARM_ID)
    }
}
