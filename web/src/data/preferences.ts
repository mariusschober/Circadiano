// Port of data/PreferencesRepository.kt — DataStore → localStorage.
// Key names mirror the Android DataStore keys.
import { Instant } from '../core/joda';
import {
  DeliveryType,
  LocationSource,
  ReminderAnchor,
  type LocationSnapshot,
  type RelativeReminder,
} from '../core/models';
import { SleepScheduleMode } from '../core/planner';

export enum ThemePreference {
  SYSTEM = 'SYSTEM',
  LIGHT = 'LIGHT',
  DARK = 'DARK',
}

export interface AppPreferences {
  theme: ThemePreference;
  fastingHours: number;
  eatingHours: number;
  recommendedActionsEnabled: boolean;
  protocolOptIn: boolean;
  fastingStartedAt: Instant | null;
  lastMorningCheckInDate: string | null;
  wakeAlarmEnabled: boolean;
  wakeAlarmSoundUri: string | null;
  preferredSleepHours: number;
  sleepScheduleMode: SleepScheduleMode;
  sleepWakeOffsetMinutes: number;
  fixedBedMinuteOfDay: number;
  firstMealOffsetMinutesAfterSunrise: number;
  lastWakeAlarmFireDate: string | null;
  savedLocation: LocationSnapshot | null;
  reminders: RelativeReminder[];
}

const DEFAULTS: AppPreferences = {
  theme: ThemePreference.SYSTEM,
  fastingHours: 18,
  eatingHours: 6,
  recommendedActionsEnabled: true,
  protocolOptIn: false,
  fastingStartedAt: null,
  lastMorningCheckInDate: null,
  wakeAlarmEnabled: false,
  wakeAlarmSoundUri: null,
  preferredSleepHours: 7.5,
  sleepScheduleMode: SleepScheduleMode.WAKE_AT_SUNRISE,
  sleepWakeOffsetMinutes: 0,
  fixedBedMinuteOfDay: 22 * 60,
  firstMealOffsetMinutesAfterSunrise: 120,
  lastWakeAlarmFireDate: null,
  savedLocation: null,
  reminders: [],
};

const PREFIX = 'circadiano_preferences.';

const store = {
  get(key: string): string | null {
    return localStorage.getItem(PREFIX + key);
  },
  set(key: string, value: string | number | boolean): void {
    localStorage.setItem(PREFIX + key, String(value));
  },
  remove(key: string): void {
    localStorage.removeItem(PREFIX + key);
  },
};

function str(key: string): string | null {
  return store.get(key);
}
function int(key: string): number | null {
  const v = store.get(key);
  if (v === null) return null;
  const n = parseInt(v, 10);
  return Number.isNaN(n) ? null : n;
}
function dbl(key: string): number | null {
  const v = store.get(key);
  if (v === null) return null;
  const n = parseFloat(v);
  return Number.isNaN(n) ? null : n;
}
function bool(key: string): boolean | null {
  const v = store.get(key);
  return v === null ? null : v === 'true';
}
function enumValue<T extends string>(key: string, values: Record<string, T>): T | null {
  const v = store.get(key);
  return v !== null && Object.values(values).includes(v as T) ? (v as T) : null;
}

function encodeReminders(values: RelativeReminder[]): string {
  return values
    .map((reminder) =>
      [
        reminder.id,
        reminder.label.replace(/\|/g, ' '),
        reminder.anchor,
        reminder.offsetMinutes,
        reminder.customMinuteOfDay ?? '',
        reminder.deliveryType,
        reminder.enabled,
        reminder.vibrate,
        reminder.sound,
        (reminder.soundUri ?? '').replace(/\|/g, '%7C'),
      ].join('|'),
    )
    .join('\n');
}

function decodeReminders(raw: string | null): RelativeReminder[] {
  return (raw ?? '')
    .split('\n')
    .map((line) => {
      const parts = line.split('|');
      if (parts.length < 9) return null;
      try {
        const customMinute = parts[4] === '' ? null : parseInt(parts[4], 10);
        return {
          id: parts[0],
          label: parts[1],
          anchor: parts[2] as ReminderAnchor,
          offsetMinutes: parseInt(parts[3], 10),
          customMinuteOfDay: Number.isNaN(customMinute) ? null : customMinute,
          deliveryType: parts[5] as DeliveryType,
          enabled: parts[6] === 'true',
          vibrate: parts[7] === 'true',
          sound: parts[8] === 'true',
          soundUri: parts[9] && parts[9].length > 0 ? parts[9].replace(/%7C/g, '|') : null,
        } as RelativeReminder;
      } catch {
        return null;
      }
    })
    .filter((r): r is RelativeReminder => r !== null);
}

