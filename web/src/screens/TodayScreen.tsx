// Port of screens/TodayScreen.kt — the home screen.
import { useEffect, useRef, useState } from 'react';
import {
  ChevronDown,
  ChevronRight,
  ChevronUp,
  Cloud,
  MapPin,
  Plus,
  Settings as SettingsIcon,
} from 'lucide-react';
import { Duration, Instant, ZonedDateTime } from '../core/joda';
import { LocationSource, PolarState, SignalType } from '../core/models';
import { displayTitle, currentUvi, isStale, peakUvi } from '../core/models';
import { moonPhaseName } from '../core/moon';
import { useAppStore } from '../app/store';
import {
  coastAvailable,
  nextMeaningfulTransition,
  nextSolarTransition,
  needsMorningCheckIn,
  phaseName,
} from '../app/derived';
import {
  aqiColor,
  clock,
  formatHms,
  fullDate,
  minuteFraction,
  oneDecimal,
  weatherHeaderLine,
  windowEnd,
  windowStart,
} from '../app/format';
import { MorningCheckInSheet, SignalSheet } from '../components/signals';
import { CoastPanelBody } from '../components/coast';
import { RhythmRow, cssVar, useTick, withAlpha } from '../components/common';

export function TodayScreen({
  onDayDetails,
  onFasting,
  onCoast,
  onLocation,
  onOpenSettings,
}: {
  onDayDetails: () => void;
  onFasting: () => void;
  onCoast: () => void;
  onLocation: () => void;
  onOpenSettings: () => void;
}) {
  const state = useAppStore();
  const [showSignals, setShowSignals] = useState(false);
  const [signalSavedNotice, setSignalSavedNotice] = useState<string | null>(null);
  const forceOpen = state.openSignalSheetRequest;

  useEffect(() => {
    if (forceOpen) {
      setShowSignals(true);
      state.clearSignalSheetRequest();
    }
  }, [forceOpen, state]);

  useEffect(() => {
    if (
      state.preferencesLoaded &&
      needsMorningCheckIn(state.preferencesLoaded, state.preferences, state.now) &&
      !forceOpen &&
      !showSignals
    ) {
      state.offerMorningCheckInIfNeeded();
    }
  }, [state.preferencesLoaded, state.preferences.lastMorningCheckInDate, state.now.toLocalDate().toString()]);

  useEffect(() => {
    if (signalSavedNotice === null) return;
    const id = setTimeout(() => setSignalSavedNotice(null), 2200);
    return () => clearTimeout(id);
  }, [signalSavedNotice]);

  const todaySignals = state.signals.filter((s) =>
    s.recordedAt.atZone(state.now.zone()).toLocalDate().equals(state.now.toLocalDate()),
  );
  const hasTodaySignal = todaySignals.length > 0;

  return (
    <div className="screen" style={{ padding: 0 }}>
      <SolarHero onLocation={onLocation} onRefresh={() => void state.refreshForecast()} />
      <div className="list-gap" style={{ padding: '9px 16px' }}>
        <NextActionCard onDayDetails={onDayDetails} />
        <SpectralBlock />
        <RhythmBlock onDayDetails={onDayDetails} />
        <HomeEatingCard onOpen={onFasting} />
        {coastAvailable(state.marine) && state.marine ? (
          <Card className="card-clickable" onClick={onCoast} noPad>
            <CoastPanelBody marine={state.marine} solar={state.solar} now={state.now} detailsLabel="Details" />
          </Card>
        ) : null}
        <HomeFastingCard onOpenFasting={onFasting} />
        <WakeAlarmCard onOpenSettings={onOpenSettings} />
        {signalSavedNotice ? (
          <div className="t-label-md acc-tertiary center" style={{ width: '100%' }}>
            {signalSavedNotice}
          </div>
        ) : null}
        <button
          className={`btn btn-block ${hasTodaySignal ? 'btn-outline' : 'btn-tonal'}`}
          onClick={() => {
            if ('vibrate' in navigator) navigator.vibrate(15);
            setShowSignals(true);
          }}
        >
          <Plus size={18} />
          Add signal
        </button>
        <Card className="card-clickable" onClick={onOpenSettings}>
          <div className="row">
            <SettingsIcon size={20} className="acc-primary" />
            <span className="t-title-md grow" style={{ paddingLeft: 10 }}>
              Settings
            </span>
            <ChevronRight size={18} className="dim" />
          </div>
        </Card>
      </div>
      {state.showMorningCheckIn ? (
        <MorningCheckInSheet
          state={state}
          onLog={(t, n, x, at) => void state.logSignal(t, n, x, at)}
          onComplete={state.completeMorningCheckIn}
          onSkip={state.skipMorningCheckIn}
        />
      ) : null}
      {showSignals ? (
        <SignalSheet
          now={state.now}
          mealAlreadyLogged={todaySignals.some((s) => s.type === SignalType.FIRST_MEAL)}
          exerciseAlreadyLogged={todaySignals.some((s) => s.type === SignalType.FIRST_EXERCISE)}
          onDismiss={() => setShowSignals(false)}
          onLog={(t, n, x, at) => void state.logSignal(t, n, x, at)}
          onFinished={() => {
            setSignalSavedNotice(
              state.recommendation ? `Next · ${displayTitle(state.recommendation)}` : 'Saved · updates Next',
            );
          }}
        />
      ) : null}
    </div>
  );
}

