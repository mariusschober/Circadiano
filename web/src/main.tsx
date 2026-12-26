// Entry point — boots the store, syncs theme to <html data-theme>, runs the tick loop.
import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import App from './App';
import { initStore, useAppStore } from './app/store';
import { ThemePreference } from './data/preferences';
import './theme.css';

function applyTheme(pref: ThemePreference) {
  const system = window.matchMedia('(prefers-color-scheme: dark)').matches;
  const dark = pref === ThemePreference.DARK || (pref === ThemePreference.SYSTEM && system);
  document.documentElement.dataset.theme = dark ? 'dark' : 'light';
}

// Theme sync: preference changes + system changes.
const media = window.matchMedia('(prefers-color-scheme: dark)');
media.addEventListener('change', () => applyTheme(useAppStore.getState().preferences.theme));
applyTheme(useAppStore.getState().preferences.theme);
useAppStore.subscribe((s) => applyTheme(s.preferences.theme));

// Tick loop — mirrors the ViewModel's recompute-on-transition scheduler, bounded at 30s.
let tickTimer: number | undefined;
function scheduleTick() {
  const state = useAppStore.getState();
  const next = state.nextTransitionAt;
  const nowMs = state.now.toInstant().toEpochMilli();
  const seconds = next
    ? Math.min(Math.max(Math.trunc((next.toInstant().toEpochMilli() - nowMs) / 1000), 30), 300)
    : 300;
  tickTimer = window.setTimeout(() => {
    useAppStore.getState().tick();
    scheduleTick();
  }, seconds * 1000);
}

void initStore().then(() => {
  useAppStore.getState().tick();
  scheduleTick();
});
document.addEventListener('visibilitychange', () => {
  if (!document.hidden) {
    window.clearTimeout(tickTimer);
    useAppStore.getState().tick();
    scheduleTick();
  }
});

createRoot(document.getElementById('root')!).render(
  <StrictMode>
    <App />
  </StrictMode>,
);
