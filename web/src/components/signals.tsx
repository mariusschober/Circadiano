// Port of screens/SignalComponents.kt — bottom sheets for signals + morning check-in.
import { useState } from 'react';
import { Instant, LocalTime, ZonedDateTime } from '../core/joda';
import { SignalType } from '../core/models';
import type { CircadianoStore } from '../app/store';
import { clock } from '../app/format';
import { ModalSheet, SelectableChip, TimeField } from './common';

type LogFn = (type: SignalType, numeric: number | null, text: string | null, at: Instant) => void;

function FeelingSelectRow({
  label,
  selected,
  options,
  onSelect,
}: {
  label: string;
  selected: number | null;
  options: [string, number][];
  onSelect: (value: number, label: string) => void;
}) {
  return (
    <div>
      <div className="t-body-md">{label}</div>
      <div className="row" style={{ gap: 7, marginTop: 6 }}>
        {options.map(([text, value]) => (
          <SelectableChip
            key={text}
            label={text}
            selected={selected === value}
            grow
            onClick={() => onSelect(value, text.toLowerCase())}
          />
        ))}
      </div>
    </div>
  );
}

function OptionalTimedRow({
  label,
  type,
  now,
  onLog,
}: {
  label: string;
  type: SignalType;
  now: ZonedDateTime;
  onLog: LogFn;
}) {
  const [logged, setLogged] = useState(false);
  const [loggedTime, setLoggedTime] = useState<string | null>(null);
  const [picking, setPicking] = useState(false);
  const [pickedMinute, setPickedMinute] = useState(now.hour() * 60 + now.minute());
  return (
    <div>
      <div className="t-title-md">{label}</div>
      <div className="t-label-sm dim">Optional — skipped unless you tap Now or pick a time</div>
      <div style={{ height: 6 }} />
      {logged ? (
        <div className="t-body-md acc-primary">Logged {loggedTime ?? ''}</div>
      ) : picking ? (
        <div className="row" style={{ gap: 8 }}>
          <TimeField minuteOfDay={pickedMinute} onChange={setPickedMinute} />
          <button
            className="btn"
            onClick={() => {
              const chosen = now
                .toLocalDate()
                .atTime(LocalTime.of(Math.trunc(pickedMinute / 60), pickedMinute % 60))
                .atZone(now.zone());
              const actual = chosen.isAfter(now) ? now.withSecond(0).withNano(0) : chosen;
              onLog(type, null, clock(actual), actual.toInstant());
              setLogged(true);
              setLoggedTime(clock(actual));
            }}
          >
            Save
          </button>
        </div>
      ) : (
        <div className="row" style={{ gap: 8 }}>
          <button className="btn btn-outline" style={{ flex: 1 }} onClick={() => setPicking(true)}>
            Pick time
          </button>
          <button
            className="btn"
            style={{ width: 96 }}
            onClick={() => {
              const actual = now.withSecond(0).withNano(0);
              onLog(type, null, 'now', actual.toInstant());
              setLogged(true);
              setLoggedTime('now');
            }}
          >
            Now
          </button>
        </div>
      )}
    </div>
  );
}

export function SignalSheet({
  now,
  mealAlreadyLogged,
  exerciseAlreadyLogged,
  onDismiss,
  onLog,
  onFinished,
}: {
  now: ZonedDateTime;
  mealAlreadyLogged: boolean;
  exerciseAlreadyLogged: boolean;
  onDismiss: () => void;
  onLog: LogFn;
  onFinished?: () => void;
}) {
  const [mood, setMood] = useState<number | null>(null);
  const [energy, setEnergy] = useState<number | null>(null);
  const [focus, setFocus] = useState<number | null>(null);
  const [sleepiness, setSleepiness] = useState<number | null>(null);
  return (
    <ModalSheet onDismiss={onDismiss}>
      <div className="t-headline-md">Add a signal</div>
      <div className="t-body-sm dim">
        Only what you tap is saved. Meal and exercise stay off until you choose Now or a time.
      </div>
      <div className="t-title-md">How are you now?</div>
      <FeelingSelectRow
        label="Mood"
        selected={mood}
        options={[
          ['Low', 0],
          ['Steady', 1],
          ['High', 2],
        ]}
        onSelect={(v, l) => {
          setMood(v);
          onLog(SignalType.MOOD, v, l, Instant.now());
        }}
      />
      <FeelingSelectRow
        label="Energy"
        selected={energy}
        options={[
          ['Low', 0],
          ['Steady', 1],
          ['High', 2],
        ]}
        onSelect={(v, l) => {
          setEnergy(v);
          onLog(SignalType.ENERGY, v, l, Instant.now());
        }}
      />
      <FeelingSelectRow
        label="Focus"
        selected={focus}
        options={[
          ['Low', 0],
          ['Steady', 1],
          ['High', 2],
        ]}
        onSelect={(v, l) => {
          setFocus(v);
          onLog(SignalType.FOCUS, v, l, Instant.now());
        }}
      />
      {/* High (left) = 2.0, Steady = 1.0, Low (right) = 0.0 — engine treats ≥2 as high sleepiness */}
      <FeelingSelectRow
        label="Sleepiness"
        selected={sleepiness}
        options={[
          ['High', 2],
          ['Steady', 1],
          ['Low', 0],
        ]}
        onSelect={(v, l) => {
          setSleepiness(v);
          onLog(SignalType.SLEEPINESS, v, l, Instant.now());
        }}
      />
      {!mealAlreadyLogged ? (
        <OptionalTimedRow label="First meal" type={SignalType.FIRST_MEAL} now={now} onLog={onLog} />
      ) : (
        <div className="t-body-sm dim">First meal already logged today</div>
      )}
      {!exerciseAlreadyLogged ? (
        <OptionalTimedRow label="Exercise" type={SignalType.FIRST_EXERCISE} now={now} onLog={onLog} />
      ) : (
        <div className="t-body-sm dim">Exercise already logged today</div>
      )}
      <button
        className="btn btn-block"
        onClick={() => {
          onFinished?.();
          onDismiss();
        }}
      >
        Done · update Next
      </button>
    </ModalSheet>
  );
}