function Card({
  children,
  className = '',
  onClick,
  noPad,
}: {
  children: React.ReactNode;
  className?: string;
  onClick?: () => void;
  noPad?: boolean;
}) {
  return (
    <div
      className={`card ${onClick ? 'card-clickable' : ''} ${className}`}
      style={noPad ? { padding: 0 } : undefined}
      onClick={onClick}
    >
      {children}
    </div>
  );
}

function locationStatus(source: LocationSource): string {
  switch (source) {
    case LocationSource.TIMEZONE_ESTIMATE:
      return 'Estimated region';
    case LocationSource.DEVICE_APPROXIMATE:
      return 'Approximate location';
    case LocationSource.DEVICE_PRECISE:
      return 'Precise location';
    case LocationSource.SAVED_PLACE:
      return 'Saved place';
  }
}

function SolarHero({ onLocation, onRefresh }: { onLocation: () => void; onRefresh: () => void }) {
  const state = useAppStore();
  const heroText = 'var(--hero-text)';
  const next = nextMeaningfulTransition(state);
  const phase = phaseName(state);
  const isNight = phase === 'Night' || phase === 'Polar night';
  return (
    <div style={{ position: 'relative', height: 210, background: 'var(--hero-bg)', overflow: 'hidden' }}>
      <img
        src={`${import.meta.env.BASE_URL}hero-sunrise.jpg`}
        alt=""
        style={{ position: 'absolute', inset: 0, width: '100%', height: '100%', objectFit: 'cover' }}
      />
      <div style={{ position: 'absolute', inset: 0, background: 'var(--hero-scrim)' }} />
      <div
        style={{
          position: 'relative',
          height: '100%',
          display: 'flex',
          flexDirection: 'column',
          padding: `calc(6px + env(safe-area-inset-top)) 14px 7px`,
          color: heroText,
        }}
      >
        <div className="row">
          <MapPin size={16} />
          <div style={{ width: 4 }} />
          <div className="grow" style={{ cursor: 'pointer' }} onClick={onLocation}>
            <div className="t-title-md ellipsize">{state.location.displayName}</div>
            <div className="t-label-sm" style={{ opacity: 0.72 }}>
              {locationStatus(state.location.source)}
            </div>
          </div>
        </div>
        <div style={{ height: 8 }} />
        <div className="t-label-md ellipsize" style={{ opacity: 0.78 }}>
          {fullDate(state.now)}
        </div>
        <div className="t-headline-lg">{phase}</div>
        <div className="row" style={{ cursor: 'pointer', padding: '2px 0' }} onClick={onRefresh}>
          <Cloud size={14} />
          <div style={{ width: 5 }} />
          <span className="t-body-sm ellipsize" style={{ opacity: 0.88 }}>
            {weatherHeaderLine(state.weather, state.weatherLoading, state.now)}
          </span>
        </div>
        <div
          className="t-body-sm"
          style={{
            opacity: 0.88,
            color: next && next[0].includes('UV') ? 'var(--tertiary)' : undefined,
          }}
        >
          {next !== null
            ? `Next · ${next[0]} ${clock(next[1])}`
            : isNight
              ? moonPhaseName(state.now.toLocalDate())
              : 'Solar day complete'}
        </div>
        {state.weather?.airQualityIndex != null ? (
          <div style={{ marginTop: 4 }}>
            <span
              className="t-label-sm"
              style={{
                display: 'inline-flex',
                alignItems: 'center',
                gap: 5,
                background: aqiColor(state.weather.airQualityIndex, state.weather.airQualityScale),
                borderRadius: 999,
                padding: '3px 8px',
                color: '#fff',
                fontWeight: 600,
              }}
            >
              <span
                style={{ width: 7, height: 7, borderRadius: '50%', background: 'rgba(255,255,255,0.9)' }}
              />
              AQI {state.weather.airQualityIndex}
            </span>
          </div>
        ) : null}
        <div className="grow" />
        <SolarRail />
      </div>
    </div>
  );
}

