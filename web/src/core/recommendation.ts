// Port of core/.../recommendation/RecommendationEngine.kt
import { DateTimeFormatter, Duration, ZonedDateTime } from './joda';
import {
  PolarState,
  SignalType,
  isPubliclyApproved,
  isStale,
  type CircadianWindows,
  type PackCue,
  type PackDaySummary,
  type ProtocolRule,
  type Recommendation,
  type SolarSnapshot,
  type SpectralWindows,
  type TimeWindow,
  type UserSignal,
  type WeatherSnapshot,
} from './models';

const clockFormat = DateTimeFormatter.ofPattern('HH:mm');

export class RecommendationEngine {
  visibleRules(rules: ProtocolRule[], allowUnreviewed: boolean): ProtocolRule[] {
    return rules.filter((rule) => (allowUnreviewed ? true : isPubliclyApproved(rule)));
  }

  next(
    now: ZonedDateTime,
    solar: SolarSnapshot,
    spectral: SpectralWindows,
    windows: CircadianWindows,
    weather: WeatherSnapshot | null,
    signals: UserSignal[],
    enabledProtocolRules: ProtocolRule[] = [],
  ): Recommendation {
    return enrich(
      this.computeNext(now, solar, spectral, windows, weather, signals, enabledProtocolRules),
    );
  }

  private computeNext(
    now: ZonedDateTime,
    solar: SolarSnapshot,
    _spectral: SpectralWindows,
    windows: CircadianWindows,
    weather: WeatherSnapshot | null,
    signals: UserSignal[],
    enabledProtocolRules: ProtocolRule[],
  ): Recommendation {
    const firstRule = enabledProtocolRules[0];
    if (firstRule) {
      const summary = firstRule.triggerDescription;
      const detail = `${firstRule.context && firstRule.context.length > 0 ? firstRule.context : firstRule.triggerDescription} Local solar timing and your logged signals decide when this cue shows up.`;
      return {
        id: `protocol-${firstRule.id}`,
        title: shortProtocolTitle(firstRule),
        reason: summary,
        summaryReason: summary,
        detailReason: detail,
        contributingInputs: [`Protocol ${firstRule.packVersion}`, firstRule.id],
        validFrom: now,
        validUntil: now.plusMinutes(30),
        priority: 80,
        ruleId: firstRule.id,
      };
    }

    const todaySignals = signalsToday(signals, now);
    const latest = (type: SignalType) => {
      for (let i = todaySignals.length - 1; i >= 0; i--) if (todaySignals[i].type === type) return todaySignals[i];
      return undefined;
    };

    const energy = latest(SignalType.ENERGY)?.numericValue;
    const mood = latest(SignalType.MOOD)?.numericValue;
    const focus = latest(SignalType.FOCUS)?.numericValue;
    const sleepiness = latest(SignalType.SLEEPINESS)?.numericValue;
    const lowPhysio = energy === 0.0 || mood === 0.0 || focus === 0.0;
    const daylight = isDaylight(now, solar);
    const outdoorFriendly = isOutdoorFriendly(weather);
    const exerciseLogged = latest(SignalType.FIRST_EXERCISE) != null;
    const mealLogged = latest(SignalType.FIRST_MEAL) != null;
    const elev = solar.position.elevationDegrees;
    const freshFeel = [
      latest(SignalType.MOOD),
      latest(SignalType.ENERGY),
      latest(SignalType.FOCUS),
      latest(SignalType.SLEEPINESS),
    ].some(
      (signal) =>
        signal != null &&
        Duration.between(signal.recordedAt, now.toInstant()).toMinutes() >= 0 &&
        Duration.between(signal.recordedAt, now.toInstant()).toMinutes() <= 20,
    );

    // Bed approaching within 2h
    const untilSleep = Duration.between(now, windows.sleep.start);
    if (!untilSleep.isNegative() && untilSleep.toMinutes() >= 1 && untilSleep.toMinutes() <= 120) {
      return {
        id: 'approach-sleep',
        title: `Head toward bed · ${windows.sleep.start.format(clockFormat)}`,
        reason: 'Recommended sleep window is within the next two hours.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: [`Sleep ${windows.sleep.start.format(clockFormat)}`, solarPhase(now, solar)],
        validFrom: now,
        validUntil: windows.sleep.start,
        priority: freshFeel ? 74 : 68,
        ruleId: null,
      };
    }

    if (lowPhysio && daylight && outdoorFriendly && !exerciseLogged && now.hour() >= 16 && now.hour() <= 19) {
      const workout = windows.workoutAfternoon;
      return {
        id: 'outdoor-workout-pm',
        title: 'Do an outdoor workout now',
        reason:
          'Low mood, energy, or focus in late-afternoon daylight favors outdoor movement while the sun is still available.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: [
          ...feelInputs(energy, mood, focus),
          solarPhase(now, solar),
          `Workout PM ${workout.start.format(clockFormat)}`,
        ],
        validFrom: now,
        validUntil: minZdt(workout.end.plusMinutes(30), solar.sunset ?? now.plusHours(2)),
        priority: 72,
        ruleId: null,
      };
    }

