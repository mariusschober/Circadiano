# Circadiano 0.2.2 for Android

## What changed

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

## Source transfer

A complete bundle can be cloned with `git clone -b review/android Circadiano.bundle Circadiano`. For an existing checkout, fetch the branch with `git fetch /path/to/Circadiano.bundle refs/heads/review/android` and review `git diff main...FETCH_HEAD`. The PWA remains on its own branch and does not contain these Android provider changes.

For signing, provider obligations, rights and outstanding release checks see [Zapstore readiness](zapstore-readiness.md).

## Verification for this build

* 44 core and 65 Android JVM tests passed with no skips. Regression tests cover offline access, provider cache separation, conditional requests and expiry, rate-limit delays, hourly data at midnight, cache budgets and city name matching.
* Public release, isolated QA and instrumentation builds succeeded. Lint reported 0 errors and 60 warnings, mostly Kotlin helpers, resource attributes and version recommendations. Build Tools verified ZIP alignment with 16 KB page support. The unsigned release includes arm64-v8a.
* A temporary, disposable certificate was used to verify signing and package checks. The checker rejected an incorrect pinned certificate and a repeated version code. The key and test-signed release were discarded. No production key was generated.
* zsp 2.2.0 read the listing and the temporary signed version 22 APK. Its read-only check reported no listing, published code 0 and no proof for that test certificate. The historical debug APK also returned no listing. A check with the owner's actual production certificate and an ownership claim are still required.
* No USB target or accelerated emulator was available in the cloud workspace. Hardware performance, widget layouts, notification delivery, alarm reliability and the instrumentation tests remain unverified. No GitHub workflow was triggered.
