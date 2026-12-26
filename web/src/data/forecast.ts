// Port of data/ForecastRepositories.kt — HttpURLConnection → fetch, JSONObject → JSON.
import { Duration, Instant, LocalDateTime, ZoneId } from '../core/joda';
import {
  MarineTrend,
  TideKind,
  type LocationSnapshot,
  type MarineSnapshot,
  type TideExtremum,
  type TimedValue,
  type WeatherSnapshot,
} from '../core/models';
import { cacheGet, cachePut } from './db';

const CACHE_FRESH_MINUTES = 30;
const WEATHER_BASE_URL = 'https://api.open-meteo.com';
const AIR_QUALITY_BASE_URL = 'https://air-quality-api.open-meteo.com';
const MARINE_BASE_URL = 'https://marine-api.open-meteo.com';

type JsonObject = Record<string, unknown>;

function asObject(v: unknown): JsonObject | null {
  return v !== null && typeof v === 'object' && !Array.isArray(v) ? (v as JsonObject) : null;
}
function asArray(v: unknown): unknown[] | null {
  return Array.isArray(v) ? v : null;
}
function nullableNumber(v: unknown): number | null {
  return typeof v === 'number' && Number.isFinite(v) ? v : null;
}

async function fetchJson(url: string): Promise<string> {
  const controller = new AbortController();
  const timer = setTimeout(() => controller.abort(), 8_000);
  try {
    const response = await fetch(url, { signal: controller.signal, headers: { Accept: 'application/json' } });
    if (!response.ok) throw new Error(`Provider returned ${response.status}`);
    return response.text();
  } finally {
    clearTimeout(timer);
  }
}

function timedValues(
  hourly: JsonObject | null,
  timeKey: string,
  valueKey: string,
  zone: ZoneId,
): TimedValue[] {
  if (hourly === null) return [];
  const times = asArray(hourly[timeKey]);
  const values = asArray(hourly[valueKey]);
  if (times === null || values === null) return [];
  const out: TimedValue[] = [];
  for (let i = 0; i < Math.min(times.length, values.length); i++) {
    const raw = values[i];
    if (raw === null || raw === undefined) continue;
    out.push({
      at: LocalDateTime.parse(String(times[i])).atZone(zone),
      value: Number(raw),
    });
  }
  return out;
}

function haversineKm(lat1: number, lon1: number, lat2: number, lon2: number): number {
  const radius = 6371.0;
  const dLat = ((lat2 - lat1) * Math.PI) / 180;
  const dLon = ((lon2 - lon1) * Math.PI) / 180;
  const a =
    Math.sin(dLat / 2) * Math.sin(dLat / 2) +
    Math.cos((lat1 * Math.PI) / 180) * Math.cos((lat2 * Math.PI) / 180) * Math.sin(dLon / 2) * Math.sin(dLon / 2);
  return 2 * radius * Math.asin(Math.sqrt(a));
}

const round = (v: number) => Math.round(v * 50.0) / 50.0;

async function fetchAirQuality(lat: number, lon: number): Promise<[number, string] | null> {
  const url =
    `${AIR_QUALITY_BASE_URL}/v1/air-quality?latitude=${lat}&longitude=${lon}` +
    '&current=european_aqi,us_aqi&timezone=auto';
  const current = asObject(JSON.parse(await fetchJson(url))['current']);
  if (current === null) return null;
  const european = nullableNumber(current['european_aqi']);
  if (european !== null) return [Math.trunc(european), 'EAQI'];
  const us = nullableNumber(current['us_aqi']);
  if (us === null) return null;
  return [Math.trunc(us), 'US AQI'];
}

