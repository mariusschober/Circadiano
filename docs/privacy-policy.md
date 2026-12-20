# Circadiano privacy and local-data statement

Android 0.2.2 · Draft for publisher review

Circadiano is a personal general-wellness timing app. It requires no account and contains no advertising, behavioral analytics, crash-reporting SDK, cloud synchronization, or social feature.

## Data kept on the device

Optional sleep, wake, meal, exercise, morning-light, mood, energy, focus, and sleepiness entries are stored in the app-private Room database. Queries expose only the permitted 30-day window. Expired rows are physically pruned on repository startup, after insertion, and by a daily low-frequency maintenance job; export must also prune first if export is added later. Unknown historical signal types are retained safely as `UNKNOWN` rather than crashing the data flow or deleting unrelated rows.

Private preferences can contain theme, approximate saved place, its schedule time zone, eating and sleep settings, protocol opt-in, fasting state, reminder definitions, alarm sound, and snooze duration. The alarm occurrence ledger records local scheduling metadata such as definition/occurrence identity, trigger instant, schedule zone, delivery state, and schedule/fire timestamps.

Weather, AQI, and marine caches contain rounded-location model responses and provider fetch times. Widget snapshots and rendered images are derived local data.

Health-adjacent app data, widget images, and export staging paths are excluded from Android backup and device-to-device transfer by the repository’s backup/data-extraction rules. Platform file-based encryption protects app-private storage on supported Android devices.

## Delete Personal Data

Settings > Delete Personal Data invokes one awaited purge. It stops alarm ringing; cancels persisted parent, wake, snooze, and test-alarm PendingIntents; removes the occurrence ledger; cancels Circadiano notifications and WorkManager jobs; deletes personal signals, reminders, fasting state, wake/sleep settings, saved location, protocol opt-in, forecast/marine caches, widget DataStore/shared-preference snapshots, rendered widget images, cache files, and private export staging; then repaints installed widgets into an empty state.

The theme and forecast source are retained so deleting data cannot silently re-enable network access. The purge checks an explicit inspectable postcondition. Instrumentation source covers this transaction, but device execution still requires an Android emulator or test device.

## Forecast and place requests

Solar times and the bundled [GeoNames](https://www.geonames.org/) city search work on the device. Settings → Forecast source controls the app’s online requests. An online provider sees the device’s public IP address and a Circadiano version identifier. Forecast requests include latitude and longitude rounded to the nearest 0.02 degrees. They do not include signals, reminders or an advertising identifier.

* **Open-Meteo** is the default. The app may fetch weather, UV and air quality on launch, including for the estimated region before you choose a city. Coast requests run when you open Coast or install its widget. Relevant widgets may refresh online every three hours. Manual refresh can request newer data. Choosing Online on the Location screen sends the submitted search text to the Open-Meteo geocoding service. [Open-Meteo](https://open-meteo.com/en/terms) says its troubleshooting logs can contain coordinates and are deleted after 90 days.
* **MET Norway** fetches weather and, where available, clear-sky UV while the app is in use. Its widgets read the saved forecast. No automatic fallback to Open-Meteo occurs. [MET Norway](https://api.met.no/doc/TermsOfService) logs IP addresses and may log requested coordinates. Air quality, Coast and online place search are disabled.
* **Offline** disables forecast and online place requests. On-device search, solar calculations, check-ins and alarms remain available. Links you open in a browser and Android’s own location services are separate.

Switching sources removes the previous readings from the app. It does not erase the old provider cache. Cached responses are stored locally, and startup maintenance removes forecast entries older than seven days. Delete Personal Data removes local caches immediately. It cannot remove logs held by third parties.

## Location

Circadiano requests foreground approximate location only after the estimated day compass is already useful. It does not request background or precise location. Open-Meteo can update the time zone for an approximate fix. With MET Norway or Offline, approximate fixes rely on the device zone unless a previous correction is retained. Select a saved city for its local time zone. The user may instead choose a saved place.

## Notifications and alarms

Notification, exact-alarm, and full-screen capabilities are checked contextually. Definitions and occurrence records remain on-device. If exact access is absent, the app truthfully reports approximate/degraded scheduling. It does not add `USE_EXACT_ALARM`, override Do Not Disturb, or alter device alarm volume.

## Health boundary

Circadiano does not diagnose, treat, or infer disease. UVA, UVB, and Vitamin-D-effective UV times are modeled geometric availability windows, not spectral measurements or proof of an individual response. Approximate sleep-planning increments are planning aids, not claims of physiologically exact cycles. Protocol content is optional and never silently enabled.

## Publisher and contact

Circadiano is maintained by Marius Schober. For public software issues use the [project repository](https://github.com/mariusschober/Circadiano). Do not post personal information in public reports. The publisher must confirm the appropriate private contact and applicable jurisdiction before publishing this policy.
