# Circadiano Android

Circadiano is an offline-first circadian day compass anchored to local solar time. The public build provides astronomical timing, forecast UV/AQI context, optional personal signals, configurable eating/focus/workout/sleep windows, reminders, wake alarm, coast details when near the sea, and homescreen widgets—without an account.

## Latest APK

`dist/Circadiano-Android-MVP-0.2.0-public.apk`

## Highlights

- Zero-input Today screen: solar phase, daylight rail, NEXT recommendation (expandable why), next-window countdown, light/UV windows, rhythms (including Vit D and overnight sleep bar), eating window card, coast, fasting timer, wake alarm, settings card.
- Optional morning check-in and Add signal (meal/exercise only when chosen; feelings with selected chips).
- Sleep schedule: wake at sunrise/dawn or fixed bed; preferred duration with 90-minute cycle emphasis; wake alarm at schedule wake time.
- Eating window: first meal offset after sunrise (default +2 h; timing pack can default to sunrise).
- Optional Kruse timing protocol (Settings toggle with one-time enable dialog).
- Widgets: Circadiano Day (primary), Next, UV, Rhythm, Coast, Add signal.
- The primary widget shows a live clock in the saved place's solar zone (TextClock; refreshed locally, no network), re-renders the day compass every 30 minutes in the background, and offers a manual refresh button plus an "updated/cached" timestamp so the age of the preview is always visible. In dark mode it uses a separate dark render of the PNG with a matching dark container.

## Build

JDK 17, Android SDK 36, Gradle 9.3.1.

```sh
./gradlew :core:test :app:assemblePublicDebug
```

With bundled toolchain:

```sh
JAVA_HOME="$PWD/.toolchains/jdk-17.0.19+10/Contents/Home" \
GRADLE_USER_HOME="$PWD/.gradle" \
ANDROID_SDK_ROOT="$PWD/.android-sdk" \
./.toolchains/gradle-9.3.1/bin/gradle \
  :core:test :app:assemblePublicDebug
```

## Data boundary

- No account, ads, analytics, or cloud sync.
- Optional signals on-device, pruned after 30 days.
- Rounded coordinates for weather, AQI, and marine only.
- Health-adjacent data excluded from Android backup.

## Release

See `docs/play-release-checklist.md`. Production still needs Open-Meteo commercial licence, Worker proxy, publisher privacy URL, Play declarations, and production signing. The public flavor includes an **opt-in** protocol pack (not empty); store listing should describe general-wellness timing and the optional pack.