function SolarRail() {
  const state = useAppStore();
  const ref = useRef<HTMLCanvasElement>(null);
  const events: [string, ZonedDateTime][] = [
    ...(state.solar.civilDawn ? ([['Dawn', state.solar.civilDawn]] as [string, ZonedDateTime][]) : []),
    ...(state.solar.sunrise ? ([['Sunrise', state.solar.sunrise]] as [string, ZonedDateTime][]) : []),
    ['Noon', state.solar.solarNoon],
    ...(state.solar.sunset ? ([['Sunset', state.solar.sunset]] as [string, ZonedDateTime][]) : []),
    ...(state.solar.civilDusk ? ([['Dusk', state.solar.civilDusk]] as [string, ZonedDateTime][]) : []),
  ];

  useEffect(() => {
    if (events.length < 2) return;
    const canvas = ref.current;
    if (!canvas) return;
    const dpr = window.devicePixelRatio || 1;
    const w = canvas.clientWidth;
    const h = canvas.clientHeight;
    canvas.width = w * dpr;
    canvas.height = h * dpr;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.scale(dpr, dpr);
    const railColor = cssVar('--hero-rail');
    const labelColor = cssVar('--hero-text');
    const y = h * 0.5;
    const start = events[0][1];
    const end = events[events.length - 1][1];
    const total = Math.max(Duration.between(start, end).toMinutes(), 1);
    ctx.strokeStyle = railColor;
    ctx.globalAlpha = 0.78;
    ctx.lineWidth = 2;
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.moveTo(7, y);
    ctx.lineTo(w - 7, y);
    ctx.stroke();
    ctx.globalAlpha = 1;
    for (const [, time] of events) {
      const fraction = Math.min(Math.max(Duration.between(start, time).toMinutes() / total, 0), 1);
      ctx.fillStyle = railColor;
      ctx.beginPath();
      ctx.arc(7 + fraction * (w - 14), y, 3.2, 0, Math.PI * 2);
      ctx.fill();
    }
    const nowFraction = Math.min(Math.max(Duration.between(start, state.now).toMinutes() / total, 0), 1);
    const x = 7 + nowFraction * (w - 14);
    ctx.strokeStyle = labelColor;
    ctx.lineWidth = 2;
    ctx.beginPath();
    ctx.arc(x, y, 6, 0, Math.PI * 2);
    ctx.stroke();
    ctx.fillStyle = railColor;
    ctx.beginPath();
    ctx.arc(x, y, 2, 0, Math.PI * 2);
    ctx.fill();
  });

  if (events.length < 2) {
    const label = state.solar.polarState
      .replace(/_/g, ' ')
      .toLowerCase()
      .replace(/^./, (c) => c.toUpperCase());
    return (
      <div className="center" style={{ width: '100%' }}>
        <div className="t-title-md">{label}</div>
        <div className="t-label-sm" style={{ opacity: 0.8 }}>
          {state.solar.polarState === PolarState.POLAR_DAY
            ? '24 h daylight • no sunrise or sunset today'
            : '0 h daylight • no sunrise or sunset today'}
        </div>
      </div>
    );
  }
  const daylightMinutes = state.solar.dayLength.toMinutes();
  return (
    <div style={{ width: '100%' }}>
      <canvas ref={ref} className="rail" style={{ height: 24 }} aria-label="Solar timeline" />
      <div className="row" style={{ justifyContent: 'space-between' }}>
        {events.map(([label, time]) => (
          <div key={label} className="center">
            <div style={{ fontSize: 8, lineHeight: '9px', opacity: 0.76 }}>{label}</div>
            <div style={{ fontSize: 9, lineHeight: '10px', fontWeight: 600 }}>{clock(time)}</div>
          </div>
        ))}
      </div>
      <div className="t-label-sm center" style={{ opacity: 0.82, marginTop: 2, width: '100%' }}>
        Daylight {Math.trunc(daylightMinutes / 60)} h {daylightMinutes % 60} min
      </div>
    </div>
  );
}

