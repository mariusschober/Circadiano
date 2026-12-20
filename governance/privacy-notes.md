# Privacy and data boundary

- Circadiano has no account, advertising SDK, behavioral analytics, crash-reporting SDK, backend, or cloud synchronization.
- Optional personal signals are app-private, observed only inside the last 30 days, and physically pruned on startup, insertion, and daily maintenance.
- Health-adjacent data, widget images, and private export staging are excluded from Android backup and device-to-device transfer.
- Delete Personal Data is coordinated across alarm/service state, persisted PendingIntents, notifications, WorkManager, preferences, signals, caches, widget snapshots/images, and temporary files; theme and forecast source are retained.
- The app requests foreground approximate location only after the estimated screen is already useful. It does not request background or precise location.
- Coordinates are rounded before weather, AQI, or marine requests. No personal signal, reminder, advertising identifier, or app-specific device identifier accompanies those requests.
- If the user explicitly selects Online and submits a place search, the typed city or region is sent to Open-Meteo’s geocoding service and is not combined with personal signals.
- AQI is separately cached; marine data is lazy; provider/fetch freshness is shown near relevant details.
- Direct Open-Meteo access remains appropriate to the current personal-use scope. Terms, licensing, and architecture must be re-evaluated if distribution or usage changes; a commercial proxy is not presumed or deployed by this pass.
