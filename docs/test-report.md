# Circadiano verification report

Current hardening run: 3 September 2026

Detailed scope: `docs/masterful-hardening-report.md`

## Current source verification

The definitive clean aggregate command completed successfully in 4m 19s (215 actionable tasks):

| Verification | Result |
|---|---|
| Core JVM | 44 tests / 7 suites; 0 failures, errors, or skips |
| Public app JVM | 55 tests / 10 suites; 0 failures, errors, or skips |
| Public instrumentation source | 11 tests compiled successfully; runtime not executed because no Android target was attached |
| Public release lint | Pass with 0 errors and 42 non-blocking warnings |
| Assembly | Public/internal debug and release variants all passed |
| Dependency evidence | Resolved inventory and CycloneDX 1.5 SBOM regenerated; 101 runtime components |

The Android instrumentation source set compiled against API 36. It includes five Compose interaction tests, three Room migration tests, two primary-widget registration/layout tests, and one complete purge-postcondition integration test. No emulator, Android system image, adb target, or physical device was available, so these tests were not executed in this pass.

## Current artifact metadata

| Generated artifact | Bytes | SHA-256 | Signing |
|---|---:|---|---|
| Public debug | 22,427,011 | `bc671a5081ca54a65d6a49f9d1928585fefefad8dca524d519853aea6cba9b5f` | v2 Android Debug; cert SHA-256 `266c9b3299a9e153ac265dd189815cdb7afebf786bfdad28026c45d4466df5e9` |
| Public release | 2,675,681 | `cb388dcd9de3899ffdd9e202d6e7f3109093b4585e7e6d4851daa5721bd7402f` | Unsigned, as expected |
| Internal debug | 22,427,011 | `8f13b481dd70796127a816f4cf53f6aa7d8239cfe13410be0ab157e40cf06f24` | v2 Android Debug; same final debug certificate |
| Internal release | 2,675,669 | `736079271a0628b7ec6776f51ff14da46e5756692284a6f678ae9ae6f52f0876` | Unsigned, as expected |

Both final releases embed verified source revision `eb364174bfc49f09cfe04028309d0d09a95ca545`. All four include the identical 5,578-byte protocol asset with SHA-256 `9daa785717579b2c583c99751cf4f7e8c1660ea324c74c6584367f84643a8769`.

The public application ID remains `com.circadiano.app.public`; internal remains `com.circadiano.app.internal`. The hardened source uses versionCode 21/versionName 0.2.1 with its flavor suffix, distinguishing it from retained 0.2.0 evidence. minSdk 26 and target/compile SDK 36 are unchanged. Release minification and resource shrinking are enabled. The generated release artifact is intentionally unsigned; no private key was created or exposed.

## Historical APK inspection

| Retained artifact | SHA-256 | Evidence |
|---|---|---|
| `dist/Circadiano-Android-MVP-0.2.0-public.apk` (22,829,716 B) | `7d6973896e4b294ea5fb95b266cbdcd0342fbc45aa4ca3bf8feeb06d3d072820` | package `com.circadiano.app.public`; code/name 20/0.2.0-public; min/target 26/36; debuggable; v2 Android Debug signature cert SHA-256 `3af50cab6e0515f478413e79786958671913b2cae67037defe537bb1e7465069`; 5,578-byte protocol asset. |
| `design-qa/performance/...aligned.apk` (1,789,067 B) | `2e2d85cfb10adda65e851a204e5fc198855a7cb1cdbd8ac0cc94aac0df342e7e` | package same; code/name 1/0.1.0-mvp-public; non-debuggable; unsigned; 79-byte empty protocol asset. |
| `design-qa/performance/...benchmark.apk` (1,805,262 B) | `f4a936107d08bc46a2abd82a5b70070bdda1edf496579c75b9ffea64240c585f` | package/version same as aligned; non-debuggable; v2/v3 Android Debug signature with same cert; 79-byte empty protocol asset. |

These artifacts are contradictory historical evidence, not equivalent releases. Size alone was not used to label them. The old report’s 0.1.0 path/hash does not identify the current `dist/` binary and is superseded by the inspection above.

## Historical runtime evidence (not rerun)

The previous 18 July 2026 report recorded five passing Compose tests and a 508 ms production-like minified cold launch on an API 36 emulator, plus visual checks on a 360×800 surface. Those observations apply only to that older source/artifact context. They are not claimed for the hardened build.

## Safe-device boundary

No physical Circadiano package was inspected, installed, uninstalled, stopped destructively, or cleared. Installed package names and certificate SHA-256 are unknown. Any future in-place install is blocked until both installed/proposed package and certificate match; otherwise use an emulator or dedicated test application ID.

## Not yet tested

API 26/31/33/34/36 runtime behavior, real exact/inexact alarm timing, lock/full-screen/notification capability matrices, process kill/reboot/Doze/battery saver, service timeout/audio/DND, notification actions, complete destructive purge, TalkBack/200% font/landscape, and new performance measurements remain hardware tests. See the hardening report for the exact list.
