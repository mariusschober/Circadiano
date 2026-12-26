// Browser geolocation → LocationSnapshot (replaces Android FusedLocationProvider).
import { Instant } from '../core/joda';
import { LocationSource, type LocationSnapshot } from '../core/models';
import { timezoneFallbackForZone } from '../core/timezone';
import { ZoneId } from '../core/joda';

export function browserZoneId(): ZoneId {
  return ZoneId.of(Intl.DateTimeFormat().resolvedOptions().timeZone);
}

export function requestApproximateLocation(): Promise<LocationSnapshot> {
  return new Promise((resolve, reject) => {
    if (!('geolocation' in navigator)) {
      reject(new Error('Geolocation unavailable'));
      return;
    }
    navigator.geolocation.getCurrentPosition(
      (position) => {
        resolve({
          latitude: position.coords.latitude,
          longitude: position.coords.longitude,
          timeZoneId: browserZoneId().id(),
          source:
            position.coords.accuracy <= 100
              ? LocationSource.DEVICE_PRECISE
              : LocationSource.DEVICE_APPROXIMATE,
          accuracyMeters: position.coords.accuracy,
          displayName: 'This device',
          capturedAt: Instant.now(),
        });
      },
      (error) => reject(error),
      { enableHighAccuracy: false, timeout: 10_000, maximumAge: 300_000 },
    );
  });
}

export { timezoneFallbackForZone };