function parseWeather(
  payload: string,
  fallbackZone: string,
  fetchedAt: Instant,
  aqi: [number, string] | null,
): WeatherSnapshot {
  const root: JsonObject = JSON.parse(payload);
  const zoneId = typeof root['timezone'] === 'string' && root['timezone'] ? root['timezone'] : fallbackZone;
  const zone = ZoneId.of(zoneId);
  const current = asObject(root['current']);
  const daily = asObject(root['daily']);
  const hourly = asObject(root['hourly']);
  const timeRaw = current?.['time'];
  const observedAt =
    typeof timeRaw === 'string' && timeRaw.length > 0
      ? LocalDateTime.parse(timeRaw).atZone(zone).toInstant()
      : Instant.now();
  const dailyArr = (key: string) => nullableNumber(asArray(daily?.[key])?.[0]);
  return {
    observedAt,
    fetchedAt,
    currentTemperatureC: nullableNumber(current?.['temperature_2m']),
    minimumTemperatureC: dailyArr('temperature_2m_min'),
    maximumTemperatureC: dailyArr('temperature_2m_max'),
    weatherCode: nullableNumber(current?.['weather_code']),
    cloudPercent: nullableNumber(current?.['cloud_cover']),
    precipitationProbabilityPercent: nullableNumber(current?.['precipitation_probability']),
    hourlyCloudPercent: timedValues(hourly, 'time', 'cloud_cover', zone),
    hourlyUvi: timedValues(hourly, 'time', 'uv_index', zone),
    airQualityIndex: aqi?.[0] ?? null,
    airQualityScale: aqi?.[1] ?? null,
    providerName: 'Open-Meteo',
  };
}

export async function loadWeather(location: LocationSnapshot, force = false): Promise<WeatherSnapshot> {
  const roundedLat = round(location.latitude);
  const roundedLon = round(location.longitude);
  const key = `weather:${roundedLat},${roundedLon}:${location.timeZoneId}`;
  const cached = await cacheGet(key);
  const fresh =
    cached !== undefined &&
    Duration.between(Instant.ofEpochMilli(cached.fetchedAtEpochMillis), Instant.now()).toMinutes() <
      CACHE_FRESH_MINUTES;
  try {
    let loadedAt: Instant;
    let payload: string;
    if (!force && fresh && cached) {
      loadedAt = Instant.ofEpochMilli(cached.fetchedAtEpochMillis);
      payload = cached.payload;
    } else {
      const url =
        `${WEATHER_BASE_URL}/v1/forecast?latitude=${roundedLat}&longitude=${roundedLon}` +
        '&current=temperature_2m,weather_code,cloud_cover,precipitation_probability' +
        '&hourly=uv_index,cloud_cover&daily=temperature_2m_max,temperature_2m_min&timezone=auto&forecast_days=2';
      loadedAt = Instant.now();
      payload = await fetchJson(url);
      await cachePut({ cacheKey: key, payload, fetchedAtEpochMillis: loadedAt.toEpochMilli() });
    }
    const aqi = await fetchAirQuality(roundedLat, roundedLon).catch(() => null);
    return parseWeather(payload, location.timeZoneId, loadedAt, aqi);
  } catch (error) {
    if (!cached) throw error;
    const aqi = await fetchAirQuality(roundedLat, roundedLon).catch(() => null);
    return parseWeather(cached.payload, location.timeZoneId, Instant.ofEpochMilli(cached.fetchedAtEpochMillis), aqi);
  }
}

export function detectTideExtrema(seaLevels: TimedValue[]): TideExtremum[] {
  if (seaLevels.length < 3) return [];
  const seen = new Set<string>();
  const out: TideExtremum[] = [];
  for (let i = 0; i + 2 < seaLevels.length; i++) {
    const a = seaLevels[i];
    const b = seaLevels[i + 1];
    const c = seaLevels[i + 2];
    let kind: TideKind | null = null;
    if (b.value > a.value && b.value >= c.value) kind = TideKind.HIGH;
    else if (b.value < a.value && b.value <= c.value) kind = TideKind.LOW;
    if (kind === null) continue;
    const key = `${b.at.toInstant().toEpochMilli()}:${kind}`;
    if (seen.has(key)) continue;
    seen.add(key);
    out.push({ kind, at: b.at, levelMeters: b.value });
  }
  return out;
}

