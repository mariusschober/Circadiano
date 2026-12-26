// Port of core/.../location/TimezoneFallback.kt — estimates a region from the
// device IANA zone when no location permission or network is available.
import { Instant, ZoneId } from './joda';
import { LocationSource, type LocationSnapshot } from './models';

interface Region {
  lat: number;
  lon: number;
  name: string;
}

const regions: Record<string, Region> = {
  'Atlantic/Canary': { lat: 28.29, lon: -16.63, name: 'Canary Islands' },
  'Europe/Berlin': { lat: 52.52, lon: 13.41, name: 'Berlin region' },
  'Europe/London': { lat: 51.51, lon: -0.13, name: 'London region' },
  'America/New_York': { lat: 40.71, lon: -74.01, name: 'New York region' },
  'America/Los_Angeles': { lat: 34.05, lon: -118.24, name: 'Los Angeles region' },
  'Australia/Sydney': { lat: -33.87, lon: 151.21, name: 'Sydney region' },
  'Asia/Tokyo': { lat: 35.68, lon: 139.69, name: 'Tokyo region' },
};

const regionalCentroids: Record<string, Region> = {
  Europe: { lat: 50.0, lon: 10.0, name: 'Estimated Europe' },
  America: { lat: 39.0, lon: -98.0, name: 'Estimated Americas' },
  Asia: { lat: 30.0, lon: 100.0, name: 'Estimated Asia' },
  Africa: { lat: 0.0, lon: 20.0, name: 'Estimated Africa' },
  Australia: { lat: -25.0, lon: 135.0, name: 'Estimated Australia' },
  Pacific: { lat: 0.0, lon: -160.0, name: 'Estimated Pacific region' },
  Atlantic: { lat: 0.0, lon: -30.0, name: 'Estimated Atlantic region' },
  Indian: { lat: -10.0, lon: 75.0, name: 'Estimated Indian Ocean region' },
  Antarctica: { lat: -75.0, lon: 0.0, name: 'Estimated Antarctica' },
};

export function timezoneFallbackCurrent(now: Instant = Instant.now()): LocationSnapshot {
  return timezoneFallbackForZone(ZoneId.systemDefault(), now);
}

export function timezoneFallbackForZone(zoneId: ZoneId, now: Instant = Instant.now()): LocationSnapshot {
  const zone = zoneId.id();
  const region =
    regions[zone] ??
    Object.entries(regionalCentroids).find(([key]) => zone.startsWith(`${key}/`))?.[1] ??
    (() => {
      const offsetHours = zoneId.rules().offset(now).totalSeconds() / 3600.0;
      const estimatedLongitude = clampLon(Math.round(offsetHours * 15.0 * 100.0) / 100.0);
      return { lat: 0.0, lon: estimatedLongitude, name: 'Estimated time-zone region' };
    })();
  return {
    latitude: region.lat,
    longitude: region.lon,
    timeZoneId: zone,
    source: LocationSource.TIMEZONE_ESTIMATE,
    displayName: region.name,
    capturedAt: now,
  };
}

function clampLon(v: number) {
  return Math.min(Math.max(v, -180.0), 180.0);
}