    if (lowPhysio && daylight && outdoorFriendly && now.hour() >= 12 && now.hour() <= 15) {
      return {
        id: 'outdoor-reset-midday',
        title: 'Get outside for a daylight reset',
        reason: 'A low midday check-in is best met with outdoor light and light movement.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: [...feelInputs(energy, mood, focus), solarPhase(now, solar)],
        validFrom: now,
        validUntil: now.plusMinutes(45),
        priority: 70,
        ruleId: null,
      };
    }

    if (sleepiness != null && sleepiness >= 2.0 && now.hour() >= 12 && now.hour() <= 15 && !outdoorFriendly) {
      return {
        id: 'brief-nap',
        title: 'Consider a short early-afternoon nap',
        reason: 'Higher sleepiness in early afternoon with limited outdoor light.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: ['Sleepiness: high', `Local time ${now.format(clockFormat)}`],
        validFrom: now,
        validUntil: now.plusMinutes(30),
        priority: 65,
        ruleId: null,
      };
    }
    if (sleepiness != null && sleepiness >= 2.0 && daylight) {
      return {
        id: 'light-reset',
        title: outdoorFriendly ? 'Take an outdoor daylight break' : 'Take a daylight break',
        reason: 'Higher sleepiness while daylight is available.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: ['Sleepiness check-in', solarPhase(now, solar)],
        validFrom: now,
        validUntil: now.plusMinutes(30),
        priority: 60,
        ruleId: null,
      };
    }

