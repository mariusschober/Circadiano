// Port of core/.../rhythm/CircadianPlanner.kt — solar-anchored product windows.
import { Duration, ZonedDateTime } from './joda';
import {
  clamp,
  type CircadianWindows,
  type LocationSnapshot,
  type SolarSnapshot,
  type SpectralWindows,
  type TimeWindow,
} from './models';
import { SolarCalculator } from './solar';

export interface FastingProtocol {
  fastingHours: number;
  eatingHours: number;
}

export function fastingProtocol(fastingHours: number, eatingHours: number): FastingProtocol {
  if (fastingHours + eatingHours !== 24) throw new Error('fasting + eating must be 24');
  if (eatingHours < 1 || eatingHours > 23) throw new Error('eating window out of range');
  return { fastingHours, eatingHours };
}

export function fastingProtocolLabel(p: FastingProtocol): string {
  return `${p.fastingHours}:${p.eatingHours}`;
}

export const COMMON_FASTING_PROTOCOLS: FastingProtocol[] = [
  { fastingHours: 12, eatingHours: 12 },
  { fastingHours: 14, eatingHours: 10 },
  { fastingHours: 16, eatingHours: 8 },
  { fastingHours: 18, eatingHours: 6 },
  { fastingHours: 20, eatingHours: 4 },
];

export enum SleepScheduleMode {
  WAKE_AT_SUNRISE = 'WAKE_AT_SUNRISE',
  WAKE_AT_DAWN = 'WAKE_AT_DAWN',
  FIXED_BEDTIME = 'FIXED_BEDTIME',
}

export class CircadianPlanner {
  constructor(private readonly solarCalculator: SolarCalculator = new SolarCalculator()) {}

  plan(
    solar: SolarSnapshot,
    protocol: FastingProtocol = { fastingHours: 18, eatingHours: 6 },
    loggedFirstMeal: ZonedDateTime | null = null,
    preferredSleepHours = 7.5,
    sleepScheduleMode: SleepScheduleMode = SleepScheduleMode.WAKE_AT_SUNRISE,
    sleepWakeOffsetMinutes = 0,
    fixedBedMinuteOfDay = 22 * 60,
    firstMealOffsetMinutesAfterSunrise = 120,
  ): CircadianWindows {
    const sunrise = solar.sunrise ?? solar.solarNoon.minusHours(6);
    const sunset = solar.sunset ?? solar.solarNoon.plusHours(6);
    const dawn = solar.civilDawn ?? sunrise.minusMinutes(30);
    const mealStart =
      loggedFirstMeal ?? sunrise.plusMinutes(clamp(firstMealOffsetMinutesAfterSunrise, 0, 6 * 60));
    const sleepMinutes = Math.trunc(clamp(preferredSleepHours, 5.0, 10.0) * 60);

    let bedStart: ZonedDateTime;
    let bedEnd: ZonedDateTime;
    if (sleepScheduleMode === SleepScheduleMode.WAKE_AT_SUNRISE) {
      const wake = sunrise.plusMinutes(sleepWakeOffsetMinutes);
      bedStart = wake.minusMinutes(sleepMinutes);
      bedEnd = wake;
    } else if (sleepScheduleMode === SleepScheduleMode.WAKE_AT_DAWN) {
      const wake = dawn.plusMinutes(sleepWakeOffsetMinutes);
      bedStart = wake.minusMinutes(sleepMinutes);
      bedEnd = wake;
    } else {
      const start = solar.solarNoon
        .toLocalDate()
        .atStartOfDay(solar.solarNoon.zone())
        .plusMinutes(clamp(fixedBedMinuteOfDay, 0, 24 * 60 - 1));
      const bed = start.isBefore(solar.solarNoon) ? start.plusDays(1) : start;
      bedStart = bed;
      bedEnd = bed.plusMinutes(sleepMinutes);
    }
    const windDownEnd = bedStart;
    const windDownStart = minZdt(sunset.minusMinutes(35), windDownEnd.minusMinutes(60));
    const windDown: TimeWindow = { label: 'Wind-down', start: windDownStart, end: windDownEnd };

    return {
      eating: { label: 'Eating', start: mealStart, end: mealStart.plusHours(protocol.eatingHours) },
      focusMorning: { label: 'Focus AM', start: sunrise.plusMinutes(85), end: sunrise.plusMinutes(250) },
      focusAfternoon: { label: 'Focus PM', start: solar.solarNoon.plusMinutes(67), end: solar.solarNoon.plusMinutes(207) },
      workoutMorning: { label: 'Workout AM', start: sunrise.plusMinutes(15), end: sunrise.plusMinutes(60) },
      workoutAfternoon: { label: 'Workout PM', start: sunset.minusMinutes(305), end: sunset.minusMinutes(155) },
      windDown,
      sleep: { label: 'Sleep', start: bedStart, end: bedEnd },
      fastingHours: protocol.fastingHours,
      eatingHours: protocol.eatingHours,
    };
  }

  spectralWindows(solar: SolarSnapshot, location: LocationSnapshot): SpectralWindows {
    return {
      uva: this.thresholdWindow(solar, location, 'UVA', 10.0),
      uvb: this.thresholdWindow(solar, location, 'UVB', 35.0),
      dEffective: this.thresholdWindow(solar, location, 'D-effective UV', 45.0),
    };
  }

  private thresholdWindow(
    solar: SolarSnapshot,
    location: LocationSnapshot,
    label: string,
    elevationThreshold: number,
  ): TimeWindow | null {
    const startBound = truncMinute(solar.civilDawn ?? solar.solarNoon.minusHours(12));
    const endBound = truncMinute(solar.civilDusk ?? solar.solarNoon.plusHours(12));
    const noon = solar.solarNoon;
    if (this.elevation(noon, location) < elevationThreshold) return null;

    const start =
      this.elevation(startBound, location) >= elevationThreshold
        ? startBound
        : ceilToMinute(this.crossing(startBound, noon, location, elevationThreshold, true));
    const end =
      this.elevation(endBound, location) >= elevationThreshold
        ? endBound
        : truncMinute(this.crossing(noon, endBound, location, elevationThreshold, false));
    return Duration.between(start, end).toMinutes() > 0 ? { label, start, end } : null;
  }

  private crossing(
    lowerBound: ZonedDateTime,
    upperBound: ZonedDateTime,
    location: LocationSnapshot,
    threshold: number,
    rising: boolean,
  ): ZonedDateTime {
    let lower = lowerBound;
    let upper = upperBound;
    while (Duration.between(lower, upper).seconds() > 30) {
      const midpoint = lower.plusSeconds(Math.trunc(Duration.between(lower, upper).seconds() / 2));
      const above = this.elevation(midpoint, location) >= threshold;
      if (above === rising) upper = midpoint;
      else lower = midpoint;
    }
    return rising ? upper : lower;
  }

  private elevation(time: ZonedDateTime, location: LocationSnapshot): number {
    return this.solarCalculator.position(time.toInstant(), location.latitude, location.longitude).elevationDegrees;
  }
}

function truncMinute(t: ZonedDateTime): ZonedDateTime {
  return t.withSecond(0).withNano(0);
}

function ceilToMinute(t: ZonedDateTime): ZonedDateTime {
  return t.second() === 0 && t.nano() === 0 ? t : t.plusMinutes(1).withSecond(0).withNano(0);
}

function minZdt(a: ZonedDateTime, b: ZonedDateTime): ZonedDateTime {
  return a.compareTo(b) <= 0 ? a : b;
}
