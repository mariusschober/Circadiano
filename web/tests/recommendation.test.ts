import { describe, expect, it } from 'vitest';
import { Instant, LocalDate, ZoneId, ZonedDateTime } from '../src/core/joda';
import {
  ApprovalStatus,
  EvidenceClass,
  LocationSource,
  SignalType,
  displayTitle,
  type CircadianWindows,
  type LocationSnapshot,
  type ProtocolRule,
  type SolarSnapshot,
  type SpectralWindows,
  type UserSignal,
  type WeatherSnapshot,
} from '../src/core/models';
import { CircadianPlanner } from '../src/core/planner';
import { RecommendationEngine } from '../src/core/recommendation';
import { SolarCalculator } from '../src/core/solar';

const engine = new RecommendationEngine();

function rule(
  scientific: ApprovalStatus,
  clinical: ApprovalStatus,
  legal: ApprovalStatus,
  publicEnabled: boolean,
): ProtocolRule {
  return {
    id: 'candidate',
    packVersion: 'kruse_v1',
    title: 'Candidate',
    triggerDescription: 'Candidate trigger',
    actionDescription: 'Candidate action',
    exactTimingOrQuantity: null,
    context: null,
    sources: ['attached briefing'],
    evidenceClass: EvidenceClass.EXPERT_PROTOCOL,
    contraindications: [],
    scientificStatus: scientific,
    clinicalSafetyStatus: clinical,
    legalStatus: legal,
    reviewer: null,
    approvalDate: null,
    publicEnabled,
  };
}

function clearWeather(): WeatherSnapshot {
  return {
    observedAt: Instant.now(),
    fetchedAt: Instant.now(),
    currentTemperatureC: 24.0,
    minimumTemperatureC: 18.0,
    maximumTemperatureC: 28.0,
    weatherCode: 0,
    cloudPercent: 10,
    precipitationProbabilityPercent: 0,
    hourlyCloudPercent: [],
    hourlyUvi: [],
    airQualityIndex: null,
    airQualityScale: null,
    providerName: 'Open-Meteo',
  };
}

interface DayContext {
  solar: SolarSnapshot;
  spectral: SpectralWindows;
  windows: CircadianWindows;
}

function dayContext(now: ZonedDateTime): DayContext {
  const location: LocationSnapshot = {
    latitude: 28.367,
    longitude: -16.722,
    timeZoneId: 'Atlantic/Canary',
    source: LocationSource.SAVED_PLACE,
    displayName: 'Test',
    capturedAt: Instant.EPOCH,
  };
  const solar = new SolarCalculator().calculate(now.toLocalDate(), location, now.toInstant());
  const planner = new CircadianPlanner();
  return { solar, spectral: planner.spectralWindows(solar, location), windows: planner.plan(solar) };
}

const signal = (type: SignalType, recordedAt: Instant, numericValue: number | null, textValue: string | null): UserSignal => ({
  id: 0,
  type,
  recordedAt,
  numericValue,
  textValue,
});

describe('RecommendationEngine', () => {
  it('public output excludes every unapproved protocol rule', () => {
    const candidate = rule(ApprovalStatus.UNREVIEWED, ApprovalStatus.UNREVIEWED, ApprovalStatus.UNREVIEWED, true);
    expect(engine.visibleRules([candidate], false)).toHaveLength(0);
    expect(engine.visibleRules([candidate], true)).toEqual([candidate]);
  });

  it('public output requires all three approvals and explicit enablement', () => {
    const approvedButDisabled = rule(ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, false);
    const approved = {
      ...approvedButDisabled,
      id: 'approved',
      publicEnabled: true,
      reviewer: 'Review panel',
      approvalDate: LocalDate.of(2026, 7, 18),
    };
    expect(engine.visibleRules([approvedButDisabled, approved], false)).toEqual([approved]);
  });

  it('high sleepiness today produces an auditable early afternoon option', () => {
    const now = ZonedDateTime.of(2026, 7, 18, 13, 0, 0, 0, ZoneId.of('Atlantic/Canary'));
    const context = dayContext(now);
    const cloudy: WeatherSnapshot = {
      ...clearWeather(),
      weatherCode: 61,
      cloudPercent: 95,
      precipitationProbabilityPercent: 80,
      currentTemperatureC: 22.0,
      minimumTemperatureC: 18.0,
      maximumTemperatureC: 26.0,
    };
    const result = engine.next(now, context.solar, context.spectral, context.windows, cloudy, [
      signal(SignalType.SLEEPINESS, now.toInstant(), 2.0, 'high'),
    ]);
    expect(result.id).toBe('brief-nap');
  });

  it('low energy at 14 with daylight prefers outdoor reset', () => {
    const now = ZonedDateTime.of(2026, 7, 18, 14, 0, 0, 0, ZoneId.of('Atlantic/Canary'));
    const context = dayContext(now);
    const result = engine.next(now, context.solar, context.spectral, context.windows, clearWeather(), [
      signal(SignalType.ENERGY, now.toInstant(), 0.0, 'low'),
    ]);
    expect(result.id).toBe('outdoor-reset-midday');
  });

  it('low mood at 17 with daylight prefers outdoor workout', () => {
    const now = ZonedDateTime.of(2026, 7, 18, 17, 0, 0, 0, ZoneId.of('Atlantic/Canary'));
    const context = dayContext(now);
    const result = engine.next(now, context.solar, context.spectral, context.windows, clearWeather(), [
      signal(SignalType.MOOD, now.toInstant(), 0.0, 'low'),
    ]);
    expect(result.id).toBe('outdoor-workout-pm');
  });

  it('active protocol rules honor wake meal window', () => {
    const now = ZonedDateTime.of(2026, 7, 18, 8, 10, 0, 0, ZoneId.of('Atlantic/Canary'));
    const context = dayContext(now);
    const wake = now.minusMinutes(10);
    const rules = [{ ...rule(ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, true), id: 'KRUSE-001' }];
    const active = engine.activeProtocolRules(rules, now, context.solar, context.windows, [
      signal(SignalType.WAKE_TIME, wake.toInstant(), null, null),
    ]);
    expect(active.map((r) => r.id)).toEqual(['KRUSE-001']);
  });

  it('pack summary lists active protocol when enabled', () => {
    const now = ZonedDateTime.of(2026, 7, 18, 8, 10, 0, 0, ZoneId.of('Atlantic/Canary'));
    const context = dayContext(now);
    const wake = now.minusMinutes(10);
    const rules = [{ ...rule(ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, true), id: 'KRUSE-001' }];
    const summary = engine.packSummary(true, rules, now, context.solar, context.windows, [
      signal(SignalType.WAKE_TIME, wake.toInstant(), null, null),
    ]);
    expect(summary.enabled).toBe(true);
    expect(summary.active.some((c) => c.id === 'KRUSE-001')).toBe(true);
    expect(summary.inputSnapshot.length).toBeGreaterThan(0);
  });

  it('protocol recommendation uses short display title', () => {
    const now = ZonedDateTime.of(2026, 7, 18, 8, 10, 0, 0, ZoneId.of('Atlantic/Canary'));
    const context = dayContext(now);
    const r = {
      ...rule(ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, ApprovalStatus.APPROVED, true),
      id: 'KRUSE-004',
      actionDescription: 'Cold face immersion for about 10 minutes',
    };
    const result = engine.next(now, context.solar, context.spectral, context.windows, null, [], [r]);
    expect(result.title).toBe('Cold face immersion');
    expect(displayTitle(result).toLowerCase()).not.toContain('protocol:');
    expect(result.summaryReason.length).toBeGreaterThan(0);
  });
});