function NextActionCard({ onDayDetails }: { onDayDetails: () => void }) {
  const state = useAppStore();
  const [expanded, setExpanded] = useState(false);
  useTick(1000);
  const title = state.recommendation
    ? displayTitle(state.recommendation)
    : nextSolarTransition(state)
      ? `${nextSolarTransition(state)![0]} at ${clock(nextSolarTransition(state)![1])}`
      : "Tomorrow's solar day";
  const summary =
    state.recommendation?.summaryReason ??
    "Projected from today's local solar timing. Open Day details for the full breakdown.";
  const event = state.nextWindowEvent;
  let countdownText: string | null = null;
  if (event) {
    const remaining = Duration.between(
      Instant.ofEpochMilli(Date.now()).atZone(state.now.zone()),
      event.at,
    );
    const clamped = remaining.isNegative() ? Duration.ZERO : remaining;
    const mins = clamped.toMinutes();
    countdownText =
      mins >= 60
        ? `${Math.trunc(mins / 60)}h ${mins % 60}m · ${event.label.toLowerCase()} ${event.kind}`
        : `${mins} min · ${event.label.toLowerCase()} ${event.kind}`;
  }
  return (
    <div className="card card-tertiary">
      <div className="row">
        <div className="grow" style={{ cursor: 'pointer' }} onClick={() => setExpanded(!expanded)}>
          <div className="t-label-sm acc-tertiary">NEXT</div>
          <div className="t-title-md">{title}</div>
        </div>
        <button
          className="icon-btn acc-tertiary"
          onClick={() => setExpanded(!expanded)}
          aria-label={expanded ? 'Collapse why' : 'Expand why'}
        >
          {expanded ? <ChevronUp size={20} /> : <ChevronDown size={20} />}
        </button>
        <button className="icon-btn acc-tertiary" onClick={onDayDetails} aria-label="Day details">
          <ChevronRight size={20} />
        </button>
      </div>
      {countdownText ? (
        <>
          <hr className="divider" style={{ marginTop: 8, opacity: 0.5 }} />
          <div className="row" style={{ paddingTop: 8 }}>
            <span className="t-label-sm" style={{ opacity: 0.7 }}>
              NEXT WINDOW
            </span>
            <span className="grow" />
            <span className="t-label-lg ellipsize">{countdownText}</span>
          </div>
        </>
      ) : null}
      {expanded ? (
        <>
          <div className="t-body-sm" style={{ marginTop: 6 }}>
            {summary}
          </div>
          {state.recommendation && state.recommendation.contributingInputs.length > 0 ? (
            <div className="t-label-sm" style={{ marginTop: 4, opacity: 0.8 }}>
              {state.recommendation.contributingInputs.join(' · ')}
            </div>
          ) : null}
        </>
      ) : null}
    </div>
  );
}

function SpectralCell({
  label,
  main,
  detail,
  color,
}: {
  label: string;
  main: string;
  detail: string;
  color: string;
}) {
  return (
    <div style={{ flex: 1, minWidth: 0 }}>
      <div style={{ width: 22, height: 3, borderRadius: 99, background: color }} />
      <div style={{ height: 4 }} />
      <div className="t-label-sm dim ellipsize">{label}</div>
      <div className="t-title-md ellipsize">{main}</div>
      <div className="t-label-sm dim" style={{ minHeight: 28 }}>
        {detail}
      </div>
    </div>
  );
}

function SpectralBlock() {
  const state = useAppStore();
  const w = state.weather;
  const peak = w ? peakUvi(w) : null;
  return (
    <div className="card">
      <div className="row">
        <span className="t-label-sm dim">LIGHT WINDOWS</span>
        <span className="grow" />
        <span className="t-label-sm acc-tertiary">MODELED</span>
      </div>
      <div style={{ height: 7 }} />
      <div className="row" style={{ gap: 4 }}>
        <SpectralCell
          label="UV INDEX"
          main={w && currentUvi(w) !== null ? oneDecimal(currentUvi(w)!) : '—'}
          detail={
            peak
              ? `${w && isStale(w) ? 'cached · ' : ''}peak ${oneDecimal(peak.value)} · ${clock(peak.at)}`
              : 'forecast offline'
          }
          color="var(--violet)"
        />
        <SpectralCell
          label="UVA"
          main={windowStart(state.spectral.uva)}
          detail={windowEnd(state.spectral.uva)}
          color="var(--tertiary)"
        />
        <SpectralCell
          label="UVB"
          main={windowStart(state.spectral.uvb)}
          detail={windowEnd(state.spectral.uvb)}
          color="var(--tertiary)"
        />
        <SpectralCell
          label="VIT D UV"
          main={windowStart(state.spectral.dEffective)}
          detail={windowEnd(state.spectral.dEffective)}
          color="var(--tertiary)"
        />
      </div>
    </div>
  );
}

