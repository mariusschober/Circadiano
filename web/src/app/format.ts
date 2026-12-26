// Formatting + display helpers ported from TodayScreen.kt / SettingsScreen.kt / DayDetailsScreen.kt.
import { Duration, Instant, LocalTime, ZonedDateTime } from '../core/joda';
import type { TimeWindow, WeatherSnapshot } from '../core/models';
import { isStale } from '../core/models';
import { temperatureWhole } from '../data/units';

export const clock = (t: { hour(): number; minute(): number }): string =>
  `${String(t.hour()).padStart(2, '0')}:${String(t.minute()).padStart(2, '0')}`;

export const formatMinuteOfDay = (minute: number): string =>
  clock(LocalTime.of(Math.trunc(minute / 60), minute % 60));

export const minuteFraction = (t: ZonedDateTime): number =>
  Math.min(Math.max((t.hour() * 60 + t.minute()) / 1440, 0), 1);

export const windowStart = (w: TimeWindow | null | undefined): string => (w ? clock(w.start) : '—');
export const windowEnd = (w: TimeWindow | null | undefined): string =>
  w ? `until ${clock(w.end)}` : 'not today';
export const windowRange = (w: TimeWindow | null | undefined): string =>
  w ? `${clock(w.start)}–${clock(w.end)}` : 'Not available today';

export const oneDecimal = (v: number): string => v.toFixed(1);
export const twoDecimalsM = (v: number): string => `${v.toFixed(2)} m`;

export function formatHms(d: Duration): string {
  const s = Math.max(d.seconds(), 0);
  return `${Math.trunc(s / 3600)}:${String(Math.trunc((s % 3600) / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`;
}

export function formatDurationPadded(d: Duration): string {
  const s = Math.max(d.seconds(), 0);
  return `${String(Math.trunc(s / 3600)).padStart(2, '0')}:${String(Math.trunc((s % 3600) / 60)).padStart(2, '0')}:${String(s % 60).padStart(2, '0')}`;
}

export function formatUntil(d: Duration): string {
  const totalMin = Math.max(d.toMinutes(), 0);
  const h = Math.trunc(totalMin / 60);
  const m = totalMin % 60;
  return h > 0 ? `${h}h ${m}m` : `${m}m`;
}

export function conditionLabel(code: number | null, extended: boolean): string {
  switch (code ?? -1) {
    case 0:
      return 'Clear';
    case 1:
    case 2:
      return 'Partly cloudy';
    case 3:
      return 'Cloudy';
    case 45:
    case 48:
      return 'Fog';
    default:
      break;
  }
  const c = code ?? -1;
  if (extended && c >= 51 && c <= 67) return 'Rain';
  if (!extended && c >= 51 && c <= 82) return 'Rain';
  if (extended && c >= 71 && c <= 77) return 'Snow';
  if (extended && c >= 80 && c <= 82) return 'Showers';
  if (c >= 95 && c <= 99) return 'Thunderstorms';
  return 'Forecast';
}

export function cloudTiming(weather: WeatherSnapshot | null, now: ZonedDateTime): string {
  const values = (weather?.hourlyCloudPercent ?? []).filter((v) => v.at.toLocalDate().equals(now.toLocalDate()));
  if (values.length === 0) return '';
  const avg = (lo: number, hi: number) => {
    const w = values.filter((v) => v.at.hour() >= lo && v.at.hour() <= hi).map((v) => v.value);
    return w.length === 0 ? NaN : w.reduce((a, b) => a + b, 0) / w.length;
  };
  const morning = avg(7, 11);
  const afternoon = avg(13, 18);
  if (Number.isNaN(morning) || Number.isNaN(afternoon)) return '';
  if (afternoon > morning + 15) return 'brighter morning';
  if (morning > afternoon + 15) return 'brighter afternoon';
  return 'similar through day';
}

export function weatherHeaderLine(weather: WeatherSnapshot | null, loading: boolean, now: ZonedDateTime): string {
  if (weather === null) return loading ? 'Loading forecast…' : 'Forecast unavailable';
  const current = weather.currentTemperatureC !== null ? temperatureWhole(weather.currentTemperatureC) : '—';
  const range =
    weather.minimumTemperatureC !== null && weather.maximumTemperatureC !== null
      ? `${temperatureWhole(weather.minimumTemperatureC)}/${temperatureWhole(weather.maximumTemperatureC)}`
      : '';
  const condition = conditionLabel(weather.weatherCode, false);
  const timing = cloudTiming(weather, now);
  const freshness = isStale(weather) ? 'cached' : '';
  return [current, condition, range, timing, freshness].filter((s) => s.length > 0).join(' · ');
}

export function aqiColor(aqi: number, scale: string | null): string {
  const value = scale?.toLowerCase().includes('us') ? aqi / 2 : aqi;
  if (value <= 20) return '#2e7d32';
  if (value <= 40) return '#9e9d24';
  if (value <= 60) return '#f9a825';
  if (value <= 80) return '#ef6c00';
  if (value <= 100) return '#c62828';
  return '#6a1b9a';
}

export function formatSleepHours(hours: number): string {
  return hours % 1.0 === 0 ? `${Math.trunc(hours)} h` : `${hours.toFixed(1)} h`;
}

export function formatWakeOffsetLabel(offsetMinutes: number, anchor: string): string {
  if (offsetMinutes === 0) return `At ${anchor}`;
  if (offsetMinutes < 0) return `${Math.abs(offsetMinutes)} min before ${anchor}`;
  return `${offsetMinutes} min after ${anchor}`;
}

export function formatOffset(value: number): string {
  if (value === 0) return 'at event';
  if (value < 0) return `${-value} min before`;
  return `${value} min after`;
}

export function fullDate(now: ZonedDateTime): string {
  return new Intl.DateTimeFormat(navigator.language, { dateStyle: 'full' }).format(
    new Date(now.toInstant().toEpochMilli()),
  );
}

export const instantNow = () => Instant.now();
