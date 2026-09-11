// Web substitute for alarm/ReminderScheduler.kt + AlarmReceiver.kt.
// Android fires these exactly via AlarmManager even when the app is closed; the
// web platform has no equivalent, so reminders fire while the PWA is open and
// events that elapsed while it was closed are surfaced once as a recap on open.
import { ZonedDateTime } from '../core/joda';
import type { RelativeReminder } from '../core/models';
import { resolveReminder } from '../core/reminders';
import type { CircadianoState } from './stateBuilder';
import { prefs } from '../data/preferences';

export interface FiredEvent {
  id: string;
  label: string;
  at: ZonedDateTime;
  kind: 'reminder' | 'wake';
}

const FIRED_KEY = 'circadiano_fired_reminders';
const MISSED_LOOKBACK_HOURS = 14;

function firedToday(): Set<string> {
  try {
    const raw = localStorage.getItem(FIRED_KEY);
    if (!raw) return new Set();
    const parsed = JSON.parse(raw) as { date: string; keys: string[] };
    const today = ZonedDateTime.now().toLocalDate().toString();
    if (parsed.date !== today) return new Set();
    return new Set(parsed.keys);
  } catch {
    return new Set();
  }
}

function markFired(key: string) {
  const set = firedToday();
  set.add(key);
  localStorage.setItem(
    FIRED_KEY,
    JSON.stringify({ date: ZonedDateTime.now().toLocalDate().toString(), keys: [...set] }),
  );
}

function fireTimes(reminder: RelativeReminder, state: CircadianoState): { id: string; at: ZonedDateTime; label: string }[] {
  const out: { id: string; at: ZonedDateTime; label: string }[] = [];
  const today = resolveReminder(reminder, state.now, state.solar, state.spectral, state.windows);
  if (today !== null) {
    const fire = today.plusMinutes(reminder.offsetMinutes);
    out.push({ id: `${reminder.id}@${fire.toInstant().toEpochMilli()}`, at: fire, label: reminder.label });
  }
  return out;
}

function notify(label: string, reminder: RelativeReminder) {
  if (typeof Notification !== 'undefined' && Notification.permission === 'granted') {
    try {
      new Notification(label, { body: 'Circadiano reminder', tag: reminder.id });
    } catch {
      // Notifications can throw in some contexts; the in-app event list still records it.
    }
  }
  if (reminder.vibrate && 'vibrate' in navigator) {
    navigator.vibrate(200);
  }
  if (reminder.sound) {
    playChime();
  }
}

export function playChime() {
  try {
    const ctx = new AudioContext();
    const osc = ctx.createOscillator();
    const gain = ctx.createGain();
    osc.frequency.value = 660;
    gain.gain.setValueAtTime(0.15, ctx.currentTime);
    gain.gain.exponentialRampToValueAtTime(0.0001, ctx.currentTime + 0.8);
    osc.connect(gain).connect(ctx.destination);
    osc.start();
    osc.stop(ctx.currentTime + 0.8);
    osc.onended = () => ctx.close();
  } catch {
    // Audio unavailable — ignore.
  }
}

/**
 * Returns reminder events that became due since `previousNow` (bounded), and
 * marks them fired so reloads and later ticks don't re-deliver them.
 */
export function fireDueReminders(state: CircadianoState, previousNow: ZonedDateTime): FiredEvent[] {
  const now = state.now;
  const fired = firedToday();
  const due: FiredEvent[] = [];
  for (const reminder of state.preferences.reminders) {
    if (!reminder.enabled) continue;
    for (const e of fireTimes(reminder, state)) {
      const boundary = previousNow.isBefore(now) ? previousNow : now.minusMinutes(1);
      if (e.at.isAfter(boundary) && !e.at.isAfter(now) && !fired.has(e.id)) {
        markFired(e.id);
        notify(e.label, reminder);
        due.push({ id: e.id, label: e.label, at: e.at, kind: 'reminder' });
      }
    }
  }
  if (state.preferences.wakeAlarmEnabled && state.nextWakeAt !== null) {
    const wake = state.nextWakeAt;
    const boundary = previousNow.isBefore(now) ? previousNow : now.minusMinutes(1);
    const id = `wake@${wake.toInstant().toEpochMilli()}`;
    if (wake.isAfter(boundary) && !wake.isAfter(now) && !fired.has(id)) {
      markFired(id);
      prefs.setLastWakeAlarmFireDate(now.toLocalDate().toString());
      playChime();
      if ('vibrate' in navigator) navigator.vibrate([300, 150, 300]);
      due.push({ id, label: 'Wake alarm', at: wake, kind: 'wake' });
    }
  }
  return due;
}

/**
 * Events that became due while the app was closed (since `bootedAt - lookback`,
 * capped at `bootedAt`). Computed once at startup for the "While you were away" recap.
 */
export function missedEventsSince(state: CircadianoState, bootedAt: ZonedDateTime): FiredEvent[] {
  const windowStart = bootedAt.minusHours(MISSED_LOOKBACK_HOURS);
  const fired = firedToday();
  const out: FiredEvent[] = [];
  for (const reminder of state.preferences.reminders) {
    if (!reminder.enabled) continue;
    for (const e of fireTimes(reminder, state)) {
      if (!e.at.isAfter(windowStart) || !e.at.isBefore(bootedAt) || fired.has(e.id)) continue;
      // Only count events that were actually due: anchor must have been known at that
      // time (it is — solar times are deterministic for the day).
      markFired(e.id);
      out.push({ id: e.id, label: e.label, at: e.at, kind: 'reminder' });
    }
  }
  if (state.preferences.wakeAlarmEnabled && state.nextWakeAt !== null) {
    const wake = state.nextWakeAt;
    const id = `wake@${wake.toInstant().toEpochMilli()}`;
    if (wake.isAfter(windowStart) && wake.isBefore(bootedAt) && !fired.has(id)) {
      markFired(id);
      out.push({ id, label: 'Wake alarm', at: wake, kind: 'wake' });
    }
  }
  out.sort((a, b) => a.at.compareTo(b.at));
  return out;
}

export function reminderFireTimeToday(
  reminder: RelativeReminder,
  state: CircadianoState,
): ZonedDateTime | null {
  const base = resolveReminder(reminder, state.now, state.solar, state.spectral, state.windows);
  return base === null ? null : base.plusMinutes(reminder.offsetMinutes);
}

