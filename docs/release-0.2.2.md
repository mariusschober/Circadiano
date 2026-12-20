# Circadiano 0.2.2 for Android

[Get it on Zapstore](https://zapstore.dev/apps/com.circadiano.app) · [GitHub download and checksums](https://github.com/mariusschober/Circadiano/releases/tag/v0.2.2) · [Screenshots](../README.md#circadiano)

## What changed

**Today** opens directly on the solar day. Tap the place to change cities, the gear to open Settings or the check-in button when you want to log a signal. Returning keeps your scroll position. Forecast cards show the provider and local update time. Coast groups events by the selected city’s date.

The background clock stops when the activity leaves the screen. Late location and forecast responses can no longer replace a newer selection. The [six widgets](../README.md#home-screen-widgets) adapt to their size. Compact controls show the essential value, wide cards add context and the Day and Rhythm timelines share a 24-hour scale. Taps lead to the relevant screen. Reminders retain their enabled state when edited. The ringing alarm now posts its controls separately from the startup notification. The full-screen view respects system colors and provides larger buttons. See [alarm recovery](alarm-reliability.md) for restart and snooze behavior.

Kruse timing remains optional and off by default. The public pack omits the cold immersion prompt. The solar day works with the pack disabled.

Choose **Settings → Forecast source**.

| Source | Available data | When it connects |
| --- | --- | --- |
| Open-Meteo (default) | Weather, UV, air quality and optional marine conditions | App use, manual refresh and relevant widgets. Three-hour weather and marine cache, six-hour air quality cache. |
| MET Norway | Weather and clear-sky UV where available | App in use only. Widgets reuse stored forecasts. Manual refresh respects server expiry. |
| Offline | Local astronomy, schedules, signals, alarms and city search | No weather, marine or place search requests. |

City searches use a built-in list of 34,298 places. The list includes larger cities and administrative centers. If a smaller place is missing, choose a nearby city, use approximate device location or select **Online** on the Location screen when Open-Meteo is selected.

The app presents cached forecast values for the local hour. Switching providers does not automatically contact a different service if the chosen source fails. Rate limits and service-unavailable responses trigger a saved cooldown. Deleting personal data preserves the theme and source choice.

## Testing on a phone

The build named Circadiano QA installs separately as `com.circadiano.app.public.qa`. Only the QA APK is required to try the app. It has a separate data directory. Use a disposable QA installation for automated tests, which include deleting QA data.

1. Add Day, UV and Coast widgets. Change the source to MET Norway. Confirm the weather credit, clear-sky label, hidden manual widget refresh and Coast explanation. Open Today again after the forecast expires.
2. Select Offline, return to Today, restart and search for São Paulo with airplane mode on. Verify local time, sunrise, alarms and widget behavior. Never use a new test build as your only alarm.
3. Return to Open-Meteo and open Coast. Check a coastal city and an inland one. Compare foreground and widget values after a location change, a midnight rollover and a manual refresh.
4. Check the [device matrix](android-review.md) before release. The manual GitHub workflow `device-qa.yml` targets emulators on API 26, 31, 33, 34 and 36. It does not publish any APK.

For signing, provider obligations, rights and outstanding release checks see [Zapstore readiness](zapstore-readiness.md).

## Verified release

The release package is `com.circadiano.app`, code 22, version `0.2.2-public`. It installs beside the historical debug package `com.circadiano.app.public`. No settings or check-ins transfer automatically. Keep the old app if you need its data. Check for duplicate alarms if you use both.

* Source [546de14](https://github.com/mariusschober/Circadiano/commit/546de1412ab6e69facd910ef6e0599800dc4a94a) is embedded in the signed APK.
* APK SHA-256 `18d72aef468a0645da29068b5768949ff3bef0bae131b7c8866ef4844b3e0f33`
* Signing certificate SHA-256 `00884ce804d496de5c2edf9b0aa24c3a81240fdb53c5ba109ee55386f17237dc`
* 44 core and 75 Android JVM tests passed with no skips. All 12 instrumentation tests passed on the TCL, including Room migrations, widget layouts and deletion of synthetic data. Release lint reported 0 errors and 55 warnings. Regenerating the inventory and 101-component SBOM produced no changes.
* The single non-debuggable APK passed Android v2 and v3 signature verification, ARM64 and 16 KB ZIP alignment checks. Preflight rejected both a wrong pin and a repeated version code.
* The TCL accepted an in-place replacement signed by the same certificate. The installed APK matched the signed file byte for byte. The original 0.2.0 package, install and update times and APK were unchanged.

On 20 December 2026 both the public GitHub APK and the APK served through Zapstore were downloaded independently, signature-checked, installed over the existing production build on the TCL and read back byte for byte. Both matched the SHA-256 above. The Zapstore download was installed via ADB. The Zapstore client installation flow was not exercised.

See the [device measurements](android-review.md) and [publication status](zapstore-readiness.md).
