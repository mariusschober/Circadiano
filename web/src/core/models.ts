// Port of core/.../model/Models.kt — data classes become plain types, Kotlin
// getters become exported functions.
import { Duration, Instant, LocalDate, ZonedDateTime } from './joda';

export enum LocationSource {
  DEVICE_APPROXIMATE = 'DEVICE_APPROXIMATE',
  DEVICE_PRECISE = 'DEVICE_PRECISE',
  SAVED_PLACE = 'SAVED_PLACE',
  TIMEZONE_ESTIMATE = 'TIMEZONE_ESTIMATE',
}

export interface LocationSnapshot {
  latitude: number;
  longitude: number;
  timeZoneId: string;
  source: LocationSource;
  accuracyMeters?: number;
  displayName: string;
  capturedAt: Instant;
}

export enum PolarState {
  NORMAL = 'NORMAL',
  POLAR_DAY = 'POLAR_DAY',
  POLAR_NIGHT = 'POLAR_NIGHT',
}

export interface SolarPosition {
  elevationDegrees: number;
  azimuthDegrees: number;
}

export interface SolarSnapshot {
  date: LocalDate;
  civilDawn: ZonedDateTime | null;
  sunrise: ZonedDateTime | null;
  solarNoon: ZonedDateTime;
  sunset: ZonedDateTime | null;
  civilDusk: ZonedDateTime | null;
  dayLength: Duration;
  polarState: PolarState;
  position: SolarPosition;
}

export interface TimedValue {
  at: ZonedDateTime;
  value: number;
}

export interface WeatherSnapshot {
  observedAt: Instant;
  fetchedAt: Instant;
  currentTemperatureC: number | null;
  minimumTemperatureC: number | null;
  maximumTemperatureC: number | null;
  weatherCode: number | null;
  cloudPercent: number | null;
  precipitationProbabilityPercent: number | null;
  hourlyCloudPercent: TimedValue[];
  hourlyUvi: TimedValue[];
  airQualityIndex: number | null;
  airQualityScale: string | null;
  providerName: string;
}

export function currentUvi(w: WeatherSnapshot): number | null {
  let best: TimedValue | null = null;
  let bestAbs = Infinity;
  for (const it of w.hourlyUvi) {
    const d = Math.abs(Duration.between(it.at.toInstant(), w.observedAt).toMinutes());
    if (d < bestAbs) {
      bestAbs = d;
      best = it;
    }
  }
  return best?.value ?? null;
}

export function peakUvi(w: WeatherSnapshot): TimedValue | null {
  const first = w.hourlyUvi[0];
  if (!first) return null;
  const zone = first.at.zone();
  const date = w.observedAt.atZone(zone).toLocalDate();
  let best: TimedValue | null = null;
  for (const it of w.hourlyUvi) {
    if (it.at.toLocalDate().equals(date) && (best === null || it.value > best.value)) best = it;
  }
  return best;
}

export function isStale(w: WeatherSnapshot): boolean {
  return Duration.between(w.fetchedAt, Instant.now()).toMinutes() > 90;
}

export enum MarineTrend {
  RISING = 'RISING',
  FALLING = 'FALLING',
  STEADY = 'STEADY',
  UNKNOWN = 'UNKNOWN',
}

export enum TideKind {
  HIGH = 'HIGH',
  LOW = 'LOW',
}

export interface TideExtremum {
  kind: TideKind;
  at: ZonedDateTime;
  levelMeters: number;
}

export interface MarineSnapshot {
  fetchedAt: Instant;
  modelLatitude: number;
  modelLongitude: number;
  modelDistanceKm: number;
  seaSurfaceTemperatureC: number | null;
  significantWaveHeightM: number | null;
  wavePeriodSeconds: number | null;
  waveDirectionDegrees: number | null;
  seaLevelMeters: number | null;
  seaLevelTrend: MarineTrend;
  tideExtrema: TideExtremum[];
  nextHigh: TimedValue | null;
  nextLow: TimedValue | null;
}

export function nextExtremum(m: MarineSnapshot): TideExtremum | null {
  const cutoff = Instant.now().minusSeconds(60);
  let best: TideExtremum | null = null;
  for (const it of m.tideExtrema) {
    if (it.at.toInstant().isAfter(cutoff) && (best === null || it.at.compareTo(best.at) < 0)) best = it;
  }
  return best;
}

export enum SignalType {
  SLEEP_DURATION = 'SLEEP_DURATION',
  WAKE_TIME = 'WAKE_TIME',
  FIRST_MEAL = 'FIRST_MEAL',
  FIRST_EXERCISE = 'FIRST_EXERCISE',
  MORNING_LIGHT_EXPOSURE = 'MORNING_LIGHT_EXPOSURE',
  MOOD = 'MOOD',
  ENERGY = 'ENERGY',
  FOCUS = 'FOCUS',
  SLEEPINESS = 'SLEEPINESS',
}

