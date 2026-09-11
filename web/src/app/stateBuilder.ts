// Port of ui/CircadianoStateBuilder.kt — headless rebuild of full UI state.
import { Duration, ZoneId, ZonedDateTime } from '../core/joda';
import type {
  CircadianWindows,
  LocationSnapshot,
  MarineSnapshot,
  NextWindowEvent,
  PackDaySummary,
  ProtocolRule,
  Recommendation,
  SolarSnapshot,
  SpectralWindows,
  TimedValue,
  TimeWindow,
  UserSignal,
  WeatherSnapshot,
} from '../core/models';
import { SignalType, isStale } from '../core/models';
import { nextWindowEvent } from '../core/nextWindow';
import { CircadianPlanner, type FastingProtocol } from '../core/planner';
import { RecommendationEngine } from '../core/recommendation';
import { nextWake } from '../core/reminders';
import { SolarCalculator } from '../core/solar';
import { timezoneFallbackCurrent } from '../core/timezone';
import type { AppPreferences } from '../data/preferences';

export interface CircadianoState {
  now: ZonedDateTime;
  location: LocationSnapshot;
  solar: SolarSnapshot;
  spectral: SpectralWindows;
  windows: CircadianWindows;
  weather: WeatherSnapshot | null;
  marine: MarineSnapshot | null;
  signals: UserSignal[];
  recommendation: Recommendation | null;
  nextWindowEvent: NextWindowEvent | null;
  preferences: AppPreferences;
  protocolRules: ProtocolRule[];
  packSummary: PackDaySummary;
  nextWakeAt: ZonedDateTime | null;
  nextTransitionAt: ZonedDateTime | null;
}

export function buildCircadianoState(
  preferences: AppPreferences,
  signals: UserSignal[],
  weather: WeatherSnapshot | null,
  marine: MarineSnapshot | null,
  protocolRules: ProtocolRule[],
  allowUnreviewedProtocol: boolean,
  locationOverride: LocationSnapshot | null = null,
): CircadianoState {
  const location = locationOverride ?? preferences.savedLocation ?? timezoneFallbackCurrent();
  const zone = ZoneId.of(location.timeZoneId);
  const now = ZonedDateTime.now(zone);
  const calculator = new SolarCalculator();
  const planner = new CircadianPlanner(calculator);
  const recommendations = new RecommendationEngine();
  const solar = calculator.calculate(now.toLocalDate(), location, now.toInstant());
  const baseSpectral = planner.spectralWindows(solar, location);
  const spectral: SpectralWindows = {
    ...baseSpectral,
    dEffective: intersectWithForecastUvi(baseSpectral.dEffective, weather, 3.0),
  };
  const zoneSignals = signals;
  const firstMeal =
    [...zoneSignals]
      .reverse()
      .find(
        (s) => s.type === SignalType.FIRST_MEAL && s.recordedAt.atZone(zone).toLocalDate().equals(now.toLocalDate()),
      )?.recordedAt.atZone(zone) ?? null;
  let protocol: FastingProtocol;
  try {
    protocol = { fastingHours: preferences.fastingHours, eatingHours: preferences.eatingHours };
    if (protocol.fastingHours + protocol.eatingHours !== 24) throw new Error('invalid');
  } catch {
    protocol = { fastingHours: 18, eatingHours: 6 };
  }
  const windows = planner.plan(
    solar,
    protocol,
    firstMeal,
    preferences.preferredSleepHours,
    preferences.sleepScheduleMode,
    preferences.sleepWakeOffsetMinutes,
    preferences.fixedBedMinuteOfDay,
    preferences.firstMealOffsetMinutesAfterSunrise,
  );
  const visible = recommendations.visibleRules(protocolRules, allowUnreviewedProtocol);
  const activeProtocolRules = preferences.protocolOptIn
    ? recommendations.activeProtocolRules(visible, now, solar, windows, zoneSignals)
    : [];
  const recommendation = preferences.recommendedActionsEnabled
    ? recommendations.next(now, solar, spectral, windows, weather, zoneSignals, activeProtocolRules)
    : null;
  const packSummary = recommendations.packSummary(
    preferences.protocolOptIn,
    visible,
    now,
    solar,
    windows,
    zoneSignals,
  );
  const nextWindow = nextWindowEvent(now, windows, spectral);
  const nextWakeAt = nextWake(now, (date) =>
    planner.plan(
      calculator.calculate(date, location, now.toInstant()),
      protocol,
      null,
      preferences.preferredSleepHours,
      preferences.sleepScheduleMode,
      preferences.sleepWakeOffsetMinutes,
      preferences.fixedBedMinuteOfDay,
      preferences.firstMealOffsetMinutesAfterSunrise,
    ),
  );
  const transitions: ZonedDateTime[] = [];
  if (solar.civilDawn) transitions.push(solar.civilDawn);
  if (solar.sunrise) transitions.push(solar.sunrise);
  transitions.push(solar.solarNoon);
  if (solar.sunset) transitions.push(solar.sunset);
  if (solar.civilDusk) transitions.push(solar.civilDusk);
  if (spectral.uva) transitions.push(spectral.uva.start);
  if (spectral.uvb) transitions.push(spectral.uvb.start);
  if (spectral.dEffective) transitions.push(spectral.dEffective.start);
  const nextTransitionAt = transitions.filter((t) => t.isAfter(now)).sort((a, b) => a.compareTo(b))[0] ?? null;

  return {
    now,
    location,
    solar,
    spectral,
    windows,
    weather,
    marine,
    signals: zoneSignals,
    recommendation,
    nextWindowEvent: nextWindow,
    preferences,
    protocolRules: visible,
    packSummary,
    nextWakeAt,
    nextTransitionAt,
  };
}

