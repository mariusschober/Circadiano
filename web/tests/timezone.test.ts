import { describe, expect, it } from 'vitest';
import { Instant, ZoneId } from '../src/core/joda';
import { timezoneFallbackForZone } from '../src/core/timezone';

describe('TimezoneFallback', () => {
  it('known zone resolves to its packaged regional coordinate', () => {
    const result = timezoneFallbackForZone(ZoneId.of('Atlantic/Canary'), Instant.EPOCH);
    expect(result.displayName).toBe('Canary Islands');
    expect(result.latitude).toBeGreaterThanOrEqual(27.0);
    expect(result.latitude).toBeLessThanOrEqual(29.5);
  });

  it('unknown named zone uses a regional centroid instead of null island', () => {
    const result = timezoneFallbackForZone(ZoneId.of('Europe/Podgorica'), Instant.EPOCH);
    expect(result.displayName).toBe('Estimated Europe');
    expect(result.latitude).not.toBe(0.0);
    expect(result.longitude).not.toBe(0.0);
  });

  it('fixed offset uses the matching solar longitude', () => {
    const result = timezoneFallbackForZone(ZoneId.of('UTC+05:30'), Instant.EPOCH);
    expect(result.longitude).toBe(82.5);
    expect(result.displayName).toBe('Estimated time-zone region');
  });
});
