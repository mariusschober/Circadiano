import { describe, expect, it } from 'vitest';
import { LocalDate, ZoneId, ZonedDateTime } from '../src/core/joda';
import type { CircadianWindows, SpectralWindows, TimeWindow } from '../src/core/models';
import { nextWindowEvent } from '../src/core/nextWindow';

const zone = ZoneId.of('UTC');
const at = (hour: number, minute = 0, second = 0): ZonedDateTime =>
  LocalDate.of(2026, 7, 18).atTime(hour, minute, second).atZone(zone);

function windows(
  eating: TimeWindow = { label: 'Eating', start: at(8), end: at(16) },
  focusMorning: TimeWindow = { label: 'Focus AM', start: at(9), end: at(11) },
  sleep: TimeWindow = { label: 'Sleep', start: at(23), end: at(7) },
): CircadianWindows {
  return {
    eating,
    focusMorning,
    focusAfternoon: { label: 'Focus PM', start: at(14), end: at(17) },
    workoutMorning: { label: 'Workout AM', start: at(9), end: at(10) },
    workoutAfternoon: { label: 'Workout PM', start: at(15), end: at(18) },
    windDown: { label: 'Wind-down', start: at(22), end: at(23) },
    sleep,
    fastingHours: 18,
    eatingHours: 6,
  };
}

const spectral = (): SpectralWindows => ({ uva: null, uvb: null, dEffective: null });

describe('NextWindowFinder', () => {
  it('prefers the soonest opening window', () => {
    const event = nextWindowEvent(at(7, 30), windows(), spectral());
    expect(event?.label).toBe('Eating');
    expect(event?.kind).toBe('opens');
    expect(event?.at.equals(at(8))).toBe(true);
  });

  it('falls back to the soonest closing window when everything is open', () => {
    const allOpen: CircadianWindows = {
      eating: { label: 'Eating', start: at(6), end: at(16) },
      focusMorning: { label: 'Focus AM', start: at(7), end: at(9) },
      focusAfternoon: { label: 'Focus PM', start: at(10), end: at(13) },
      workoutMorning: { label: 'Workout AM', start: at(7), end: at(8) },
      workoutAfternoon: { label: 'Workout PM', start: at(11), end: at(14) },
      windDown: { label: 'Wind-down', start: at(6), end: at(7) },
      sleep: { label: 'Sleep', start: at(6), end: at(14) },
      fastingHours: 18,
      eatingHours: 6,
    };
    const event = nextWindowEvent(at(12, 0), allOpen, spectral());
    expect(event?.label).toBe('Focus PM');
    expect(event?.kind).toBe('closes');
    expect(event?.at.equals(at(13))).toBe(true);
  });

  it('ignores windows that ended in the past', () => {
    const event = nextWindowEvent(
      at(20, 0),
      windows({ label: 'Eating', start: at(8), end: at(16) }, { label: 'Focus AM', start: at(9), end: at(11) }, {
        label: 'Sleep',
        start: at(23),
        end: at(7),
      }),
      spectral(),
    );
    expect(event?.label).toBe('Wind-down');
    expect(event?.kind).toBe('opens');
    expect(event?.at.equals(at(22))).toBe(true);
  });

  it('returns null when nothing relevant remains', () => {
    const late = windows(
      { label: 'Eating', start: at(0), end: at(6) },
      { label: 'Focus AM', start: at(9), end: at(11) },
      { label: 'Sleep', start: at(0), end: at(6) },
    );
    expect(nextWindowEvent(at(23, 59), late, spectral())).toBeNull();
  });

  it('next event flips exactly at the window boundary', () => {
    const before = nextWindowEvent(at(7, 59, 59), windows(), spectral());
    const after = nextWindowEvent(at(8, 0, 1), windows(), spectral());
    expect(before?.label).toBe('Eating');
    expect(before?.kind).toBe('opens');
    expect(after?.label).toBe('Focus AM');
    expect(after?.kind).toBe('opens');
  });
});