function intersectWithForecastUvi(
  base: TimeWindow | null,
  forecast: WeatherSnapshot | null,
  minimum: number,
): TimeWindow | null {
  if (base === null || forecast === null || isStale(forecast) || forecast.hourlyUvi.length === 0) return base;
  const values = forecast.hourlyUvi
    .filter((v) => v.at.toLocalDate().equals(base.start.toLocalDate()))
    .sort((a, b) => a.at.compareTo(b.at));
  if (values.length === 0) return base;
  if (!values.some((v) => v.value >= minimum)) return null;
  const rising = zipWithNext(values).find(([before, after]) => before.value < minimum && after.value >= minimum);
  const startCandidate = rising
    ? interpolateThreshold(rising[0], rising[1], minimum)
    : values.find((v) => v.value >= minimum)!.at;
  const falling = [...zipWithNext(values)]
    .reverse()
    .find(([before, after]) => before.value >= minimum && after.value < minimum);
  const endCandidate = falling
    ? interpolateThreshold(falling[0], falling[1], minimum)
    : values
        .filter((v) => v.value >= minimum)
        .at(-1)!
        .at.plusHours(1);
  const start = startCandidate.isAfter(base.start) ? startCandidate : base.start;
  const end = endCandidate.isBefore(base.end) ? endCandidate : base.end;
  return start.isBefore(end) ? { ...base, start, end } : null;
}

function zipWithNext<T>(arr: T[]): [T, T][] {
  const out: [T, T][] = [];
  for (let i = 0; i + 1 < arr.length; i++) out.push([arr[i], arr[i + 1]]);
  return out;
}

function interpolateThreshold(before: TimedValue, after: TimedValue, threshold: number): ZonedDateTime {
  const difference = after.value - before.value;
  if (difference === 0.0) return after.at;
  const fraction = Math.min(Math.max((threshold - before.value) / difference, 0.0), 1.0);
  const seconds = Duration.between(before.at, after.at).seconds();
  return before.at
    .plusSeconds(Math.trunc(seconds * fraction))
    .withSecond(0)
    .withNano(0);
}