export interface UserSignal {
  id: number;
  type: SignalType;
  recordedAt: Instant;
  numericValue: number | null;
  textValue: string | null;
}

export enum EvidenceClass {
  PUBLIC_HEALTH = 'PUBLIC_HEALTH',
  PEER_REVIEWED = 'PEER_REVIEWED',
  EXPERT_PROTOCOL = 'EXPERT_PROTOCOL',
  PRODUCT_HEURISTIC = 'PRODUCT_HEURISTIC',
}

export enum ApprovalStatus {
  UNREVIEWED = 'UNREVIEWED',
  APPROVED = 'APPROVED',
  REJECTED = 'REJECTED',
}

export interface ProtocolRule {
  id: string;
  packVersion: string;
  title: string;
  triggerDescription: string;
  actionDescription: string;
  exactTimingOrQuantity: string | null;
  context: string | null;
  sources: string[];
  evidenceClass: EvidenceClass;
  contraindications: string[];
  scientificStatus: ApprovalStatus;
  clinicalSafetyStatus: ApprovalStatus;
  legalStatus: ApprovalStatus;
  reviewer: string | null;
  approvalDate: LocalDate | null;
  publicEnabled: boolean;
}

export function isPubliclyApproved(r: ProtocolRule): boolean {
  return (
    r.publicEnabled &&
    r.scientificStatus === ApprovalStatus.APPROVED &&
    r.clinicalSafetyStatus === ApprovalStatus.APPROVED &&
    r.legalStatus === ApprovalStatus.APPROVED
  );
}

export interface Recommendation {
  id: string;
  title: string;
  reason: string;
  summaryReason: string;
  detailReason: string;
  contributingInputs: string[];
  validFrom: ZonedDateTime;
  validUntil: ZonedDateTime;
  priority: number;
  ruleId: string | null;
}

/** Short label for home/widget (no "Protocol:" prefix). */
export function displayTitle(r: Recommendation): string {
  const stripped = r.title.replace(/^Protocol: /, '').trim();
  return stripped.length > 0 ? stripped : r.title;
}

export interface PackCue {
  id: string;
  title: string;
  reason: string;
  context: string;
  evidenceLabel: string;
  contributingInputs: string[];
  active: boolean;
}

export interface NextWindowEvent {
  label: string;
  kind: 'opens' | 'closes';
  at: ZonedDateTime;
}

export interface PackDaySummary {
  enabled: boolean;
  disclaimer: string;
  active: PackCue[];
  upcoming: PackCue[];
  inputSnapshot: string[];
}

export enum ReminderAnchor {
  CIVIL_DAWN = 'CIVIL_DAWN',
  SUNRISE = 'SUNRISE',
  UVA_START = 'UVA_START',
  UVB_START = 'UVB_START',
  D_EFFECTIVE_START = 'D_EFFECTIVE_START',
  SOLAR_NOON = 'SOLAR_NOON',
  SUNSET = 'SUNSET',
  CIVIL_DUSK = 'CIVIL_DUSK',
  EATING_START = 'EATING_START',
  EATING_END = 'EATING_END',
  FOCUS_AM_START = 'FOCUS_AM_START',
  FOCUS_PM_START = 'FOCUS_PM_START',
  WORKOUT_AM_START = 'WORKOUT_AM_START',
  WORKOUT_PM_START = 'WORKOUT_PM_START',
  WIND_DOWN_START = 'WIND_DOWN_START',
  CUSTOM_TIME = 'CUSTOM_TIME',
}

export enum DeliveryType {
  NOTIFICATION = 'NOTIFICATION',
  ALARM = 'ALARM',
}

export interface RelativeReminder {
  id: string;
  label: string;
  anchor: ReminderAnchor;
  offsetMinutes: number;
  customMinuteOfDay: number | null;
  deliveryType: DeliveryType;
  enabled: boolean;
  vibrate: boolean;
  sound: boolean;
  soundUri: string | null;
}

export interface TimeWindow {
  label: string;
  start: ZonedDateTime;
  end: ZonedDateTime;
}

export interface CircadianWindows {
  eating: TimeWindow;
  focusMorning: TimeWindow;
  focusAfternoon: TimeWindow;
  workoutMorning: TimeWindow;
  workoutAfternoon: TimeWindow;
  windDown: TimeWindow;
  sleep: TimeWindow;
  fastingHours: number;
  eatingHours: number;
}

export interface SpectralWindows {
  uva: TimeWindow | null;
  uvb: TimeWindow | null;
  dEffective: TimeWindow | null;
}

export const clamp = (v: number, lo: number, hi: number) => Math.min(Math.max(v, lo), hi);
export const clampLo = (v: number, lo: number) => Math.max(v, lo);
export const clampHi = (v: number, hi: number) => Math.min(v, hi);