    const morningExposure = latest(SignalType.MORNING_LIGHT_EXPOSURE)?.numericValue;
    if (
      (morningExposure === 0.0 || (morningExposure == null && latest(SignalType.WAKE_TIME) != null)) &&
      now.isBefore(solar.solarNoon) &&
      daylight
    ) {
      const earlyVisible = elev > 0.0 && elev <= 10.0;
      return {
        id: 'morning-light',
        title: earlyVisible ? 'Outdoor morning light session' : 'Get outdoor morning light',
        reason: 'Morning outdoor light is the primary daily timing cue after waking.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: [
          morningExposure === 0.0 ? 'Morning light: no' : 'Wake logged',
          solarPhase(now, solar),
          `Elevation ${fmt0(elev)}°`,
        ],
        validFrom: now,
        validUntil: solar.solarNoon,
        priority: 58,
        ruleId: null,
      };
    }

    if ((energy === 0.0 || mood === 0.0) && daylight && elev > 10.0 && elev <= 35.0) {
      return {
        id: 'uva-outdoor',
        title: 'Short outdoor light session',
        reason: 'Low mood or energy during the UVA-rich elevation band favors time outdoors.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: [...feelInputs(energy, mood, null), `Elevation ${fmt0(elev)}°`],
        validFrom: now,
        validUntil: now.plusMinutes(30),
        priority: 56,
        ruleId: null,
      };
    }

    if ((energy === 0.0 || mood === 0.0) && daylight) {
      return {
        id: 'daylight-walk',
        title: 'Take a brief daylight walk',
        reason: 'A low energy or mood check-in can be answered with a simple outdoor reset.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: [...feelInputs(energy, mood, null), solarPhase(now, solar)],
        validFrom: now,
        validUntil: now.plusMinutes(30),
        priority: 54,
        ruleId: null,
      };
    }

    const activeFocus = [windows.focusMorning, windows.focusAfternoon].find(
      (w) => !now.isBefore(w.start) && now.isBefore(w.end),
    );
    if (focus === 0.0 && activeFocus != null) {
      return {
        id: 'focus-reset',
        title:
          daylight && outdoorFriendly
            ? 'Step outside briefly, then begin one focus task'
            : 'Reset briefly, then begin one focus task',
        reason: 'Low focus inside a projected focus window.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: ['Focus: low', activeFocus.label],
        validFrom: now,
        validUntil: activeFocus.end,
        priority: 52,
        ruleId: null,
      };
    }

    const sleptHours = latest(SignalType.SLEEP_DURATION)?.numericValue;
    if (sleptHours != null && sleptHours < 7.0 && !now.isBefore(windows.windDown.start.minusMinutes(60))) {
      return {
        id: 'protect-wind-down',
        title: "Keep tonight's wind-down window",
        reason: 'Shorter logged sleep and approaching wind-down.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: [`Sleep ${sleptHours} h`, `Wind-down ${windows.windDown.start.format(clockFormat)}`],
        validFrom: now,
        validUntil: windows.windDown.end,
        priority: 50,
        ruleId: null,
      };
    }

    if (!daylight && (sleepiness === 0.0 || focus === 2.0) && solar.sunset != null && now.isAfter(solar.sunset)) {
      return {
        id: 'evening-light-hygiene',
        title: 'Protect darkness for wind-down',
        reason: 'After sunset, reducing bright screen light supports the wind-down window.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: [solarPhase(now, solar), windows.windDown.label],
        validFrom: now,
        validUntil: windows.windDown.end.plusHours(2),
        priority: 48,
        ruleId: null,
      };
    }

    if (
      !exerciseLogged &&
      energy === 0.0 &&
      !now.isBefore(windows.workoutAfternoon.start.minusMinutes(30)) &&
      now.isBefore(windows.workoutAfternoon.end) &&
      daylight
    ) {
      return {
        id: 'prefer-pm-workout',
        title: 'Afternoon outdoor workout window is open',
        reason: 'With lower energy earlier, the afternoon solar window is the better training slot today.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: ['Energy: low', windows.workoutAfternoon.label],
        validFrom: now,
        validUntil: windows.workoutAfternoon.end,
        priority: 47,
        ruleId: null,
      };
    }

    const candidates: [TimeWindow, string][] = [];
    if (!mealLogged) candidates.push([windows.eating, 'Eating window']);
    candidates.push([windows.focusMorning, 'Morning focus']);
    if (!exerciseLogged) candidates.push([windows.workoutMorning, 'Morning workout']);
    candidates.push([windows.focusAfternoon, 'Afternoon focus']);
    if (!exerciseLogged) candidates.push([windows.workoutAfternoon, 'Afternoon workout']);
    candidates.push([windows.windDown, 'Wind-down']);
    candidates.push([windows.sleep, 'Sleep']);

    // Prefer feeling-driven Next when check-in is fresh (skip generic open-window default)
    const active =
      freshFeel && lowPhysio
        ? undefined
        : candidates.find(([window]) => !now.isBefore(window.start) && now.isBefore(window.end));

    if (freshFeel && lowPhysio && daylight) {
      return {
        id: 'fresh-checkin-outdoor',
        title: outdoorFriendly ? 'Get outside now' : 'Take a brief daylight break now',
        reason: 'Your latest check-in points to a simple outdoor reset right now.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: [...feelInputs(energy, mood, focus), solarPhase(now, solar)],
        validFrom: now,
        validUntil: now.plusMinutes(30),
        priority: 73,
        ruleId: null,
      };
    }
    if (freshFeel && sleepiness != null && sleepiness >= 2.0) {
      return {
        id: 'fresh-sleepiness',
        title: daylight && outdoorFriendly ? 'Outdoor light, then rest if needed' : 'Rest briefly if you can',
        reason: 'You just logged high sleepiness.',
        summaryReason: '',
        detailReason: '',
        contributingInputs: ['Sleepiness: high', solarPhase(now, solar)],
        validFrom: now,
        validUntil: now.plusMinutes(30),
        priority: 73,
        ruleId: null,
      };
    }
    if (active != null) {
      const [window] = active;
      return {
        id: `active-${window.label}`,
        title: windowTitle(window.label),
        reason: "This window is anchored to today's local solar timing.",
        summaryReason: '',
        detailReason: '',
        contributingInputs: [`Local ${solar.sunrise?.format(clockFormat) ?? 'solar day'}`],
        validFrom: window.start,
        validUntil: window.end,
        priority: 40,
        ruleId: null,
      };
    }

    const upcoming = candidates.filter(([w]) => !w.start.isBefore(now)).sort((a, b) => a[0].start.compareTo(b[0].start))[0];
    if (upcoming != null) {
      const [window, title] = upcoming;
      return {
        id: `next-${window.label}`,
        title: `${title} · ${window.start.format(clockFormat)}`,
        reason: "Projected from today's sunrise, solar noon, and sunset.",
        summaryReason: '',
        detailReason: '',
        contributingInputs: ['Solar timing', `${windows.fastingHours}:${windows.eatingHours} protocol`],
        validFrom: now,
        validUntil: window.start,
        priority: 20,
        ruleId: null,
      };
    }

    return {
      id: 'night-reset',
      title: 'Next: civil dawn tomorrow',
      reason: "Today's projected action windows have ended.",
      summaryReason: '',
      detailReason: '',
      contributingInputs: ['Local solar day'],
      validFrom: now,
      validUntil: solar.civilDawn?.plusDays(1) ?? now.plusHours(8),
      priority: 10,
      ruleId: null,
    };
  }

  activeProtocolRules(
    rules: ProtocolRule[],
    now: ZonedDateTime,
    solar: SolarSnapshot,
    windows: CircadianWindows,
    signals: UserSignal[],
  ): ProtocolRule[] {
    const ctx = new SignalContext(now, solar, windows, signals);
    return rules
      .filter((rule) => evaluateRule(rule, ctx) === RuleState.ACTIVE)
      .sort((a, b) => priorityHint(b) - priorityHint(a));
  }

  packSummary(
    enabled: boolean,
    rules: ProtocolRule[],
    now: ZonedDateTime,
    solar: SolarSnapshot,
    windows: CircadianWindows,
    signals: UserSignal[],
  ): PackDaySummary {
    if (!enabled) {
      return {
        enabled: false,
        disclaimer: 'Optional timing protocol',
        active: [],
        upcoming: [],
        inputSnapshot: inputSnapshot(now, solar, windows, signals),
      };
    }
    const ctx = new SignalContext(now, solar, windows, signals);
    const active: PackCue[] = [];
    const upcoming: PackCue[] = [];
    for (const rule of rules) {
      const state = evaluateRule(rule, ctx);
      if (state === RuleState.ACTIVE) active.push(toCue(rule, ctx, true));
      else if (state === RuleState.UPCOMING) upcoming.push(toCue(rule, ctx, false));
    }
    return {
      enabled: true,
      disclaimer: 'Optional timing protocol',
      active: active.sort(
        (a, b) => priorityHint(rules.find((r) => r.id === a.id)!) - priorityHint(rules.find((r) => r.id === b.id)!),
      ),
      upcoming,
      inputSnapshot: inputSnapshot(now, solar, windows, signals),
    };
  }
}

