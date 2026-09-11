// Port of core/.../reminder/ReminderTimeResolver.kt
import { LocalDate, LocalTime, ZonedDateTime } from './joda';
import {
  ReminderAnchor,
  type CircadianWindows,
  type RelativeReminder,
  type SolarSnapshot,
  type SpectralWindows,
} from './models';

/**
 * The next future wake time for the sleep schedule. Today's wake is used only
 * when it is at least 45 seconds in the future; otherwise (or with forceNextDay)
 * the next calendar day's wake is returned.
 */
export function nextWake(
  now: ZonedDateTime,
  planFor: (date: LocalDate) => CircadianWindows,
  forceNextDay = false,
): ZonedDateTime {
  let date = now.toLocalDate();
  if (forceNextDay) date = date.plusDays(1);
  let fire = planFor(date).sleep.end;
  if (!forceNextDay && !fire.isAfter(now.plusSeconds(45))) {
    date = date.plusDays(1);
    fire = planFor(date).sleep.end;
  }
  return fire;
}

export function resolveReminder(
  reminder: RelativeReminder,
  dateReference: ZonedDateTime,
  solar: SolarSnapshot,
  spectral: SpectralWindows,
  windows: CircadianWindows,
): ZonedDateTime | null {
  switch (reminder.anchor) {
    case ReminderAnchor.CIVIL_DAWN:
      return solar.civilDawn;
    case ReminderAnchor.SUNRISE:
      return solar.sunrise;
    case ReminderAnchor.UVA_START:
      return spectral.uva?.start ?? null;
    case ReminderAnchor.UVB_START:
      return spectral.uvb?.start ?? null;
    case ReminderAnchor.D_EFFECTIVE_START:
      return spectral.dEffective?.start ?? null;
    case ReminderAnchor.SOLAR_NOON:
      return solar.solarNoon;
    case ReminderAnchor.SUNSET:
      return solar.sunset;
    case ReminderAnchor.CIVIL_DUSK:
      return solar.civilDusk;
    case ReminderAnchor.EATING_START:
      return windows.eating.start;
    case ReminderAnchor.EATING_END:
      return windows.eating.end;
    case ReminderAnchor.FOCUS_AM_START:
      return windows.focusMorning.start;
    case ReminderAnchor.FOCUS_PM_START:
      return windows.focusAfternoon.start;
    case ReminderAnchor.WORKOUT_AM_START:
      return windows.workoutMorning.start;
    case ReminderAnchor.WORKOUT_PM_START:
      return windows.workoutAfternoon.start;
    case ReminderAnchor.WIND_DOWN_START:
      return windows.windDown.start;
    case ReminderAnchor.CUSTOM_TIME: {
      const minute = reminder.customMinuteOfDay;
      if (minute == null) return null;
      return dateReference
        .toLocalDate()
        .atTime(LocalTime.of(Math.trunc(minute / 60), minute % 60))
        .atZone(dateReference.zone());
    }
  }
}