function sleepCountdownTag(now: ZonedDateTime, bed: ZonedDateTime): string | null {
  const until = Duration.between(now, bed);
  if (until.isNegative() || until.isZero()) return `Bed ${clock(bed)}`;
  if (until.toMinutes() > 120) return `Bed ${clock(bed)}`;
  const mins = until.toMinutes();
  const h = Math.trunc(mins / 60);
  const m = mins % 60;
  return h > 0 ? `${h}h ${m}m till sleep` : `${m} min till sleep`;
}

function RhythmBlock({ onDayDetails }: { onDayDetails: () => void }) {
  const state = useAppStore();
  return (
    <div className="card" style={{ padding: '8px 11px' }}>
      <div className="row">
        <span className="t-label-sm dim">TODAY'S RHYTHMS</span>
        <span className="grow" />
        <button className="btn btn-text" style={{ minHeight: 36 }} onClick={onDayDetails}>
          <span className="t-label-sm">Day details</span>
        </button>
      </div>
      {state.spectral.dEffective ? (
        <RhythmRow
          label="Vit D"
          windows={[{ ...state.spectral.dEffective, label: 'Vit D' }]}
          color="var(--rhythm-vitd)"
          now={state.now}
          onClick={onDayDetails}
        />
      ) : (
        <RhythmRow
          label="Vit D"
          windows={[]}
          color="var(--rhythm-vitd)"
          now={state.now}
          tag="not today"
          onClick={onDayDetails}
        />
      )}
      <RhythmRow
        label="Eating"
        windows={[state.windows.eating]}
        color="var(--rhythm-eating)"
        now={state.now}
        onClick={onDayDetails}
      />
      <RhythmRow
        label="Focus"
        windows={[state.windows.focusMorning, state.windows.focusAfternoon]}
        color="var(--rhythm-focus)"
        now={state.now}
        onClick={onDayDetails}
      />
      <RhythmRow
        label="Workout"
        windows={[state.windows.workoutMorning, state.windows.workoutAfternoon]}
        color="var(--rhythm-workout)"
        now={state.now}
        onClick={onDayDetails}
      />
      <RhythmRow
        label="Wind-down"
        windows={[state.windows.windDown]}
        color="var(--rhythm-winddown)"
        now={state.now}
        onClick={onDayDetails}
      />
      <RhythmRow
        label="Sleep"
        windows={[state.windows.sleep]}
        color="var(--rhythm-sleep)"
        now={state.now}
        tag={sleepCountdownTag(state.now, state.windows.sleep.start)}
        onClick={onDayDetails}
      />
    </div>
  );
}

function HomeEatingCard({ onOpen }: { onOpen: () => void }) {
  const state = useAppStore();
  const ref = useRef<HTMLCanvasElement>(null);
  const eating = state.windows.eating;
  useEffect(() => {
    const canvas = ref.current;
    if (!canvas) return;
    const dpr = window.devicePixelRatio || 1;
    const w = canvas.clientWidth;
    const h = canvas.clientHeight;
    canvas.width = w * dpr;
    canvas.height = h * dpr;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.scale(dpr, dpr);
    const y = h / 2;
    ctx.strokeStyle = withAlpha(cssVar('--outline'), 0.28);
    ctx.lineWidth = 2;
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.moveTo(0, y);
    ctx.lineTo(w, y);
    ctx.stroke();
    const start = minuteFraction(eating.start);
    const end = minuteFraction(eating.end);
    ctx.strokeStyle = 'rgba(95,168,106,0.9)';
    ctx.lineWidth = 7;
    ctx.beginPath();
    if (end >= start) {
      ctx.moveTo(w * start, y);
      ctx.lineTo(w * end, y);
    } else {
      ctx.moveTo(w * start, y);
      ctx.lineTo(w, y);
      ctx.moveTo(0, y);
      ctx.lineTo(w * end, y);
    }
    ctx.stroke();
    const marker = minuteFraction(state.now);
    ctx.strokeStyle = cssVar('--on-surface');
    ctx.lineWidth = 1;
    ctx.beginPath();
    ctx.moveTo(w * marker, 0);
    ctx.lineTo(w * marker, h);
    ctx.stroke();
  });
  return (
    <Card className="card-clickable" onClick={onOpen}>
      <div className="t-label-sm dim">EATING WINDOW</div>
      <div className="t-title-md" style={{ marginTop: 2 }}>
        First meal {clock(eating.start)}
      </div>
      <div className="t-body-sm dim">
        Eating until {clock(eating.end)} · {state.windows.eatingHours} h
      </div>
      <canvas ref={ref} className="rail" style={{ height: 18, marginTop: 8 }} />
    </Card>
  );
}

