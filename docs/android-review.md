# Android review and handoff

## Branch decisions

Both remote topic branches were exactly one commit ahead of `main` (dd54708), with no commits behind it. Neither was merged. Recheck ancestry if upstream moves.

| Branch | Recommendation | Evidence |
| --- | --- | --- |
| `main` | Keep as the integration branch | The tracked MVP is debug-signed. Do not promote it to a release. |
| `codex/masterful-hardening-2026-09-03` (bbd7a20) | Include via `review/android` and retire after integration and validation | Adds Room migrations, durable alarm occurrences, ringing service, deletion, forecast caching, widget scheduling, tests and CI. The Android review builds directly on it. Merging both separately is redundant. |
| `devin/1789148493-circadiano-pwa` (14e77fa) | Keep separate if the web app is wanted. Otherwise archive before deletion. | All 55 files are under web/. The separate local `review/pwa-wake` (1accb8c) fixes a reproduced one-day wake error. The original 39 tests passed without catching it. All 40 now pass and the production build succeeds, with a large JS chunk warning. Browser alarms still depend on the app being open. Web geolocation can return precise coordinates, so review its privacy copy separately. |

No remote branch is redundant yet. After a history-preserving merge, check `git merge-base --is-ancestor <topic-tip> origin/main` before pruning. After a squash, compare the actual file changes. There was no remote merge, deletion, release or publication.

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

With full-size ARGB_8888 light and dark renders, the three chart pairs now total **10,656,000 bytes** vs **15,840,000 bytes** for the original 1080×960, 1080×640 and 900×280 defaults. This is a pixel-count calculation, not measured peak memory. Actual allocations depend on installed types and launcher dimensions.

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