enum RuleState {
  ACTIVE,
  UPCOMING,
  INACTIVE,
}

class SignalContext {
  readonly today: UserSignal[];
  readonly wake: ZonedDateTime | undefined;
  readonly firstMeal: UserSignal | undefined;
  readonly exercise: UserSignal | undefined;
  readonly energy: number | null | undefined;
  readonly morningLight: number | null | undefined;
  readonly elev: number;
  readonly mealDelayMinutes: number | null;

  constructor(
    readonly now: ZonedDateTime,
    readonly solar: SolarSnapshot,
    readonly windows: CircadianWindows,
    readonly signals: UserSignal[],
  ) {
    this.today = signalsToday(signals, now);
    this.wake = this.latest(SignalType.WAKE_TIME)?.recordedAt.atZone(now.zone());
    this.firstMeal = this.latest(SignalType.FIRST_MEAL);
    this.exercise = this.latest(SignalType.FIRST_EXERCISE);
    this.energy = this.latest(SignalType.ENERGY)?.numericValue;
    this.morningLight = this.latest(SignalType.MORNING_LIGHT_EXPOSURE)?.numericValue;
    this.elev = solar.position.elevationDegrees;
    this.mealDelayMinutes =
      this.wake != null && this.firstMeal != null
        ? Duration.between(this.wake, this.firstMeal.recordedAt.atZone(now.zone())).toMinutes()
        : null;
  }

  latest(type: SignalType): UserSignal | undefined {
    for (let i = this.today.length - 1; i >= 0; i--) if (this.today[i].type === type) return this.today[i];
    return undefined;
  }
}