function HomeFastingCard({ onOpenFasting }: { onOpenFasting: () => void }) {
  const state = useAppStore();
  useTick(1000);
  const started = state.preferences.fastingStartedAt;
  const target = Duration.ofHours(state.preferences.fastingHours);
  const elapsed = started
    ? (() => {
        const d = Duration.between(started, Instant.now());
        return d.isNegative() ? Duration.ZERO : d;
      })()
    : null;
  const remaining = elapsed ? (target.minus(elapsed).isNegative() ? Duration.ZERO : target.minus(elapsed)) : null;
  const done = remaining !== null && remaining.isZero();
  return (
    <Card>
      <div className="row">
        <div className="grow" style={{ cursor: 'pointer' }} onClick={onOpenFasting}>
          <div className="t-label-sm dim">FASTING TIMER</div>
          <div className="t-title-md">
            {state.preferences.fastingHours}:{state.preferences.eatingHours}
          </div>
        </div>
        {started === null ? (
          <button className="btn" style={{ height: 48 }} onClick={() => state.setFastingStarted(Instant.now())}>
            Start
          </button>
        ) : (
          <>
            <span className="t-title-md" style={{ color: 'var(--rhythm-eating)', paddingRight: 8 }}>
              {done ? 'Done' : formatHms(remaining ?? Duration.ZERO)}
            </span>
            <button
              className="btn btn-outline"
              style={{ height: 48 }}
              onClick={() => state.setFastingStarted(null)}
            >
              Stop
            </button>
          </>
        )}
      </div>
      {started !== null && remaining !== null && !remaining.isZero() ? (
        <div className="t-label-sm dim" style={{ marginTop: 4 }}>
          Ends {clock(started.plus(target).atZone(state.now.zone()))}
        </div>
      ) : null}
    </Card>
  );
}

function WakeAlarmCard({ onOpenSettings }: { onOpenSettings: () => void }) {
  const state = useAppStore();
  useTick(1000);
  const enabled = state.preferences.wakeAlarmEnabled;
  const nextWake = state.nextWakeAt ?? state.windows.sleep.end.plusDays(1);
  const remaining = Duration.between(Instant.ofEpochMilli(Date.now()).atZone(state.now.zone()), nextWake);
  const clamped = remaining.isNegative() ? Duration.ZERO : remaining;
  const untilText = !enabled
    ? clock(nextWake)
    : clamped.toHours() >= 1
      ? `in ${clamped.toHours()}h ${clamped.toMinutes() % 60}m · ${clock(nextWake)}`
      : `in ${Math.max(clamped.toMinutes(), 0)}m · ${clock(nextWake)}`;
  return (
    <Card>
      <div className="row">
        <div className="grow" style={{ cursor: 'pointer' }} onClick={onOpenSettings}>
          <div className="t-label-sm dim">WAKE ALARM</div>
          <div className="t-title-md">{enabled ? 'On' : 'Off'}</div>
          <div className="t-body-sm dim">
            {untilText}
            {enabled ? ' · fires while app is open' : ''}
          </div>
        </div>
        <button
          className={`switch ${enabled ? 'on' : ''}`}
          role="switch"
          aria-checked={enabled}
          aria-label="Wake alarm"
          onClick={() => state.setWakeAlarm(!enabled, state.preferences.wakeAlarmSoundUri)}
        />
      </div>
    </Card>
  );
}
