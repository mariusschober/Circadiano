# Android review and handoff

## Android 16 on the TCL T807D

20 December 2026 · Physical phone, 1080 × 2340 at 480 dpi. The first install used `scripts/tcl-qa`. QA, the new production package and the original debug installation have separate storage. The historical APK was byte-identical after testing. No user app was cleared or removed.

### Startup, scrolling and idle work

The comparison uses minified, debug-signed builds under the same isolated ID, with the original code at `766f23d` and the redesign at `eb0a943`. Only packaging and signing were adapted on the baseline. Both ran in dark mode, Offline, without a saved place or widgets, on USB power at 27–28 °C battery temperature. The subsequent alarm presentation patch does not change Today or widgets.

| Measurement | Original | Redesign |
| --- | ---: | ---: |
| Five cold starts, Android TotalTime (ms) | 320, 277, 279, 285, 329 | 282, 242, 252, 243, 249 |
| Median (ms) | 285 | 249 |
| Process PSS after last launch (KiB) | 95,815 | 82,741 |
| Janky / total app frames | 0 / 1,762 | 0 / 1,748 |
| Frame time p95 / p99 (ms) | 6 / 7 | 6 / 8 |

Each launch used `am start -W -S` with a two-second settling interval. After resetting frame statistics, three cycles of two swipes down and two back up used 430 ms gestures. Android's separate high-input-latency counter flagged all but one frame in **both** runs. These are rendering measurements. Touch-to-display latency remains unresolved. Five starts and one memory sample per build cannot predict other hardware.

In a separate 180-second background observation at `4bf841e`, Offline without widgets, the running process accumulated five CPU ticks (about 50 ms). Android's network byte counters for its UID were unchanged. USB power, the short interval and aggregate counters rule out a battery-life estimate. Overnight unplugged testing remains open.

### Six real widgets

A temporary Android AppWidgetHost bound the actual providers without rearranging the owner's home screen. At minimum sizes three widgets were initially blank. The redesign displayed all six. An optimized build also revealed that shrinking merged distinct widget classes. The release build now preserves those identities and CI checks the R8 mapping.

| Widget | Small slot (dp) | First content (ms) | Cached wide (ms) |
| --- | ---: | ---: | ---: |
| Day | 250 × 180 | 94 | 27 |
| Next | 110 × 40 | 644 | 37 |
| UV | 110 × 40 | 674 | 46 |
| Rhythm | 250 × 140 | 721 | 57 |
| Coast | 180 × 110 | 770 | 69 |
| Add signal | 110 × 40 | 801 | 81 |

The two timing columns use optimized QA at `eb0a943`. Each column records a single host launch with all six providers. Times run from host startup through the first non-null RemoteViews for that slot, including binding order. Synchronous view application took 3–13 ms for compact slots and 3–12 ms for cached slots at 335 dp width. These values exclude final display composition. See [compact](screenshots/widgets.png) and [wide](screenshots/widgets-wide.png) captures. Taps, resizing, repeated refresh, provider transitions and individual bindings were checked. Dark appearance and 140% fonts were also examined on an emulator. Stock launcher placement, TalkBack navigation and every OEM grid remain unverified.

The signed `546de14` APK also rendered all six at compact and wide sizes on the TCL. In a separate fresh compact host session the first updates arrived at 99, 856, 952, 1,103, 1,320 and 1,385 ms respectively, with 4–14 ms spent applying each view. These runs used different saved state and cannot isolate a signing or performance effect. The temporary host, its binding access and the instrumentation package were removed.

### Flows and limits

