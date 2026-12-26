import { describe, expect, it } from 'vitest';
import { Instant, LocalDate, LocalTime, ZoneId } from '../src/core/joda';
import {
  DeliveryType,
  LocationSource,
  ReminderAnchor,
  type CircadianWindows,
  type LocationSnapshot,
  type RelativeReminder,
} from '../src/core/models';
import { CircadianPlanner, SleepScheduleMode } from '../src/core/planner';
import { nextWake, resolveReminder } from '../src/core/reminders';
import { SolarCalculator } from '../src/core/solar';

const zone = ZoneId.of('Atlantic/Canary');
const location: LocationSnapshot = {
  latitude: 28.367,
  longitude: -16.722,
  timeZoneId: 'Atlantic/Canary',
  source: LocationSource.SAVED_PLACE,
  displayName: 'Test',
  capturedAt: Instant.EPOCH,
};
const solar = new SolarCalculator().calculate(LocalDate.of(2026, 7, 18), location);
const planner = new CircadianPlanner();
const spectral = planner.spectralWindows(solar, location);
const windows = planner.plan(solar);
const reference = LocalDate.of(2026, 7, 18).atStartOfDay(zone);

const reminder = (anchor: ReminderAnchor): RelativeReminder => ({
  id: anchor,
  label: anchor,
  anchor,
  offsetMinutes: 0,
  customMinuteOfDay: null,
  deliveryType: DeliveryType.NOTIFICATION,
  enabled: true,
  vibrate: true,
  sound: true,
  soundUri: null,
});

describe('ReminderTimeResolver', () => {
  it("solar and rhythm anchors resolve to today's calculated times", () => {
    expect(resolveReminder(reminder(ReminderAnchor.SUNRISE), reference, solar, spectral, windows)?.equals(solar.sunrise!)).toBe(true);
    expect(
      resolveReminder(reminder(ReminderAnchor.FOCUS_PM_START), reference, solar, spectral, windows)?.equals(
        windows.focusAfternoon.start,
      ),
    ).toBe(true);
    expect(
      resolveReminder(reminder(ReminderAnchor.WORKOUT_AM_START), reference, solar, spectral, windows)?.equals(
        windows.workoutMorning.start,
      ),
    ).toBe(true);
    expect(
      resolveReminder(reminder(ReminderAnchor.WIND_DOWN_START), reference, solar, spectral, windows)?.equals(
        windows.windDown.start,
      ),
    ).toBe(true);
  });

  it('custom daily anchor uses the reference local date and zone', () => {
    const r = { ...reminder(ReminderAnchor.CUSTOM_TIME), customMinuteOfDay: 7 * 60 + 45 };
    expect(
      resolveReminder(r, reference, solar, spectral, windows)?.toLocalTime().equals(LocalTime.of(7, 45)),
    ).toBe(true);
  });

  const planForWakeAt =
    (hour: number) =>
    (date: LocalDate): CircadianWindows => {
      const end = date.atTime(hour, 0).atZone(zone);
      return { ...windows, sleep: { ...windows.sleep, start: end.minusHours(8), end } };
    };

  it("next wake uses today's wake when it is still in the future", () => {
    const now = LocalDate.of(2026, 7, 18).atTime(6, 0).atZone(zone);
    expect(nextWake(now, planForWakeAt(7)).equals(LocalDate.of(2026, 7, 18).atTime(7, 0).atZone(zone))).toBe(true);
  });

  it("next wake rolls to tomorrow once today has passed", () => {
    const now = LocalDate.of(2026, 7, 18).atTime(8, 0, 1).atZone(zone);
    expect(nextWake(now, planForWakeAt(7)).equals(LocalDate.of(2026, 7, 19).atTime(7, 0).atZone(zone))).toBe(true);
  });

  it('next wake honours the forty five second minimum future', () => {
    const now = LocalDate.of(2026, 7, 18).atTime(6, 59, 20).atZone(zone);
    expect(nextWake(now, planForWakeAt(7)).equals(LocalDate.of(2026, 7, 19).atTime(7, 0).atZone(zone))).toBe(true);
  });

  it("forced next day skips today's wake entirely", () => {
    const now = LocalDate.of(2026, 7, 18).atTime(5, 0).atZone(zone);
    expect(
      nextWake(now, planForWakeAt(7), true).equals(LocalDate.of(2026, 7, 19).atTime(7, 0).atZone(zone)),
    ).toBe(true);
  });
});

it('includes the prior plan when a fixed bedtime crosses midnight', () => {
  const now = LocalDate.of(2026, 7, 18).atTime(2, 0).atZone(zone);
  const plan = (date: LocalDate) => planner.plan(
    new SolarCalculator().calculate(date, location),
    undefined, null, 8, SleepScheduleMode.FIXED_BEDTIME, 0, 22 * 60,
  );
  expect(nextWake(now, plan).toString()).toBe(now.withHour(6).toString());
  expect(nextWake(now, plan, true).toString()).toBe(now.plusDays(1).withHour(6).toString());
});