function evaluateRule(rule: ProtocolRule, ctx: SignalContext): RuleState {
  const now = ctx.now;
  switch (rule.id) {
    case 'KRUSE-001':
      if (
        ctx.wake != null &&
        ctx.firstMeal == null &&
        !now.isBefore(ctx.wake) &&
        now.isBefore(ctx.wake.plusMinutes(30))
      )
        return RuleState.ACTIVE;
      if (ctx.wake != null && ctx.firstMeal == null && now.isBefore(ctx.wake.plusMinutes(30)))
        return RuleState.UPCOMING;
      if (ctx.wake == null && now.hour() >= 5 && now.hour() <= 11) return RuleState.UPCOMING;
      return RuleState.INACTIVE;
    case 'KRUSE-002':
      if (
        ctx.firstMeal != null &&
        !now.isBefore(ctx.windows.eating.start) &&
        now.isBefore(ctx.windows.eating.start.plusMinutes(90))
      )
        return RuleState.ACTIVE;
      if (ctx.firstMeal == null && now.hour() >= 6 && now.hour() <= 12) return RuleState.UPCOMING;
      return RuleState.INACTIVE;
    case 'KRUSE-003':
      if (
        ctx.exercise == null &&
        (ctx.energy === 0.0 || now.hour() < 12 || (now.hour() >= 13 && now.hour() <= 18)) &&
        !now.isBefore(ctx.windows.workoutAfternoon.start.minusMinutes(90)) &&
        now.isBefore(ctx.windows.workoutAfternoon.end)
      )
        return RuleState.ACTIVE;
      if (ctx.exercise == null && now.isBefore(ctx.windows.workoutAfternoon.end)) return RuleState.UPCOMING;
      return RuleState.INACTIVE;
    case 'KRUSE-004':
      if (
        ctx.wake != null &&
        now.hour() >= 5 &&
        now.hour() <= 11 &&
        (ctx.energy === 0.0 ||
          ctx.latest(SignalType.SLEEPINESS)?.numericValue === 2.0 ||
          (now.hour() >= 6 && now.hour() <= 10))
      )
        return RuleState.ACTIVE;
      if (now.hour() >= 5 && now.hour() <= 11) return RuleState.UPCOMING;
      return RuleState.INACTIVE;
    case 'KRUSE-005': {
      const delayed = ctx.mealDelayMinutes != null && ctx.mealDelayMinutes > 60;
      // Mirrors Kotlin `10..3` (an empty IntRange): always false upstream.
      const shortDay = ctx.now.monthValue() >= 10 && ctx.now.monthValue() <= 3;
      if ((delayed || (shortDay && ctx.firstMeal != null)) && now.isBefore(ctx.windows.eating.end.plusHours(8)))
        return RuleState.ACTIVE;
      if (delayed || shortDay) return RuleState.UPCOMING;
      return RuleState.INACTIVE;
    }
    case 'KRUSE-006':
      if (
        ctx.morningLight !== 1.0 &&
        isDaylight(now, ctx.solar) &&
        now.isBefore(ctx.solar.solarNoon) &&
        ctx.elev >= 0.0 &&
        ctx.elev <= 15.0
      )
        return RuleState.ACTIVE;
      if (now.isBefore(ctx.solar.solarNoon) && ctx.morningLight !== 1.0) return RuleState.UPCOMING;
      return RuleState.INACTIVE;
    default:
      return RuleState.INACTIVE;
  }
}

function toCue(rule: ProtocolRule, ctx: SignalContext, active: boolean): PackCue {
  const inputs: string[] = [rule.id];
  if (ctx.wake) inputs.push(`Wake ${ctx.wake.format(clockFormat)}`);
  if (ctx.firstMeal) inputs.push('First meal logged');
  if (ctx.exercise) inputs.push('Exercise logged');
  if (ctx.energy != null) inputs.push('Energy signal');
  return {
    id: rule.id,
    title: shortProtocolTitle(rule),
    reason: rule.triggerDescription,
    context:
      rule.context && rule.context.length > 0
        ? rule.context
        : PROTOCOL_CONTEXT[rule.id] ??
          `${rule.triggerDescription} Timed from your solar day and today's logs.`,
    evidenceLabel: 'Optional protocol',
    contributingInputs: inputs,
    active,
  };
}

function enrich(rec: Recommendation): Recommendation {
  if (rec.id.startsWith('protocol-')) return rec;
  const pair = REASON_COPY[rec.id];
  if (pair != null) {
    return { ...rec, reason: pair[0], summaryReason: pair[0], detailReason: pair[1] };
  }
  return {
    ...rec,
    summaryReason: rec.reason,
    detailReason: `${rec.reason} Timing follows your local solar day and any check-ins you logged.`,
  };
}