* **Today and Settings** — tested manual and approximate location, denial, missing place, theme, scrolling, day details, eating and wake schedules, a fasting timer and extension, check-ins, optional guidance and the deletion dialog. Destructive tests used synthetic data in the isolated package.
* **Providers** — observed live Lisbon weather, UV and Coast with Open-Meteo, clear-sky UV with MET Norway, and local São Paulo search and restart in Offline mode. Tested changing sources with widgets bound.
* **Alarms** — tested access states, disabled reminder edits, test alarm, snooze and dismissal on the TCL. See the [alarm evidence](alarm-reliability.md#test-boundary). Reboot and idle state checks used an emulator to protect the phone. Locked TCL delivery, DND, prolonged Doze, simultaneous physical alarms, a real overnight wake and long-term battery consumption remain open.
* **Automation** — all 12 instrumentation tests passed on the TCL in isolated QA. The [API 26, 31, 33, 34 and 36 matrix](https://github.com/mariusschober/Circadiano/actions/runs/50636858778) and [Android CI](https://github.com/mariusschober/Circadiano/actions/runs/50636859250) passed on the widget revision.

## Integration history

The Android work includes the full hardening change from [PR #1](https://github.com/mariusschober/Circadiano/pull/1) (`bbd7a20`). Historical debug and benchmark APKs were removed from the current source tree. Their hashes remain in the [test report](test-report.md).

[PR #2](https://github.com/mariusschober/Circadiano/pull/2) is a separate web app. Its wake resolver fix (`1accb8c`) covers a one-day error that the original 39 tests missed. All 40 tests passed and the production build succeeded with a large JS chunk warning. Browser alarms depend on the app being open. Review precise geolocation and privacy copy before distributing the web app.

## Changes beyond the hardening branch

| Area | Finding and change | Verification boundary |
| --- | --- | --- |
| Today | An eager column composed every card. Cards now enter a keyed lazy list. A background coroutine decodes the sunrise once per Today composition. Model calculation and alarm status reads leave the UI thread. | Compare first draw and scroll frames on the same handset. |
| Clock | Three minute-only labels ran independent second timers. They now read the minute clock. Inactive fasting counters stop ticking. The day model now invalidates at opening and closing times across rhythm and light windows. | Check rollover, transitions, DST, polar locations and background return. |
| Startup | Signals could request forecasts for a temporary location before preferences arrived. The initial state waits for both inputs. Foreground widget refreshes coalesce and preserve a pending change while a redraw is running. | Test saved-place cold start and rapid changes. |
| Search and Coast | Invalid coordinates or zones could persist. Results are filtered, stale matches hidden and empty results explained. Coast needed data before its entry was visible. Today now offers an explicit entry. Navigation from the widget also loads data and offers retry on failure. | Bad place records have regression coverage. Exercise both entry points offline and online. |
| Forecast | A malformed payload could replace a good cache entry. Weather, AQI and marine refreshes now parse before committing and use the prior cache on failure. | Regression test with empty JSON and a known valid cache. |
| Widget | Absolute canvas coordinates broke small charts. Text, clock and 48 dp refresh now have their own layout. The time shown for the next event is absolute so it does not count down against a stale redraw. Charts scale from fixed design coordinates. | Check small and large launcher slots, maximum font, dark mode and TalkBack. Chart contents remain rasterized. |
| Work | Static Add signal alone needs zero periodic jobs. Rhythm alone needs one local job. Forecast consumers retain local and connected jobs. Manual refresh uses unique work outside the broadcast lifetime. | Unit checks exercise job selection. WorkManager execution and delivery latency require device checks. |
| Privacy | Purge now presents progress, verified completion or a retry message. Search explains when the query leaves the device. Provider credits include CAMS ENSEMBLE. | Test purge only in an isolated installation, including active alarms and widgets. |

The 0.2.2 Day and Rhythm charts at 1080×300 and 1080×460 total **6,566,400 bytes** for both light and dark ARGB_8888 renders. The previous three pairs totalled **10,656,000 bytes**. This is a pixel-count calculation, not measured peak memory. Actual allocations depend on installed types and launcher dimensions.

## TCL and emulator verification

From a Bash terminal on the USB-connected computer with ANDROID_HOME set and the phone authorized, run the following. Choose ANDROID_SERIAL when several devices are attached.

```sh
"$ANDROID_HOME/platform-tools/adb" devices -l
./gradlew -PisolatedQa=true :app:assemblePublicDebug
scripts/tcl-qa app/build/outputs/apk/public/debug/app-public-debug.apk
```

The script verifies the APK is signed and labeled with package `com.circadiano.app.public.qa`, installs that separate package, restarts it three times and records timings, frame stats and memory in a temporary directory. It does not uninstall or clear any package. The QA app has independent data, notifications, alarms and widgets. Debug timing is for diagnosis. For performance claims use comparable release builds with identical location, network, display, battery and thermal conditions and enough repetitions to report median and p95.

1. Exercise first run with permission denied, manual city search, invalid input, long names, location change, offline fallback, Coast from Today and a widget, fasting, signal logging and return from Settings.
2. Add each widget alone, then together. Resize, rotate, change system theme and font, refresh twice, kill the app process, wait for updates and remove the final widget. Check time zone, stale data, click targets and WorkManager jobs. Capture launcher-side frames separately from app frames.
3. On dedicated test installs, cover alarm access granted and denied, notification/full-screen denial, locked screen, snooze, dismiss, reboot, time zone and DST changes, Doze, process death, overlapping alarms and timeout. Verify migration from an older same-signer database. Keep an independent wake alarm until tested.
4. Run instrumentation only against the isolated ID. The purge test intentionally clears its target data. Verify that cached files, notifications, scheduled work and ringing stay cleared. Repeat on API 26, 31, 33, 34 and 36 where possible.

See [Zapstore readiness](zapstore-readiness.md) for signing and publication gates.

## Verification record for 0.2.1

See the [0.2.2 release notes](release-0.2.2.md) for updated results.

JDK 17, Android SDK 36, Gradle 9.3.1. The public release and isolated debug build were verified from the application sources in a94e5c1. The subsequent change updates the instrumentation suite and this report.

* 44 core and 59 Android JVM tests passed with no skips. The isolated instrumentation APK compiled again after adding lazy scrolling, correcting obsolete labels and covering Coast entry. No instrumentation ran. The remote workspace had no USB bus, no adb target and no KVM.
* Public release lint completed with 0 errors and 58 warnings. These comprise 15 KTX suggestions, 14 unused attributes, 15 dependency or plugin version suggestions, 3 synchronous preference writes, 3 unused resources, 2 potential widget background overdraws, 2 monochrome icon suggestions and one each for resource access, orientation, plurals and an obsolete SDK conditional. Review overdraw on the launcher and preference durability before making mechanical changes.
* The unsigned public release is 2,726,309 bytes, code 21, ARM64 included. Build Tools 36.0.0 confirmed 16 KB ZIP alignment. SHA-256 before signing is `d23e75bd69ed54dab69cd9085f05630e77219b21ba537b65b60b2094b2b0987f`. Signing changes this digest. Preflight rejected the historical debug APK, isolated package and unsigned release. The positive production path needs the owner’s signed APK.
* The isolated QA APK is 22,445,027 bytes. Its verified debug signature is for testing only. File SHA-256 is `3bc6b576019d6ec59765ae69b2081e85ea2bbde8ee5f8feed7d7dbb4a34a3341`.
* No device performance multiplier, alarm reliability, launcher rendering, end-to-end deletion, production signer or catalog acceptance has been established.
