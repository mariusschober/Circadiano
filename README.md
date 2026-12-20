# Circadiano

![Circadiano · Follow your local sun](docs/daylight.svg)

<p align="center">
  <strong>Plan your day around daylight, wherever you wake up.</strong><br>
  Free and open source for Android 8+. No account, ads or analytics.
</p>

<p align="center">
  <a href="https://github.com/mariusschober/Circadiano/actions/workflows/android-ci.yml"><img alt="Android verification" src="https://github.com/mariusschober/Circadiano/actions/workflows/android-ci.yml/badge.svg?branch=main"></a>
  <a href="LICENSE"><img alt="MIT license" src="https://img.shields.io/badge/license-MIT-35665b"></a>
  <a href="https://github.com/mariusschober/Circadiano/releases/tag/v0.2.2"><img alt="Download 0.2.2" src="https://img.shields.io/badge/Android-0.2.2-35665b"></a>
</p>

<p align="center">
  <a href="https://zapstore.dev/apps/com.circadiano.app"><strong>Get it on Zapstore</strong></a> ·
  <a href="https://github.com/mariusschober/Circadiano/releases/download/v0.2.2/Circadiano-0.2.2-22-public-546de14.apk"><strong>Download APK</strong></a> ·
  <a href="#choose-what-goes-online">Privacy</a> ·
  <a href="#build-and-contribute">Contribute</a> ·
  <a href="docs/release-0.2.2.md">Release notes</a>
</p>

<p align="center">
  <a href="docs/screenshots/today.png"><img width="31%" alt="Today in Lisbon with sunrise, forecast and rhythm chart" src="docs/screenshots/today.png"></a>
  <a href="docs/screenshots/settings.png"><img width="31%" alt="Choosing Offline in dark mode" src="docs/screenshots/settings.png"></a>
  <a href="docs/screenshots/coast.png"><img width="31%" alt="Coast with wave height, sea temperature and today's tides" src="docs/screenshots/coast.png"></a>
</p>

<p align="center"><small>Captured on a TCL T807D running Android 16 · <a href="docs/screenshots/day.png">Day details in dark mode</a></small></p>

## A day with Circadiano

Sunrise shifts through the year. Circadiano calculates solar times on your phone so you can see how much daylight is left and plan meals, exercise, focus and sleep around it.

| | |
| --- | --- |
| **Morning** | Open **Today** to see the current solar phase, what comes next and why. Check the actual scheduled wake time and delivery mode in **Alarm Health**. |
| **Daylight** | Put the Day or UV widget on your home screen. Check the forecast before heading out, or open **Coast** for marine conditions. |
| **Evening** | Follow twilight, start a fasting timer, record a personal check-in or set a reminder for tomorrow. |

Light windows are estimates based on solar geometry. They do not measure exposure or establish safe time in the sun. Circadiano is a general wellness tool.

## Home screen widgets

Long-press the home screen and choose **Widgets → Circadiano**. Resize a widget to see more detail. A small **UV** widget shows the current index. The wider version adds the forecast peak and time. **Day** puts sunrise and sunset on a 24-hour scale. Tap **Next** for the day plan, **Rhythm** for your schedule, **Coast** for marine conditions or **Add signal** to log a check-in.

<p align="center">
  <a href="docs/screenshots/widgets.png"><img width="40%" alt="All six Circadiano widgets at their compact sizes on Android" src="docs/screenshots/widgets.png"></a>
  <a href="docs/screenshots/widgets-wide.png"><img width="36%" alt="Wide Next, UV, Rhythm, Coast and Add signal widgets" src="docs/screenshots/widgets-wide.png"></a>
</p>

These are real Android widgets in a temporary test host on the TCL. Your launcher's grid and margins may differ. See [device measurements and limitations](docs/android-review.md#android-16-on-the-tcl-t807d).

## Try it on Android

[**Install from Zapstore**](https://zapstore.dev/apps/com.circadiano.app) · [**Download the 0.2.2 APK**](https://github.com/mariusschober/Circadiano/releases/download/v0.2.2/Circadiano-0.2.2-22-public-546de14.apk) · [Verify the download](https://github.com/mariusschober/Circadiano/releases/tag/v0.2.2)

Circadiano runs on Android 8 or later. If you download the APK directly, open it on your phone. If prompted, allow your browser or file manager to install the app. You can turn that permission off again after installation.

1. Choose a city from the 34,298 places bundled with the app or allow approximate location.
2. Open **Settings → Forecast source** and choose your preferred data source.
3. Add a widget from your launcher. Try a short test alarm while awake and keep your usual alarm enabled during testing.

If you used the old debug build, keep it to preserve your data. The signed app (`com.circadiano.app`) installs alongside `com.circadiano.app.public`. Check for duplicate alarms if you use both.

## Choose what goes online

Astronomy, schedules, city search and personal check-ins work offline. You can change providers at any time.

| Forecast source | What you get | Network behavior |
| --- | --- | --- |
| **Open-Meteo** · default | Weather, UV, air quality and optional marine conditions | App and widget refreshes reuse cached forecasts. Online city lookup is a separate opt-in. |
| **MET Norway** | Weather and clear-sky UV where available | Fetches while the app is open. Widgets reuse the saved forecast. |
| **Offline** | Local solar times, routines, timers and alarms | Disables forecasts and online city searches. |

Online forecasts send your IP address and coordinates rounded to 0.02° directly to the selected provider. Personal check-ins stay on the device. Read the [privacy statement](docs/privacy-policy.md) and [data credits](THIRD_PARTY_NOTICES.md).

## Build and contribute

Circadiano uses Kotlin and Jetpack Compose. The [core module](core) contains the calculations. The [Android app](app) handles storage, alarms, forecasts, screens and widgets.

```sh
./gradlew -PisolatedQa=true :core:test :app:testPublicDebugUnitTest :app:lintPublicRelease
./gradlew :app:assemblePublicRelease :app:generateDependencyInventory
```

For a separate **Circadiano QA** installation on an authorized USB device, run `./gradlew -PisolatedQa=true :app:installPublicDebug`. It keeps test data in `com.circadiano.app.public.qa`.

Gradle produces an unsigned release APK with `assemblePublicRelease`. The production key stays outside the repository. See the [Zapstore checklist](docs/zapstore-readiness.md) for signing and publication.

Found a bug? [Open an issue](https://github.com/mariusschober/Circadiano/issues/new) with your Android version, device model, steps and expected behavior. For widget issues include the launcher and widget size. Remove personal data and precise locations from screenshots and logs.

[Android design](docs/android-design.md) · [Device test plan](docs/android-review.md) · [Alarm reliability](docs/alarm-reliability.md) · [Dependency inventory](docs/dependencies)

---

Source code © Marius Schober and contributors, distributed under the [MIT license](LICENSE). Thanks to [GeoNames](https://www.geonames.org/), [Open-Meteo](https://open-meteo.com/) and [MET Norway](https://api.met.no/) for place and forecast data. See [asset provenance](ASSET_PROVENANCE.md) for separate rights and terms.
