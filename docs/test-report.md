# Circadiano MVP verification report

Date: 18 July 2026

## Automated verification

- Pure Kotlin core: 19 tests, 0 failures.
  - Canary Islands, Berlin, New York, Sydney, Tromso, DST boundaries, leap day, polar day/night.
  - UVA/UVB/Vitamin-D-effective ordering and fasting-window duration.
  - Unknown time-zone fallback behavior.
  - Public protocol approval gate.
  - Current-day optional-signal recommendation behavior.
  - Solar, rhythm, and custom reminder-anchor resolution.
- API 36 emulator: 5 Compose interaction tests, 0 failures.
  - Complete zero-input Today screen.
  - Editable first-meal logging.
  - Fasting protocol and separate timer tab.
  - Approximate location and place-search route.
  - Solar/custom reminder editor with sound and vibration controls.
- Public and internal debug APK variants assembled successfully.
- Minified public release variant assembled and Android lint-vital passed.

## Manual verification

- 360 x 800 Today view shows solar state, rail, day length, UV/UVA/UVB/Vitamin-D-effective timing, weather context, dual focus/workout windows, eating window, next action, and Add signal before scrolling.
- Light and dark themes were selected in the running app.
- Fresh zero-input screen worked from the Canary time-zone estimate without location permission.
- Live weather/UV and marine responses populated from Open-Meteo; Coast appeared because the model point was within 30 km.
- Production-like minified cold launch measured 508 ms on the API 36 emulator. Debug cold-launch measurements are intentionally not used as the release performance result.

## Artifacts

- Public MVP APK: `dist/Circadiano-Android-MVP-0.1.0-public.apk`
- SHA-256: `006ba819532f95589f4032f1ed03af4f7b1e04145b7d2083f7265b53673fa941`
- Light screenshot: `design-qa/screenshots/circadiano-light-final2.png`
- Dark screenshot: `design-qa/screenshots/circadiano-dark-final.png`
- Design QA: `design-qa.md`

## Remaining external release validation

Physical-device, Play closed-track, production proxy/licence, publisher privacy URL, store declarations, and production signing are release gates rather than missing MVP functionality. See `docs/play-release-checklist.md`.
