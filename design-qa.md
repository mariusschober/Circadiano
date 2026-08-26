# Circadiano design QA

- Source visual truth paths:
  - `/Users/schober/.codex/generated_images/019f7237-1ccf-7e01-a1b5-a2a63f05da1c/exec-85b78abd-b1c8-4ea9-b93e-077bf8f6cce5.png` (light)
  - `/Users/schober/.codex/generated_images/019f7237-1ccf-7e01-a1b5-a2a63f05da1c/exec-db4ca9a9-1c5c-4b9c-a5e9-8d1da638d49a.png` (dark)
- Implementation screenshot paths:
  - `/Users/schober/Documents/Circadiano/design-qa/screenshots/circadiano-light-final2.png`
  - `/Users/schober/Documents/Circadiano/design-qa/screenshots/circadiano-dark-final.png`
- Viewport: 360 x 800 Android phone, 160 dpi.
- State: Today screen, Canary Islands estimated-region fallback, nighttime solar phase, live Open-Meteo forecast. The source mock uses a morning state, so exact dynamic copy, marker position, temperature, and UV values were not treated as fidelity mismatches.

## Full-view comparison evidence

The light and dark source/implementation pairs were opened together in one comparison input at original resolution. The implementation preserves the fixed hierarchy: solar/location hero, phase and minimal forecast context, five-event solar rail, separate UV/UVA/UVB/Vitamin-D-effective block, eating/focus/workout/wind-down bands, one next action, and one Add signal control. The generated Atlantic sunrise image has the intended ocean, volcanic silhouette, warm sun, and clear upper-left text field in both themes.

The native implementation intentionally compresses the mock's large editorial layout so every required current-day element remains visible before scrolling on the 360 x 800 acceptance device. This is a product constraint rather than a missing region. Card grouping, warm sand/ink palette, violet spectral/action token, green rhythm token, orange workout token, gold solar rail, radii, and outlined final action remain visually consistent with the source direction.

## Focused region comparison evidence

No additional crop was required: at original resolution, the combined full-view input kept the solar labels, all four spectral values, both AM/PM focus and workout times, recommendation copy, icon strokes, card edges, and dark-mode text contrast legible enough for direct judgment.

## Required fidelity surfaces

- Fonts and typography: the native sans-serif stack reproduces the source's plain, high-contrast hierarchy. Phase, section labels, metric values, and actions use distinct weights. Dynamic recommendation text is constrained to one line; the final concise `Morning workout · 07:35` form avoids truncation.
- Spacing and layout rhythm: 14 dp page margins, grouped rounded surfaces, compact gaps, and a continuous top-to-bottom scan are consistent. All required information and Add signal fit before scrolling at 360 x 800.
- Colors and visual tokens: light and dark palettes preserve warm solar neutrals, gold rail, violet UV/action, green eating/focus, and orange workout semantics with readable contrast.
- Image quality and asset fidelity: the real generated raster asset is correctly cropped with no stretching, placeholder, emoji, custom SVG, halo, or transparency artifact. Android uses an optimized 1080 px JPEG while the original PNG is retained under `design-qa/source-assets/`.
- Copy and content: the app stands alone without prompt leakage. It says modeled for UVA/UVB/Vitamin-D-effective timing, keeps weather subordinate, and shows no protection warning, score, diagnosis, or unsupported public protocol rule.
- Icons and interaction states: Material outline icons share consistent stroke weight. Location, settings, refresh, day details, eating protocol, optional signals, reminders, theme controls, place search, Coast, and back navigation are implemented.
- Accessibility and responsiveness: semantic labels exist for Settings, Refresh, Add signal timing controls, and the solar timeline. Touch controls use practical Material targets. The screen scrolls when content or font scaling requires more room.

## Findings

No actionable P0, P1, or P2 design differences remain.

## Comparison history

1. Earlier implementation inspection found a P2 content/readability issue: the AM and PM focus/workout intervals were joined into one clipped line at 360 px width.
   - Fix: `RhythmRow` now renders explicit AM and PM times on separate lines while retaining both rail segments.
   - Post-fix evidence: `/Users/schober/Documents/Circadiano/design-qa/screenshots/circadiano-light-final2.png` visibly shows both focus intervals and both workout intervals.
2. Earlier visual iteration used an oversized source PNG and decoded it on the first useful frame.
   - Fix: the approved image was resized and JPEG-optimized for the actual slot, with decoding deferred until after the first useful solar frame.
   - Post-fix evidence: the final light and dark screenshots show a sharp, correctly cropped hero; production-like cold launch measured 508 ms.
3. Final combined light/dark comparison found no new actionable P0/P1/P2 issue.

## Primary interactions tested

- Zero-input Today renders the complete day compass.
- Add signal logs an editable first-meal time.
- Eating opens protocol selection and the separate fasting-timer tab.
- Location opens approximate-location and place-search choices.
- Reminder editor exposes solar, rhythm, custom-time, sound, and vibration controls.
- Light and Dark theme selection updates the shared Today components.

## Implementation checklist

- [x] Match the approved light/dark visual direction.
- [x] Keep all required Today information before scrolling at 360 x 800.
- [x] Show both AM/PM focus and workout intervals without clipping.
- [x] Keep weather visually subordinate to solar and UV.
- [x] Verify core navigation and input interactions on an API 36 emulator.

## Follow-up polish

- P3: future localization can replace the current English-only hard-coded presentation strings without changing hierarchy.

final result: passed
