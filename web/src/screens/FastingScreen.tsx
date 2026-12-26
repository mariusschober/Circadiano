// Port of screens/FastingScreen.kt — two tabs: Window + Fasting timer.
import { useState } from 'react';
import { Duration, Instant } from '../core/joda';
import { useAppStore } from '../app/store';
import { clock, formatDurationPadded } from '../app/format';
import { COMMON_FASTING_PROTOCOLS, fastingProtocolLabel } from '../core/planner';
import { Chip, EatingDayRail, ScreenHeader, useTick } from '../components/common';

export function FastingScreen({ onBack }: { onBack: () => void }) {
  const [tab, setTab] = useState(0);
  return (
    <div className="screen" style={{ display: 'flex', flexDirection: 'column' }}>
      <ScreenHeader title="Eating window" subtitle="Projected on the solar day" onBack={onBack} />
      <div className="tabs">
        <button className={`tab ${tab === 0 ? 'selected' : ''}`} onClick={() => setTab(0)}>
          Window
        </button>
        <button className={`tab ${tab === 1 ? 'selected' : ''}`} onClick={() => setTab(1)}>
          Fasting timer
        </button>
      </div>
      <div style={{ flex: 1, overflowY: 'auto' }}>{tab === 0 ? <WindowTab /> : <TimerTab />}</div>
    </div>
  );
}

function WindowTab() {
  const state = useAppStore();
  const offset = state.preferences.firstMealOffsetMinutesAfterSunrise;
  return (
    <div className="screen-body" style={{ padding: 16, gap: 14 }}>
      <div className="t-title-lg">Choose a protocol</div>
      <div className="row" style={{ gap: 7 }}>
        {COMMON_FASTING_PROTOCOLS.slice(0, 3).map((p) => (
          <Chip
            key={fastingProtocolLabel(p)}
            label={fastingProtocolLabel(p)}
            selected={state.preferences.fastingHours === p.fastingHours}
            onClick={() => state.setFastingProtocol(p)}
            grow
          />
        ))}
      </div>
      <div className="row" style={{ gap: 7 }}>
        {COMMON_FASTING_PROTOCOLS.slice(3).map((p) => (
          <Chip
            key={fastingProtocolLabel(p)}
            label={fastingProtocolLabel(p)}
            selected={state.preferences.fastingHours === p.fastingHours}
            onClick={() => state.setFastingProtocol(p)}
            grow
          />
        ))}
      </div>
      <div className="card card-18">
        <div className="t-title-md">First meal after sunrise</div>
        <div className="t-body-md dim">
          {offset === 0
            ? 'At sunrise (protocol-style)'
            : `${Math.trunc(offset / 60)}h ${offset % 60}m after sunrise`}
        </div>
        <div className="row" style={{ gap: 8, marginTop: 8 }}>
          <button
            className="btn btn-outline"
            style={{ flex: 1 }}
            onClick={() => state.setFirstMealOffset(Math.max(offset - 15, 0))}
          >
            −
          </button>
          <div className="t-title-md center" style={{ flex: 1 }}>
            {offset === 0 ? 'Sunrise' : `+${offset} min`}
          </div>
          <button
            className="btn btn-outline"
            style={{ flex: 1 }}
            onClick={() => state.setFirstMealOffset(Math.min(offset + 15, 360))}
          >
            +
          </button>
        </div>
        {state.preferences.protocolOptIn ? (
          <div className="t-body-sm dim" style={{ marginTop: 8 }}>
            Timing pack default is first meal at sunrise. Default app model is +2 hours. Logging a first
            meal still overrides today's band.
          </div>
        ) : null}
      </div>
      <div className="card card-18">
        <div className="t-title-md">Today's projection</div>
        <div className="t-headline-md" style={{ marginTop: 8 }}>
          First meal {clock(state.windows.eating.start)}
        </div>
        <div className="t-body-md dim">
          Eating until {clock(state.windows.eating.end)} • {state.windows.eatingHours} hours
        </div>
        <EatingDayRail window={state.windows.eating} now={state.now} />
      </div>
    </div>
  );
}

function TimerTab() {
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
  const complete = started !== null && remaining !== null && remaining.isZero();
  return (
    <div
      style={{
        display: 'flex',
        flexDirection: 'column',
        alignItems: 'center',
        justifyContent: 'center',
        height: '100%',
        padding: 22,
      }}
    >
      <div
        style={{
          width: 210,
          height: 210,
          borderRadius: '50%',
          background: 'var(--surface)',
          display: 'flex',
          alignItems: 'center',
          justifyContent: 'center',
        }}
      >
        <div className="center">
          <div className="t-display-sm">
            {started === null
              ? `${state.preferences.fastingHours} h`
              : complete
                ? '00:00:00'
                : formatDurationPadded(remaining ?? Duration.ZERO)}
          </div>
          <div className="t-body-md dim">
            {started === null ? 'selected fast' : complete ? 'fast complete' : 'remaining'}
          </div>
          {elapsed !== null ? (
            <div className="t-body-sm" style={{ marginTop: 8 }}>
              {formatDurationPadded(elapsed)} elapsed
            </div>
          ) : null}
        </div>
      </div>
      {started === null ? (
        <button
          className="btn btn-block"
          style={{ marginTop: 28 }}
          onClick={() => state.setFastingStarted(Instant.now())}
        >
          Start fasting timer
        </button>
      ) : (
        <button
          className="btn btn-outline btn-block"
          style={{ marginTop: 28 }}
          onClick={() => state.setFastingStarted(null)}
        >
          Stop and reset
        </button>
      )}
      <div className="t-body-sm dim" style={{ marginTop: 14 }}>
        Optional counter only. It does not change the projected eating band unless you log a first meal.
        Remaining time also shows on Today's Eating row while running.
      </div>
    </div>
  );
}
