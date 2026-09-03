# Circadiano privacy and local-data statement

Last updated: 3 September 2026

Circadiano is a personal general-wellness timing app. It requires no account and contains no advertising, behavioral analytics, crash-reporting SDK, cloud synchronization, or social feature.

## Data kept on the device

Optional sleep, wake, meal, exercise, morning-light, mood, energy, focus, and sleepiness entries are stored in the app-private Room database. Queries expose only the permitted 30-day window. Expired rows are physically pruned on repository startup, after insertion, and by a daily low-frequency maintenance job; export must also prune first if export is added later. Unknown historical signal types are retained safely as `UNKNOWN` rather than crashing the data flow or deleting unrelated rows.

Private preferences can contain theme, approximate saved place, its schedule time zone, eating and sleep settings, protocol opt-in, fasting state, reminder definitions, alarm sound, and snooze duration. The alarm occurrence ledger records local scheduling metadata such as definition/occurrence identity, trigger instant, schedule zone, delivery state, and schedule/fire timestamps.

Weather, AQI, and marine caches contain rounded-location model responses and provider fetch times. Widget snapshots and rendered images are derived local data.

Health-adjacent app data, widget images, and export staging paths are excluded from Android backup and device-to-device transfer by the repository’s backup/data-extraction rules. Platform file-based encryption protects app-private storage on supported Android devices.

## Delete Personal Data

Settings > Delete Personal Data invokes one awaited purge. It stops alarm ringing; cancels persisted parent, wake, snooze, and test-alarm PendingIntents; removes the occurrence ledger; cancels Circadiano notifications and WorkManager jobs; deletes personal signals, reminders, fasting state, wake/sleep settings, saved location, protocol opt-in, forecast/marine caches, widget DataStore/shared-preference snapshots, rendered widget images, cache files, and private export staging; then repaints installed widgets into an empty state.

The selected theme is deliberately retained as a non-personal display choice. The purge checks an explicit inspectable postcondition. Instrumentation source covers this transaction, but device execution still requires an Android emulator or test device.

## Forecast and place requests

Solar and twilight timing is calculated locally and continues offline. When forecast context is needed, Circadiano rounds latitude and longitude to roughly 0.02 degrees before sending HTTPS requests to Open-Meteo. Weather, AQI, and marine requests do not include personal signals, reminders, an advertising identifier, or an app-specific device identifier. A Circadiano User-Agent identifies the application.

AQI has an independent cache/freshness policy. Marine data is requested only when Coast is visible or a Coast widget is installed. Cached values remain available after provider failure and are labeled with provider and fetch age.

If the user explicitly searches for a city or region, that search phrase is sent to Open-Meteo’s geocoding service. It is not combined with optional personal signals or a device identifier. Open-Meteo’s own privacy and retention terms apply to requests received by that provider.

## Location

Circadiano requests foreground approximate location only after the estimated day compass is already useful. It does not request background or precise location. The provider’s returned time zone is reconciled with repeated approximate fixes so coordinates are not permanently paired with the device zone near a boundary or while traveling. The user may instead choose a saved place.

## Notifications and alarms

Notification, exact-alarm, and full-screen capabilities are checked contextually. Definitions and occurrence records remain on-device. If exact access is absent, the app truthfully reports approximate/degraded scheduling. It does not add `USE_EXACT_ALARM`, override Do Not Disturb, or alter device alarm volume.

## Health boundary

Circadiano does not diagnose, treat, or infer disease. UVA, UVB, and Vitamin-D-effective UV times are modeled geometric availability windows, not spectral measurements or proof of an individual response. Approximate sleep-planning increments are planning aids, not claims of physiologically exact cycles. Protocol content is optional and never silently enabled.

## Publication status

This statement documents current personal-use behavior. Before any optional public publication, the owner must add publisher/contact/jurisdiction details, host the final policy, re-evaluate provider terms and applicable store declarations, and resolve the application licence and asset provenance. No publication was performed in this pass.
