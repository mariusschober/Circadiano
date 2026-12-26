# Circadiano Web (PWA)

React + TypeScript port of the Circadiano Android app, packaged as an installable
Progressive Web App. Everything runs client-side — no account, no backend.

## Prerequisites

- Node.js **>= 20.19** (rolldown-based vite 8 / vitest 4 native bindings require it)
- npm 10+

## Commands

```bash
npm install        # install pinned deps
npm run dev        # dev server → http://localhost:5173
npm run test       # core parity tests (Vitest, ported from core/src/test)
npm run typecheck  # tsc -b
npm run build      # production build → dist/ (includes service worker)
npm run preview    # serve the production build → http://localhost:4173
```

## Layout

- `src/core/` — 1:1 TypeScript port of `../core` (Kotlin): solar calculator,
  moon phase, circadian planner, next-window finder, recommendation engine,
  reminder resolution, timezone fallback. Pure, no DOM/network.
- `src/data/` — IndexedDB (Dexie) signal store + forecast cache, localStorage
  preferences (same keys/shape as Android DataStore), Open-Meteo fetchers,
  geocoding/place search, browser geolocation.
- `src/app/` — zustand store, state builder, reminder runner, formatting.
- `src/screens/`, `src/components/` — React ports of the Compose screens.
- `tests/` — Vitest ports of the Kotlin unit tests (parity safety net).

## PWA notes

- `vite-plugin-pwa` generates the service worker (`generateSW`, precaches all
  assets + protocol JSON + hero image; offline-capable after first load).
- Reminders and the wake alarm are best-effort: they fire while the app is open
  (browser tabs can't run exact alarms). On open, the app recaps solar events
  missed while it was closed. The app asks for Notification permission only
  after you enable a reminder; without it, reminders show as in-app toasts.
- Weather/AQI/marine data come from Open-Meteo directly (CORS-enabled); no key,
  no proxy, free tier.
- Install: on Chrome/Edge/Android use the install prompt in the address bar or
  menu; on iOS use Safari → Share → "Add to Home Screen".
