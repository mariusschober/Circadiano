// Port of ui/DisplayUnits.kt — Locale.getDefault().country → navigator region.
const IMPERIAL_COUNTRIES = new Set(['US', 'LR', 'MM']);

function region(): string {
  try {
    const locale = new Intl.Locale(navigator.language);
    return (locale.region ?? '').toUpperCase();
  } catch {
    return '';
  }
}

export const usesImperial = (): boolean => IMPERIAL_COUNTRIES.has(region());

export function temperatureWhole(celsius: number): string {
  return `${Math.round(temperatureValue(celsius))}°`;
}

export function temperature(celsius: number, decimals = 1): string {
  return `${temperatureValue(celsius).toFixed(decimals)}°${usesImperial() ? 'F' : 'C'}`;
}

export function waveHeight(meters: number): string {
  return usesImperial() ? `${(meters * 3.28084).toFixed(1)} ft` : `${meters.toFixed(1)} m`;
}

export const unitsLabel = (): string =>
  usesImperial() ? 'Imperial • follows device region' : 'Metric • follows device region';

function temperatureValue(celsius: number): number {
  return usesImperial() ? (celsius * 9.0) / 5.0 + 32.0 : celsius;
}