function parseMarine(payload: string, location: LocationSnapshot, fetchedAt: Instant): MarineSnapshot {
  const root: JsonObject = JSON.parse(payload);
  const modelLat = Number(root['latitude']);
  const modelLon = Number(root['longitude']);
  const zoneId = typeof root['timezone'] === 'string' && root['timezone'] ? root['timezone'] : location.timeZoneId;
  const zone = ZoneId.of(zoneId);
  const current = asObject(root['current']);
  const allLevels = timedValues(asObject(root['hourly']), 'time', 'sea_level_height_msl', zone);
  const now = Instant.now();
  let currentIndex: number | undefined;
  let bestAbs = Infinity;
  allLevels.forEach((level, i) => {
    const d = Math.abs(Duration.between(level.at.toInstant(), now).toMinutes());
    if (d < bestAbs) {
      bestAbs = d;
      currentIndex = i;
    }
  });
  const next = currentIndex !== undefined ? allLevels[currentIndex + 1] : undefined;
  const currentLevel =
    nullableNumber(current?.['sea_level_height_msl']) ??
    (currentIndex !== undefined ? allLevels[currentIndex].value : null);
  const trend =
    currentLevel === null || next === undefined
      ? MarineTrend.UNKNOWN
      : next.value > currentLevel + 0.01
        ? MarineTrend.RISING
        : next.value < currentLevel - 0.01
          ? MarineTrend.FALLING
          : MarineTrend.STEADY;
  const extrema = detectTideExtrema(allLevels);
  const cutoff = now.minusSeconds(60);
  const futureHigh = extrema
    .filter((e) => e.kind === TideKind.HIGH && e.at.toInstant().isAfter(cutoff))
    .sort((a, b) => a.at.compareTo(b.at))[0];
  const futureLow = extrema
    .filter((e) => e.kind === TideKind.LOW && e.at.toInstant().isAfter(cutoff))
    .sort((a, b) => a.at.compareTo(b.at))[0];
  return {
    fetchedAt,
    modelLatitude: modelLat,
    modelLongitude: modelLon,
    modelDistanceKm: haversineKm(location.latitude, location.longitude, modelLat, modelLon),
    seaSurfaceTemperatureC: nullableNumber(current?.['sea_surface_temperature']),
    significantWaveHeightM: nullableNumber(current?.['wave_height']),
    wavePeriodSeconds: nullableNumber(current?.['wave_period']),
    waveDirectionDegrees: nullableNumber(current?.['wave_direction']),
    seaLevelMeters: currentLevel,
    seaLevelTrend: trend,
    tideExtrema: extrema,
    nextHigh: futureHigh ? { at: futureHigh.at, value: futureHigh.levelMeters } : null,
    nextLow: futureLow ? { at: futureLow.at, value: futureLow.levelMeters } : null,
  };
}

export async function loadMarine(location: LocationSnapshot, force = false): Promise<MarineSnapshot> {
  const roundedLat = round(location.latitude);
  const roundedLon = round(location.longitude);
  const key = `marine:${roundedLat},${roundedLon}:${location.timeZoneId}`;
  const cached = await cacheGet(key);
  const fresh =
    cached !== undefined &&
    Duration.between(Instant.ofEpochMilli(cached.fetchedAtEpochMillis), Instant.now()).toMinutes() <
      CACHE_FRESH_MINUTES;
  try {
    let loadedAt: Instant;
    let payload: string;
    if (!force && fresh && cached) {
      loadedAt = Instant.ofEpochMilli(cached.fetchedAtEpochMillis);
      payload = cached.payload;
    } else {
      const url =
        `${MARINE_BASE_URL}/v1/marine?latitude=${roundedLat}&longitude=${roundedLon}` +
        '&current=sea_surface_temperature,wave_height,wave_direction,wave_period,sea_level_height_msl' +
        '&hourly=sea_level_height_msl&timezone=auto&forecast_days=2';
      loadedAt = Instant.now();
      payload = await fetchJson(url);
      await cachePut({ cacheKey: key, payload, fetchedAtEpochMillis: loadedAt.toEpochMilli() });
    }
    return parseMarine(payload, location, loadedAt);
  } catch (error) {
    if (!cached) throw error;
    return parseMarine(cached.payload, location, Instant.ofEpochMilli(cached.fetchedAtEpochMillis));
  }
}
