import { describe, expect, it } from 'vitest';
import { LocalDate } from '../src/core/joda';
import { moonPhaseName } from '../src/core/moon';

describe('MoonPhase', () => {
  it('reference new moon is new', () => {
    expect(moonPhaseName(LocalDate.of(2000, 1, 6))).toBe('New moon');
  });

  it('known astronomical events land in the expected phase', () => {
    expect(moonPhaseName(LocalDate.of(2024, 4, 8))).toBe('New moon');
    expect(moonPhaseName(LocalDate.of(2024, 9, 11))).toBe('First quarter');
    expect(moonPhaseName(LocalDate.of(2024, 9, 18))).toBe('Full moon');
    expect(moonPhaseName(LocalDate.of(2024, 9, 24))).toBe('Last quarter');
  });

  it('one cycle later returns to the same phase', () => {
    const base = moonPhaseName(LocalDate.of(2024, 9, 18));
    const shifted = moonPhaseName(LocalDate.of(2024, 9, 18).plusDays(30));
    expect(shifted).toBe(base);
  });
});