function windowTitle(label: string): string {
  switch (label) {
    case 'Eating':
      return 'Eating window is open';
    case 'Focus AM':
    case 'Focus PM':
      return 'Use this focus window';
    case 'Workout AM':
    case 'Workout PM':
      return 'Workout window is open';
    default:
      return 'Begin winding down';
  }
}

function shortProtocolTitle(rule: ProtocolRule): string {
  switch (rule.id) {
    case 'KRUSE-001':
      return 'Eat after waking';
    case 'KRUSE-002':
      return 'Protein breakfast';
    case 'KRUSE-003':
      return 'Afternoon training';
    case 'KRUSE-004':
      return 'Cold face immersion';
    case 'KRUSE-005':
      return 'Later carbs lower';
    case 'KRUSE-006':
      return 'Dawn outdoor light';
    default: {
      const words = rule.actionDescription
        .replace(/^Protocol: /, '')
        .split(/\s+/)
        .slice(0, 4)
        .join(' ');
      return words.charAt(0).toUpperCase() + words.slice(1);
    }
  }
}

function inputSnapshot(
  now: ZonedDateTime,
  solar: SolarSnapshot,
  windows: CircadianWindows,
  signals: UserSignal[],
): string[] {
  const today = signalsToday(signals, now);
  const latest = (type: SignalType) => {
    for (let i = today.length - 1; i >= 0; i--) if (today[i].type === type) return today[i];
    return undefined;
  };
  const out: string[] = [];
  const wake = latest(SignalType.WAKE_TIME)?.recordedAt.atZone(now.zone());
  if (wake != null && solar.sunrise != null) {
    const delta = Duration.between(solar.sunrise, wake).toMinutes();
    if (delta < -20) out.push(`Woke before sunrise (${-delta} min)`);
    else if (delta > 20) out.push(`Woke after sunrise (+${delta} min)`);
    else out.push('Woke around sunrise');
  } else out.push('Wake not logged');
  const morningLight = latest(SignalType.MORNING_LIGHT_EXPOSURE)?.numericValue;
  if (morningLight === 1.0) out.push('Morning light: yes');
  else if (morningLight === 0.0) out.push('Morning light: no');
  else out.push('Morning light: —');
  out.push(latest(SignalType.FIRST_MEAL) != null ? 'First meal logged' : 'First meal: —');
  out.push(latest(SignalType.FIRST_EXERCISE) != null ? 'Exercise logged' : 'Exercise: —');
  for (const [type, label] of [
    [SignalType.MOOD, 'Mood'],
    [SignalType.ENERGY, 'Energy'],
    [SignalType.FOCUS, 'Focus'],
    [SignalType.SLEEPINESS, 'Sleepiness'],
  ] as const) {
    const text = latest(type)?.textValue;
    if (text != null) out.push(`${label}: ${text}`);
  }
  out.push(`Eating ${windows.fastingHours}:${windows.eatingHours}`);
  return out;
}

function priorityHint(rule: ProtocolRule): number {
  switch (rule.id) {
    case 'KRUSE-001':
      return 95;
    case 'KRUSE-006':
      return 92;
    case 'KRUSE-004':
      return 88;
    case 'KRUSE-003':
      return 85;
    case 'KRUSE-002':
      return 80;
    case 'KRUSE-005':
      return 70;
    default:
      return 50;
  }
}

function feelInputs(energy?: number | null, mood?: number | null, focus?: number | null): string[] {
  const out: string[] = [];
  if (energy === 0.0) out.push('Energy: low');
  if (mood === 0.0) out.push('Mood: low');
  if (focus === 0.0) out.push('Focus: low');
  return out;
}

function solarPhase(now: ZonedDateTime, solar: SolarSnapshot): string {
  if (solar.polarState === PolarState.POLAR_DAY) return 'Polar daylight';
  if (solar.polarState === PolarState.POLAR_NIGHT) return 'Polar night';
  if (solar.civilDawn != null && now.isBefore(solar.civilDawn)) return 'Night';
  if (solar.sunrise != null && now.isBefore(solar.sunrise)) return 'Civil dawn';
  if (solar.solarNoon.isAfter(now)) return 'Morning daylight';
  if (solar.sunset != null && now.isBefore(solar.sunset)) return 'Afternoon daylight';
  if (solar.civilDusk != null && now.isBefore(solar.civilDusk)) return 'Civil dusk';
  return 'Night';
}

export { solarPhase };

