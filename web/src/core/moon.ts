// Port of core/.../astro/MoonPhase.kt
import { LocalDate } from './joda';

/** Approximate synodic moon phase name (UTC-based day count). Display-only, not an ephemeris. */
export function moonPhaseName(date: LocalDate): string {
  const ref = LocalDate.of(2000, 1, 6).toEpochDay();
  const days = date.toEpochDay() - ref;
  const cycle = 29.53058867;
  const age = ((days % cycle) + cycle) % cycle;
  const idx = Math.floor((age / cycle) * 8.0 + 0.5) % 8;
  return [
    'New moon',
    'Waxing crescent',
    'First quarter',
    'Waxing gibbous',
    'Full moon',
    'Waning gibbous',
    'Last quarter',
    'Waning crescent',
  ][idx];
}
