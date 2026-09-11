// Ported derived getters from AppViewModel.kt's CircadianoUiState.
import { ZonedDateTime } from '../core/joda';
import { PolarState, type MarineSnapshot } from '../core/models';
import type { AppPreferences } from '../data/preferences';
import type { CircadianoState } from './stateBuilder';

export type NamedTransition = [string, ZonedDateTime];

export function phaseName(state: Pick<CircadianoState, 'now' | 'solar'>): string {
  const { now, solar } = state;
  if (solar.polarState === PolarState.POLAR_DAY) return 'Polar daylight';
  if (solar.polarState === PolarState.POLAR_NIGHT) return 'Polar night';
  if (solar.civilDawn && now.isBefore(solar.civilDawn)) return 'Night';
  if (solar.sunrise && now.isBefore(solar.sunrise)) return 'Civil dawn';
  if (solar.solarNoon.isAfter(now)) return 'Morning daylight';
  if (solar.sunset && now.isBefore(solar.sunset)) return 'Afternoon daylight';
  if (solar.civilDusk && now.isBefore(solar.civilDusk)) return 'Civil dusk';
  return 'Night';
}

export function nextSolarTransition(state: Pick<CircadianoState, 'now' | 'solar'>): NamedTransition | null {
  const { now, solar } = state;
  const all: NamedTransition[] = [
    ...(solar.civilDawn ? ([['Civil dawn', solar.civilDawn]] as NamedTransition[]) : []),
    ...(solar.sunrise ? ([['Sunrise', solar.sunrise]] as NamedTransition[]) : []),
    ['Solar noon', solar.solarNoon],
    ...(solar.sunset ? ([['Sunset', solar.sunset]] as NamedTransition[]) : []),
    ...(solar.civilDusk ? ([['Civil dusk', solar.civilDusk]] as NamedTransition[]) : []),
  ];
  return all.find(([, time]) => time.isAfter(now)) ?? null;
}

export function nextMeaningfulTransition(
  state: Pick<CircadianoState, 'now' | 'solar' | 'spectral'>,
): NamedTransition | null {
  const { now, solar, spectral } = state;
  const all: NamedTransition[] = [
    ...(solar.civilDawn ? ([['Civil dawn', solar.civilDawn]] as NamedTransition[]) : []),
    ...(solar.sunrise ? ([['Sunrise', solar.sunrise]] as NamedTransition[]) : []),
    ['Solar noon', solar.solarNoon],
    ...(solar.sunset ? ([['Sunset', solar.sunset]] as NamedTransition[]) : []),
    ...(solar.civilDusk ? ([['Civil dusk', solar.civilDusk]] as NamedTransition[]) : []),
    ...(spectral.uva ? ([['UVA-rich light', spectral.uva.start]] as NamedTransition[]) : []),
    ...(spectral.uvb ? ([['UVB window', spectral.uvb.start]] as NamedTransition[]) : []),
    ...(spectral.dEffective ? ([['D-effective UV', spectral.dEffective.start]] as NamedTransition[]) : []),
  ];
  const future = all.filter(([, time]) => time.isAfter(now));
  future.sort((a, b) => a[1].compareTo(b[1]));
  return future[0] ?? null;
}

export function coastAvailable(marine: MarineSnapshot | null): boolean {
  if (marine === null) return false;
  if (marine.modelDistanceKm > 30.0) return false;
  return (
    marine.seaSurfaceTemperatureC !== null ||
    marine.significantWaveHeightM !== null ||
    marine.seaLevelMeters !== null
  );
}

export function needsMorningCheckIn(
  preferencesLoaded: boolean,
  preferences: AppPreferences,
  now: ZonedDateTime,
): boolean {
  if (!preferencesLoaded) return false;
  return preferences.lastMorningCheckInDate !== now.toLocalDate().toString();
}