function isDaylight(now: ZonedDateTime, solar: SolarSnapshot): boolean {
  const sunrise = solar.sunrise;
  const sunset = solar.sunset;
  if (sunrise == null || sunset == null) return solar.polarState === PolarState.POLAR_DAY;
  return !now.isBefore(sunrise) && now.isBefore(sunset);
}

function isOutdoorFriendly(weather: WeatherSnapshot | null): boolean {
  if (weather == null || isStale(weather)) return true;
  const clouds = weather.cloudPercent;
  const code = weather.weatherCode;
  if (code == null) return clouds == null || clouds < 85;
  if (code >= 51) return false;
  return clouds == null || clouds < 90;
}

export function signalsToday(signals: UserSignal[], now: ZonedDateTime): UserSignal[] {
  return signals.filter((s) => s.recordedAt.atZone(now.zone()).toLocalDate().equals(now.toLocalDate()));
}

function minZdt(a: ZonedDateTime, b: ZonedDateTime): ZonedDateTime {
  return a.compareTo(b) <= 0 ? a : b;
}

function fmt0(v: number): string {
  return String(v >= 0 ? Math.round(v) : -Math.round(-v));
}

/** summary (2–3 sentences) to detail (longer context). */
const REASON_COPY: Record<string, [string, string]> = {
  'outdoor-workout-pm': [
    'Late afternoon is one of the strongest outdoor training windows on a solar day. Your energy or mood is low and daylight is still available—so move the workout outside now while the sun can still drive alertness and performance.',
    'The body often handles harder physical work better after the morning cortisol peak has settled and afternoon light is still strong. Outdoor training couples movement with the light signal that keeps peripheral clocks in step with the day. Your check-in pushed this ahead of a generic “window is open” cue. Finish before deep dusk so wind-down can still begin near sunset.',
  ],
  'outdoor-reset-midday': [
    'A low midday check-in is answered best with outdoor light and easy movement—not another hour indoors. Take a short daylight break while the sun is high.',
    'Around midday the eye still receives a powerful daytime light signal that supports alertness through the non-visual light pathway to the brain’s master clock. A walk or outdoor pause is usually enough to lift sluggish mood or focus without a long nap. If cloud or rain blocks outdoor light, use the brightest indoor spot you can, then get outside later when the sky opens.',
  ],
  'brief-nap': [
    'You logged high sleepiness in the early afternoon and outdoor light is limited. A short nap of about 10–30 minutes can clear sleep pressure without stealing tonight’s sleep.',
    'Early afternoon is a natural dip in alertness for many people. When daylight is weak, a brief nap is cleaner than stacking stimulants. Keep it short and not too late so the evening wind-down and night sleep still have room. If the sky clears, pair the nap with outdoor light afterward.',
  ],
  'light-reset': [
    'Sleepiness is high and daylight is still on the clock. Get outdoor light first—that is the fastest way to tell the brain it is daytime.',
    'Bright outdoor light is the main daily cue that sets the central clock and lifts alertness. A few minutes outside usually beats more indoor screen time or another coffee. Save deep rest for the solar night; use light now so tonight’s darkness can do its job.',
  ],
  'morning-light': [
    'Morning outdoor light is the strongest timing cue of the day. Get outside soon while the solar morning is still open and lock today’s rhythm.',
    'Light at the eyes after waking tells the master clock that the day has started. That signal cascades into hormone timing, focus windows, and how easily you sleep later. Prefer real outdoor light when you can—look toward the bright sky, not into the sun. Missing this window makes the rest of the day compass harder to hold.',
  ],
  'morning-light-default': [
    'You logged waking but not morning light. An outdoor morning session still sets the day better than waiting until noon.',
    'After wake, outdoor light is the main signal that daytime has begun. Even a short outdoor stretch before solar noon helps phase the day. Log morning light when you have done it so the compass stops nudging you.',
  ],
  'uva-outdoor': [
    'The sun is high enough for a richer outdoor light mix, and your check-in is low. A short outdoor session fits this part of the day.',
    'The app marks this band from solar elevation (a model of when UVA-rich light is more available), not from a spectrometer on your wrist. Brief outdoor time couples light exposure with movement. It describes timing availability—not a measured UV dose or a claim that you produced vitamin D.',
  ],
  'daylight-walk': [
    'Low energy or mood in daylight often lifts with a simple outdoor walk. Keep it short and outside if the weather allows.',
    'Daylight plus gentle movement is the default answer when a check-in is low and the sun is up. You do not need a long session—ten minutes of outdoor walking is enough to change state. If you cannot go out, use the brightest indoor light you have and try again at the next clear window.',
  ],
  'focus-reset': [
    'You are inside a projected focus window but logged low focus. Reset briefly—ideally with outdoor light—then start one clear task.',
    'Focus bands are drawn from local sunrise and solar noon so deep work sits on the brighter half of the day. Low focus inside that band usually means a short reset beats forcing the task. Step outside if you can, then return to a single priority until the window closes.',
  ],
  'protect-wind-down': [
    'Sleep was shorter and wind-down is approaching. Protect tonight’s wind-down so the sleep window can still open on time.',
    'Wind-down is anchored near sunset to bridge bright day into darker evening. Guarding that stretch—dimmer screens, fewer intense tasks—makes the planned bedtime easier to hit. Your shorter sleep log raises the value of that bridge tonight.',
  ],
  'evening-light-hygiene': [
    'The sun is down. Dim bright screens and indoor light so wind-down and overnight recovery can start.',
    'After sunset, strong indoor light—especially from screens—keeps the brain in daytime mode. Softening light now supports melatonin timing and makes sleep onset smoother. Match the compass: darkness after dusk is part of the day model, not an optional extra.',
  ],
  'prefer-pm-workout': [
    'Energy was low earlier and the afternoon outdoor workout window is open. Train now rather than forcing a morning session you already missed.',
    'When morning energy is weak, the afternoon solar band is usually the better place for harder work: light is still useful and the body is often more ready. Outdoor training doubles as a light cue. Log exercise when done so the compass stops offering the slot.',
  ],
  'approach-sleep': [
    'Your planned sleep window opens within two hours. Start winding down so you can be in bed near the time on the sleep bar.',
    'Bedtime is computed from your sleep schedule settings and preferred duration—often yoked to dawn or sunrise, or to a fixed lights-out. The last stretch before bed is when light hygiene and calmer activity matter most. Protect it so wake time stays aligned with the solar morning you chose.',
  ],
  'fresh-checkin-outdoor': [
    'Your latest check-in just changed the next step: get outside briefly if you can. Outdoor light and easy movement are the default answer in daylight.',
    'Fresh mood, energy, or focus inputs act as a switch on the day compass. During daylight the first response is almost always outdoor light plus light movement, because that pair updates both how you feel and the light signal to the clock. Come back inside once the reset is done.',
  ],
  'fresh-sleepiness': [
    'You just logged high sleepiness. Prefer outdoor light while daylight lasts; if you cannot, rest briefly and keep it short.',
    'A high sleepiness check-in should change the next action immediately. Daylight first when available; otherwise a short rest. Avoid long late naps so the evening sleep window still works.',
  ],
  'night-reset': [
    'Today’s action windows are closed. Keep the evening dark and quiet until civil dawn reopens the compass.',
    'Night is recovery time in the solar model. Bright screens push alertness later and fight the sleep bar you set. Let darkness hold until the next dawn and sunrise cues restart the day.',
  ],
};

