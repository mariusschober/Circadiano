# Circadiano Android

Circadiano is a native, offline-first circadian day compass anchored to local solar time. It combines local astronomy with optional Open-Meteo or MET Norway forecasts, offline city search, configurable eating, focus, workout, and sleep windows; personal signals; reminders; a wake alarm; a fasting timer; and home-screen widgets.

See the [0.2.2 release notes](docs/release-0.2.2.md), the [Android review and device checks](docs/android-review.md) and [Zapstore release audit](docs/zapstore-readiness.md). The APK under `dist/` is a historical debug build.

## Daily shape

- **Now:** current solar phase, essential environmental context, and the location basis.
- **Next:** one meaningful transition or action with its countdown, exact time, and expandable reason.
- **Today:** a compact solar/rhythm view with detailed modeled windows available progressively.
- **Alarm Health:** calculated and actually armed occurrence, schedule zone, exact or approximate mode, capabilities, last schedule/fire, sound, snooze, and a production-path test alarm.
- **Reminders:** notification or alarm delivery, edit/enable/duplicate/delete controls, actual anchor/zone, and the next armed status.

## Reliability invariants

- The wake resolver evaluates adjacent plan dates, so a fixed-bedtime plan viewed at 02:00 selects the coming morning rather than skipping a day.
- The UI and scheduler use the same occurrence resolver and the saved schedule zone.
- Receiving an occurrence persists and arms the next parent before notification, audio, UI, or user action.
- A foreground ringing service—not the Activity—owns alarm sound and vibration. Dismiss, Snooze, timeout, or explicit cancellation are the only normal stop paths.
- Structured persisted occurrence identities distinguish parent and snooze deliveries; repeated snoozes reuse one child identity.
- Alarm status is derived from capabilities and the persisted armed ledger. Exact-alarm denial is shown as approximate/degraded delivery, never as a simple “On.”
- Delete Personal Data runs one awaited purge transaction across occurrences, PendingIntents, notifications, work, signals, preferences, caches, widget state, and derived files.
- Signals older than 30 days are filtered at the DAO and physically pruned at startup, insertion, and low-frequency maintenance.
- No periodic widget network or bitmap work runs when no Circadiano widget is installed.

See [Alarm reliability](docs/alarm-reliability.md), [hardening report](docs/masterful-hardening-report.md), and [test report](docs/test-report.md).

## Product and data boundary

- Kotlin, Jetpack Compose, minSdk 26, target/compile SDK 36.
- No account, backend, cloud sync, advertising, analytics, Google Play Services, background location, or precise-location request.
- Local solar/circadian calculations remain useful offline.
- Approximate foreground location and place search are optional.
- Settings → Forecast source offers Open-Meteo (default), MET Norway and Offline. The forecast provider sees the device IP address and coordinates rounded to 0.02°. No developer proxy or embedded API key is used.
- Open-Meteo supports forecast UV, air quality and optional marine data. Forecast and marine refreshes normally reuse three hours of cache. Air quality uses six hours. Manual updates may refresh sooner.
- MET Norway provides foreground weather and clear-sky UV where available. Widgets use the saved forecast without polling MET Norway. Air quality and Coast are unavailable in this mode.
- Offline disables forecast and online place requests. The bundled GeoNames city search works in every mode. Online search requires selecting Open-Meteo and explicitly choosing Online on the Location screen.
- See the [privacy statement](docs/privacy-policy.md) for what each provider receives and stores.
- Protocol content is opt-in and public builds filter unapproved rules. Missing source content is a visible diagnostic, not an invented or silently empty pack.
- UVA, UVB, and Vitamin-D-effective times are deterministic modeled geometric windows. Forecast UVI is shown as separate environmental context and does not silently move those named reminder anchors.
- Circadiano does not diagnose, treat, or infer disease.

## Build and verify

Use JDK 17 and Android SDK/build-tools 36:

```sh
./gradlew \
  :core:test \
  :app:testPublicDebugUnitTest \
  :app:lintPublicRelease \
  :app:assemblePublicDebug \
  :app:assemblePublicRelease
```

Generate the checked dependency inventory and CycloneDX SBOM with:

```sh
./gradlew :app:generateDependencyInventory
```

Public and internal flavors keep application IDs `com.circadiano.app.public` and `com.circadiano.app.internal`. The hardened source is versionCode 22/versionName 0.2.2 (plus its flavor suffix). Release APKs produced by this source tree are unsigned unless an owner-controlled signing configuration is supplied outside the repository.

## APK provenance

The APK under `dist/` is retained as historical evidence. It is version 0.2.0-public, debuggable, and Android-debug signed; it is **not** asserted to be a current distributable release. Other historical APKs differ in version, signing, and protocol contents. Exact hashes and certificate findings are in [the test report](docs/test-report.md).

Never install over the owner’s existing app until its installed package name and signing-certificate SHA-256 have been compared with the proposed APK. This hardening pass did not inspect, uninstall, clear, or update a physical device.

## Ownership decisions

Circadiano source code uses the [MIT licence](LICENSE). Data, dependencies and other assets retain their own terms. See [third-party notices](THIRD_PARTY_NOTICES.md) and [asset provenance](ASSET_PROVENANCE.md). The [Zapstore checklist](docs/zapstore-readiness.md) covers signing and remaining owner checks.
