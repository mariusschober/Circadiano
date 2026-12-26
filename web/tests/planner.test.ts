import { describe, expect, it } from 'vitest';
import { Duration, Instant, LocalDate, LocalTime } from '../src/core/joda';
import { LocationSource, type LocationSnapshot } from '../src/core/models';
import { CircadianPlanner, SleepScheduleMode } from '../src/core/planner';
import { SolarCalculator } from '../src/core/solar';

const location: LocationSnapshot = {
  latitude: 28.367,
  longitude: -16.722,
  timeZoneId: 'Atlantic/Canary',
  source: LocationSource.SAVED_PLACE,
  displayName: 'Icod',
  capturedAt: Instant.EPOCH,
};
const solar = new SolarCalculator().calculate(LocalDate.of(2026, 7, 18), location);
const planner = new CircadianPlanner();

describe('CircadianPlanner', () => {
  it('18 to 6 protocol projects a six hour eating band', () => {
    const windows = planner.plan(solar, { fastingHours: 18, eatingHours: 6 });
    expect(Duration.between(windows.eating.start, windows.eating.end).toHours()).toBe(6);
    expect(windows.fastingHours).toBe(18);
  });

  it('spectral model maintains UVA UVB D-effective ordering', () => {
    const result = planner.spectralWindows(solar, location);
    const uva = result.uva!;
    const uvb = result.uvb!;
    const dEffective = result.dEffective!;
    expect(uva.start.compareTo(uvb.start)).toBeLessThan(0);
    expect(uvb.start.compareTo(dEffective.start)).toBeLessThan(0);
    expect(dEffective.end.compareTo(uvb.end)).toBeLessThan(0);
    expect(uvb.end.compareTo(uva.end)).toBeLessThan(0);
  });

  it('first meal defaults to two hours after sunrise', () => {
    const windows = planner.plan(solar, { fastingHours: 18, eatingHours: 6 });
    const sunrise = solar.sunrise ?? solar.solarNoon;
    expect(Duration.between(sunrise, windows.eating.start).toMinutes()).toBe(120);
  });

  it('zero offset anchors first meal exactly at sunrise', () => {
    const windows = planner.plan(
      solar,
      { fastingHours: 18, eatingHours: 6 },
      null,
      7.5,
      SleepScheduleMode.WAKE_AT_SUNRISE,
      0,
      22 * 60,
      0,
    );
    expect(windows.eating.start.equals(solar.sunrise ?? solar.solarNoon)).toBe(true);
  });

  it('logged first meal overrides the projected offset', () => {
    const logged = (solar.sunrise ?? solar.solarNoon).plusMinutes(45);
    const windows = planner.plan(solar, { fastingHours: 18, eatingHours: 6 }, logged);
    expect(windows.eating.start.equals(logged)).toBe(true);
    expect(Duration.between(windows.eating.start, windows.eating.end).toHours()).toBe(6);
  });

  it('dawn wake lands before sunrise wake', () => {
    const sunriseWake = planner.plan(solar, undefined, null, 7.5, SleepScheduleMode.WAKE_AT_SUNRISE).sleep.end;
    const dawnWake = planner.plan(solar, undefined, null, 7.5, SleepScheduleMode.WAKE_AT_DAWN).sleep.end;
    expect(dawnWake.isBefore(sunriseWake)).toBe(true);
  });

  it('fixed bedtime keeps the requested clock time', () => {
    const windows = planner.plan(
      solar,
      undefined,
      null,
      7.5,
      SleepScheduleMode.FIXED_BEDTIME,
      0,
      22 * 60,
    );
    expect(windows.sleep.start.toLocalTime().equals(LocalTime.of(22, 0))).toBe(true);
  });
});
