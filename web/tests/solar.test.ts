import { describe, expect, it } from 'vitest';
import { Duration, Instant, LocalDate, LocalTime, ZoneId } from '../src/core/joda';
import { LocationSource, PolarState, type LocationSnapshot } from '../src/core/models';
import { SolarCalculator } from '../src/core/solar';

const calculator = new SolarCalculator();

function location(lat: number, lon: number, zone: string): LocationSnapshot {
  return {
    latitude: lat,
    longitude: lon,
    timeZoneId: zone,
    source: LocationSource.SAVED_PLACE,
    displayName: 'Test',
    capturedAt: Instant.EPOCH,
  };
}

describe('SolarCalculator', () => {
  it('Canary summer solar events are ordered and plausible', () => {
    const loc = location(28.367, -16.722, 'Atlantic/Canary');
    const result = calculator.calculate(LocalDate.of(2026, 7, 18), loc, Instant.parse('2026-07-18T10:00:00Z'));
    expect(result.polarState).toBe(PolarState.NORMAL);
    const dawn = result.civilDawn!;
    const sunrise = result.sunrise!;
    const sunset = result.sunset!;
    const dusk = result.civilDusk!;
    expect(dawn.compareTo(sunrise)).toBeLessThan(0);
    expect(sunrise.compareTo(result.solarNoon)).toBeLessThan(0);
    expect(result.solarNoon.compareTo(sunset)).toBeLessThan(0);
    expect(sunset.compareTo(dusk)).toBeLessThan(0);
    expect(result.dayLength.toHours()).toBeGreaterThanOrEqual(13);
    expect(result.dayLength.toHours()).toBeLessThanOrEqual(14);
    const expected = LocalTime.of(7, 20).atDate(result.date).atZone(ZoneId.of('Atlantic/Canary'));
    expect(Duration.between(sunrise, expected).abs().toMinutes()).toBeLessThan(10);
  });

  it('Berlin winter and summer day lengths differ', () => {
    const loc = location(52.52, 13.405, 'Europe/Berlin');
    const winter = calculator.calculate(LocalDate.of(2026, 12, 21), loc);
    const summer = calculator.calculate(LocalDate.of(2026, 6, 21), loc);
    expect(summer.dayLength.compareTo(winter.dayLength)).toBeGreaterThan(0);
  });

  it('Tromso midsummer is polar day', () => {
    const result = calculator.calculate(LocalDate.of(2026, 6, 21), location(69.6492, 18.9553, 'Europe/Oslo'));
    expect(result.polarState).toBe(PolarState.POLAR_DAY);
  });

  it('Tromso midwinter is polar night', () => {
    const result = calculator.calculate(LocalDate.of(2026, 12, 21), location(69.6492, 18.9553, 'Europe/Oslo'));
    expect(result.polarState).toBe(PolarState.POLAR_NIGHT);
  });

  it('events remain on the requested local date across DST changes', () => {
    const berlin = location(52.52, 13.405, 'Europe/Berlin');
    for (const date of [LocalDate.of(2026, 3, 29), LocalDate.of(2026, 10, 25)]) {
      const result = calculator.calculate(date, berlin);
      expect(result.sunrise!.toLocalDate().equals(date)).toBe(true);
      expect(result.sunset!.toLocalDate().equals(date)).toBe(true);
    }
  });

  it('southern hemisphere summer produces a long Sydney day', () => {
    const result = calculator.calculate(
      LocalDate.of(2026, 12, 21),
      location(-33.8688, 151.2093, 'Australia/Sydney'),
    );
    expect(result.dayLength.toHours()).toBeGreaterThanOrEqual(14);
  });

  it('leap day calculations remain finite in New York', () => {
    const result = calculator.calculate(
      LocalDate.of(2028, 2, 29),
      location(40.7128, -74.006, 'America/New_York'),
    );
    expect(result.sunrise).not.toBeNull();
    expect(result.sunset).not.toBeNull();
    expect(Number.isFinite(result.position.elevationDegrees)).toBe(true);
  });
});