export function loadPreferences(): AppPreferences {
  const lat = dbl('latitude');
  const lon = dbl('longitude');
  const location: LocationSnapshot | null =
    lat !== null && lon !== null
      ? {
          latitude: lat,
          longitude: lon,
          timeZoneId: str('time_zone') ?? Intl.DateTimeFormat().resolvedOptions().timeZone,
          source: enumValue('location_source', LocationSource) ?? LocationSource.TIMEZONE_ESTIMATE,
          accuracyMeters: dbl('location_accuracy') ?? undefined,
          displayName: str('location_name') ?? 'Estimated region',
          capturedAt: Instant.ofEpochMilli(int('location_captured') ?? 0),
        }
      : null;
  return {
    theme: enumValue('theme', ThemePreference) ?? DEFAULTS.theme,
    fastingHours: int('fasting_hours') ?? DEFAULTS.fastingHours,
    eatingHours: int('eating_hours') ?? DEFAULTS.eatingHours,
    recommendedActionsEnabled: bool('actions_enabled') ?? DEFAULTS.recommendedActionsEnabled,
    protocolOptIn: bool('protocol_opt_in') ?? DEFAULTS.protocolOptIn,
    fastingStartedAt: (() => {
      const v = int('fasting_started');
      return v === null ? null : Instant.ofEpochMilli(v);
    })(),
    lastMorningCheckInDate: str('morning_check_in_date'),
    wakeAlarmEnabled: bool('wake_alarm_enabled') ?? DEFAULTS.wakeAlarmEnabled,
    wakeAlarmSoundUri: str('wake_alarm_sound'),
    preferredSleepHours: dbl('preferred_sleep_hours') ?? DEFAULTS.preferredSleepHours,
    sleepScheduleMode: enumValue('sleep_schedule_mode', SleepScheduleMode) ?? DEFAULTS.sleepScheduleMode,
    sleepWakeOffsetMinutes: int('sleep_wake_offset') ?? DEFAULTS.sleepWakeOffsetMinutes,
    fixedBedMinuteOfDay: int('fixed_bed_minute') ?? DEFAULTS.fixedBedMinuteOfDay,
    firstMealOffsetMinutesAfterSunrise:
      int('first_meal_offset_sunrise') ?? DEFAULTS.firstMealOffsetMinutesAfterSunrise,
    lastWakeAlarmFireDate: str('last_wake_alarm_fire_date'),
    savedLocation: location,
    reminders: decodeReminders(str('relative_reminders')),
  };
}

export const prefs = {
  setTheme(theme: ThemePreference) {
    store.set('theme', theme);
  },
  setFastingProtocol(fastingHours: number, eatingHours: number) {
    store.set('fasting_hours', fastingHours);
    store.set('eating_hours', eatingHours);
  },
  setActionsEnabled(enabled: boolean) {
    store.set('actions_enabled', enabled);
  },
  setProtocolOptIn(enabled: boolean) {
    store.set('protocol_opt_in', enabled);
  },
  setFastingStartedAt(value: Instant | null) {
    if (value === null) store.remove('fasting_started');
    else store.set('fasting_started', value.toEpochMilli());
  },
  setMorningCheckInDate(isoDate: string) {
    store.set('morning_check_in_date', isoDate);
  },
  setWakeAlarm(enabled: boolean, soundUri: string | null) {
    store.set('wake_alarm_enabled', enabled);
    if (!soundUri) store.remove('wake_alarm_sound');
    else store.set('wake_alarm_sound', soundUri);
  },
  setPreferredSleepHours(hours: number) {
    store.set('preferred_sleep_hours', clamp(hours, 5.0, 10.0));
  },
  setSleepSchedule(
    mode: SleepScheduleMode,
    wakeOffsetMinutes: number,
    fixedBedMinuteOfDay: number,
    preferredSleepHours: number,
  ) {
    store.set('sleep_schedule_mode', mode);
    store.set('sleep_wake_offset', clamp(wakeOffsetMinutes, -180, 180));
    store.set('fixed_bed_minute', clamp(fixedBedMinuteOfDay, 0, 24 * 60 - 1));
    store.set('preferred_sleep_hours', clamp(preferredSleepHours, 5.0, 10.0));
  },
  setFirstMealOffsetMinutesAfterSunrise(minutes: number) {
    store.set('first_meal_offset_sunrise', clamp(minutes, 0, 6 * 60));
  },
  setLastWakeAlarmFireDate(isoDate: string) {
    store.set('last_wake_alarm_fire_date', isoDate);
  },
  setProtocolOptInWithMealDefault(enabled: boolean) {
    store.set('protocol_opt_in', enabled);
    if (enabled && store.get('first_meal_offset_sunrise') === null) {
      store.set('first_meal_offset_sunrise', 0);
    }
  },
  setLocation(value: LocationSnapshot) {
    store.set('latitude', value.latitude);
    store.set('longitude', value.longitude);
    store.set('time_zone', value.timeZoneId);
    store.set('location_name', value.displayName);
    store.set('location_source', value.source);
    store.set('location_captured', value.capturedAt.toEpochMilli());
    if (value.accuracyMeters !== undefined) store.set('location_accuracy', value.accuracyMeters);
  },
  setReminders(values: RelativeReminder[]) {
    store.set('relative_reminders', encodeReminders(values));
  },
  clearPersonalPreferences() {
    const theme = store.get('theme');
    const keys: string[] = [];
    for (let i = 0; i < localStorage.length; i++) {
      const k = localStorage.key(i);
      if (k && k.startsWith(PREFIX)) keys.push(k);
    }
    keys.forEach((k) => localStorage.removeItem(k));
    if (theme !== null) store.set('theme', theme);
  },
};

const clamp = (v: number, lo: number, hi: number) => Math.min(Math.max(v, lo), hi);
