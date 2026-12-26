// Port of ui/CircadianoApp.kt — route state → hash routing for PWA deep links.
import { useEffect, useState } from 'react';
import { ZonedDateTime, ZoneId } from './core/joda';
import { useAppStore } from './app/store';
import { missedEventsSince, type FiredEvent } from './app/reminderRunner';
import { clock } from './app/format';
import { TodayScreen } from './screens/TodayScreen';
import { SettingsScreen } from './screens/SettingsScreen';
import { FastingScreen } from './screens/FastingScreen';
import { DayDetailsScreen } from './screens/DayDetailsScreen';
import { RemindersScreen } from './screens/RemindersScreen';
import { CoastScreen } from './screens/CoastScreen';
import { LocationScreen } from './screens/LocationScreen';

const ROUTES = ['today', 'settings', 'fasting', 'day', 'reminders', 'coast', 'location'] as const;
type Route = (typeof ROUTES)[number];

function parseHash(): { route: Route; params: URLSearchParams } {
  const raw = window.location.hash.replace(/^#\/?/, '');
  const [path, query = ''] = raw.split('?');
  const route = (ROUTES as readonly string[]).includes(path) ? (path as Route) : 'today';
  return { route, params: new URLSearchParams(query) };
}

function navigate(route: Route) {
  const target = `#/${route}`;
  if (window.location.hash !== target) window.location.hash = target;
}

export default function App() {
  const state = useAppStore();
  const [hash, setHash] = useState(parseHash);
  const [missed, setMissed] = useState<FiredEvent[]>([]);
  const [missedChecked, setMissedChecked] = useState(false);
  const [dismissedFired, setDismissedFired] = useState<string[]>([]);

  useEffect(() => {
    const onHash = () => setHash(parseHash());
    window.addEventListener('hashchange', onHash);
    return () => window.removeEventListener('hashchange', onHash);
  }, []);

  // Manifest-shortcut / deep-link query flags: ?signal=open opens the signal sheet.
  useEffect(() => {
    if (hash.route === 'today' && hash.params.get('signal') === 'open') {
      state.consumeLaunchRequest(true, null);
      navigate('today');
    } else if (hash.route !== 'today') {
      // Deep links land as plain routes; nothing else to consume.
    }
  }, [hash]);

  // One-shot "while you were away" recap once state is loaded.
  useEffect(() => {
    if (!state.preferencesLoaded || missedChecked) return;
    const bootedAt = ZonedDateTime.now(ZoneId.of(state.location.timeZoneId));
    const events = missedEventsSince(state, bootedAt);
    setMissed(events);
    setMissedChecked(true);
  }, [state.preferencesLoaded, missedChecked, state]);

  const route = hash.route;
  const firedVisible = state.firedReminders.filter((e) => !dismissedFired.includes(e.id));

  return (
    <div style={{ height: '100%' }}>
      {route === 'today' ? (
        <TodayScreen
          onDayDetails={() => navigate('day')}
          onFasting={() => navigate('fasting')}
          onCoast={() => navigate('coast')}
          onLocation={() => navigate('location')}
          onOpenSettings={() => navigate('settings')}
        />
      ) : null}
      {route === 'settings' ? (
        <SettingsScreen
          onBack={() => navigate('today')}
          onLocation={() => navigate('location')}
          onFasting={() => navigate('fasting')}
          onReminders={() => navigate('reminders')}
        />
      ) : null}
      {route === 'fasting' ? <FastingScreen onBack={() => navigate('today')} /> : null}
      {route === 'day' ? <DayDetailsScreen onBack={() => navigate('today')} /> : null}
      {route === 'reminders' ? <RemindersScreen onBack={() => navigate('settings')} /> : null}
      {route === 'coast' ? <CoastScreen onBack={() => navigate('today')} /> : null}
      {route === 'location' ? <LocationScreen onBack={() => navigate('today')} /> : null}

      {missed.length > 0 ? (
        <div className="sheet-backdrop" onClick={() => setMissed([])}>
          <div
            className="card card-18"
            style={{ position: 'fixed', left: 16, right: 16, bottom: 20 }}
            onClick={(e) => e.stopPropagation()}
          >
            <div className="t-title-md">While you were away</div>
            <div className="t-body-sm dim" style={{ marginTop: 4 }}>
              These reminders passed while Circadiano was closed:
            </div>
            {missed.slice(0, 6).map((e) => (
              <div key={e.id} className="row" style={{ marginTop: 6 }}>
                <span className="t-body-md grow">{e.label}</span>
                <span className="t-body-sm dim">{clock(e.at)}</span>
              </div>
            ))}
            <button className="btn btn-block" style={{ marginTop: 10 }} onClick={() => setMissed([])}>
              Dismiss
            </button>
          </div>
        </div>
      ) : null}

      {firedVisible.length > 0 ? (
        <div
          className="card card-18"
          style={{ position: 'fixed', left: 16, right: 16, bottom: 20, zIndex: 60 }}
        >
          {firedVisible.map((e) => (
            <div key={e.id} className="row" style={{ marginTop: 4 }}>
              <div className="grow">
                <div className="t-title-md">{e.kind === 'wake' ? 'Wake alarm' : e.label}</div>
                <div className="t-body-sm dim">
                  {e.kind === 'wake' ? 'Time to wake' : 'Reminder'} · {clock(e.at)}
                </div>
              </div>
              <button
                className="btn btn-text"
                onClick={() => setDismissedFired((d) => [...d, e.id])}
              >
                Dismiss
              </button>
            </div>
          ))}
        </div>
      ) : null}
    </div>
  );
}