export function MorningCheckInSheet({
  state,
  onLog,
  onComplete,
  onSkip,
}: {
  state: CircadianoStore;
  onLog: LogFn;
  onComplete: () => void;
  onSkip: () => void;
}) {
  const [feel, setFeel] = useState<string | null>(null);
  const [wakeRel, setWakeRel] = useState<string | null>(null);
  const [morningLight, setMorningLight] = useState<boolean | null>(null);
  const sunUp = state.solar.sunrise !== null && !state.now.isBefore(state.solar.sunrise);
  const canSave = feel !== null && wakeRel !== null && (!sunUp || morningLight !== null);
  return (
    <ModalSheet onDismiss={onSkip}>
      <div className="t-headline-md">Good morning</div>
      <div className="t-body-sm dim">Once a day. Shapes today's next step.</div>
      <div className="t-title-md">How do you feel after waking?</div>
      <div className="row" style={{ gap: 7 }}>
        {['Sleepy', 'Moody', 'Alert', 'Energetic'].map((label) => (
          <SelectableChip key={label} label={label} selected={feel === label} grow onClick={() => setFeel(label)} />
        ))}
      </div>
      <div className="t-title-md">When did you wake vs sunrise?</div>
      <div className="row" style={{ gap: 7 }}>
        {['Before', 'Around', 'After'].map((label) => (
          <SelectableChip key={label} label={label} selected={wakeRel === label} grow onClick={() => setWakeRel(label)} />
        ))}
      </div>
      {sunUp ? (
        <>
          <div className="t-title-md">Morning outdoor light yet?</div>
          <div className="row" style={{ gap: 7 }}>
            <SelectableChip label="Yes" selected={morningLight === true} grow onClick={() => setMorningLight(true)} />
            <SelectableChip label="No" selected={morningLight === false} grow onClick={() => setMorningLight(false)} />
          </div>
        </>
      ) : null}
      <button
        className="btn btn-block"
        disabled={!canSave}
        onClick={() => {
          const now = state.now;
          if (feel === 'Sleepy') {
            onLog(SignalType.SLEEPINESS, 2.0, 'high', Instant.now());
            onLog(SignalType.ENERGY, 0.0, 'low', Instant.now());
          } else if (feel === 'Moody') {
            onLog(SignalType.MOOD, 0.0, 'low', Instant.now());
          } else if (feel === 'Alert') {
            onLog(SignalType.SLEEPINESS, 0.0, 'low', Instant.now());
            onLog(SignalType.FOCUS, 2.0, 'high', Instant.now());
          } else if (feel === 'Energetic') {
            onLog(SignalType.ENERGY, 2.0, 'high', Instant.now());
          }
          const sunrise = state.solar.sunrise ?? now;
          let wakeTime: ZonedDateTime = now;
          if (wakeRel === 'Before') wakeTime = sunrise.minusMinutes(30);
          else if (wakeRel === 'After') wakeTime = sunrise.plusMinutes(45);
          else if (wakeRel === 'Around') wakeTime = sunrise;
          if (wakeRel !== null) {
            const clamped = wakeTime.isAfter(now) ? now : wakeTime;
            onLog(SignalType.WAKE_TIME, null, clock(clamped), clamped.toInstant());
          }
          if (sunUp && morningLight !== null) {
            onLog(SignalType.MORNING_LIGHT_EXPOSURE, morningLight ? 1.0 : 0.0, morningLight ? 'yes' : 'no', Instant.now());
          }
          onComplete();
        }}
      >
        Save morning check-in
      </button>
      <div style={{ textAlign: 'right' }}>
        <button className="btn btn-text" onClick={onSkip}>
          Skip for today
        </button>
      </div>
    </ModalSheet>
  );
}