const PROTOCOL_CONTEXT: Record<string, string> = {
  'KRUSE-001':
    'First food soon after waking is meant to yoke gut and metabolic timing to the solar morning after light has started the day. Log wake and first meal so the cue can appear when the window is real. Protein- and fat-forward breakfasts are the usual protocol style; adjust to what you actually eat.',
  'KRUSE-002':
    'A protein-forward first meal is a core Leptin-Reset style cue: denser morning protein supports satiety signaling and morning structure. The 50–75 g range is a protocol target to aim at, not a lab result. Use it when the first-meal window is open.',
  'KRUSE-003':
    'When morning energy is low or training is still open, the protocol prefers the afternoon solar workout band for outdoor work. That band sits on the day compass from local sunset-relative timing. You can still train earlier—this only changes the suggested next step.',
  'KRUSE-004':
    'Cold face immersion is an optional advanced morning step some people pair with wake and light. About ten minutes is the usual protocol length. Skip it whenever it does not feel right; the rest of the day compass still works without it.',
  'KRUSE-005':
    'If the first meal lands late or the season is short-day, the protocol may suggest holding carbohydrates later in the eating window. That is a timing heuristic for this pack when breakfast is delayed—not a label on your metabolism.',
  'KRUSE-006':
    'A short outdoor dawn session uses morning light as the master daily signal. Face the bright sky near the horizon without staring into the sun. A few minutes outside after sunrise is enough to mark the day as started.',
};
