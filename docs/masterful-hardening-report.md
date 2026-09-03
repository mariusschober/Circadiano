# Masterful personal-app hardening report

Date: 3 September 2026

Starting commit: `dd54708942269fdf8f593acb84bd9eebfb333c41`

Working branch: `codex/masterful-hardening-2026-09-03`

Final verified implementation commit: `eb364174bfc49f09cfe04028309d0d09a95ca545`

Documentation commit: the commit containing this report; its SHA is recorded in the final branch handoff because a commit cannot contain its own hash.

## Outcome and scope

This pass changed the application, not merely its roadmap. It hardened wake/reminder date selection, occurrence persistence and recurrence, service-owned alarm presentation, permission truthfulness, time-zone identity, structured reminder storage, purge/retention guarantees, state concurrency, widget work, forecast caching, daily UI hierarchy, dependency provenance, and CI.

The product boundary remains native Kotlin/Compose, offline-first, accountless, backendless, private, analytics-free, Google-Play-Services-free, approximately located only in the foreground, and split into public/internal flavors with unchanged application IDs. No APK was published and no production signing material was created.

Optional Storage Access Framework export/import was deliberately not added: it was subordinate to alarm reliability and would have expanded data-migration risk late in the pass. It remains a continuity option, not a correctness gap in the alarm work.

## Baseline evidence

Before editing, the repository was inspected without `git clean` or deletion. The starting tree had two branches (`main` and the newly created hardening branch), no tags, and history beginning with the imported source. Public/internal protocol assets were found in Git and on disk; no potentially untracked protocol content was removed.

Baseline host results:

| Check | Starting result |
|---|---|
| Core JVM tests | Pass |
| Public app unit task | `NO-SOURCE` |
| Public debug assembly | Pass |
| Public release assembly | Pass, unsigned |
| Public release lint | Failed: 8 errors, 45 warnings, 5 hints |
| Generated public debug APK | 22,178,614 bytes; SHA-256 `c54a7b3a7afc6ea0d60425dcb09b059ade11b94c9a15e2d6e099dcbcb59557d9` |
| Generated public unsigned release APK | 2,492,876 bytes; SHA-256 `c811fc7bdbb8ef4558565d5074cc3fb84f8c916ef8762e054cefad1bf4a59f6f` |

The merged-manifest and resolved-dependency inspections were performed as source/build evidence; final outputs are described below.

## Reproduced defects and implemented fixes

| Area | Reproduced evidence | Implemented invariant |
|---|---|---|
| 02:00 fixed-bed wake | Real `CircadianPlanner` test selected the later plan before the fix. | One shared resolver evaluates plan dates −1/0/+1 and chooses the earliest occurrence strictly beyond the 45-second future boundary. UI and scheduling use it. |
| Parent recurrence | Receive previously presented first and relied on dismissal/date recovery. | The next parent is persisted and armed before presentation; ordinary notifications recur without UI. Duplicate delivery is an atomic no-op. |
| Ringing lifetime | Activity owned/stopped audio. | Short-lived `mediaPlayback` foreground service owns `USAGE_ALARM` audio/vibration and an ongoing silent-channel notification; Activity is controller-only. |
| Snooze identity | `snooze-` string inference could mark a normal reminder as wake and nest IDs. | Persisted structured parent/child identities and stable request codes; one replaceable child per parent. |
| Alarm truth | Saved enabled Boolean could appear as On without a viable schedule. | Unified capability/status model reports calculated vs actually armed, exact vs approximate, zone, errors, last schedule/fire, active ring, and required action. |
| Time-zone identity | Fired-day logic used device zone while scheduling could use saved zone. | Every occurrence and duplicate key carries the schedule zone. Provider zone reconciles approximate location fixes. |
| Named spectral anchors | Visible Vitamin-D-effective context could be forecast-intersected while scheduler used geometry. | Named UVA/UVB/Vitamin-D-effective anchors and labels use the deterministic geometric model; provider UVI is separate context. |
| Protocol failure | Asset-load exceptions could become an unexplained empty list. | Authentic matching public/internal asset is hash-tested. Debug/internal fail visibly if missing; public production disables the pack with a diagnostic. No content was invented. |
| Purge gaps | Deletion did not own service, occurrence ledger, work, caches, widget state/files. | One serialized, awaited PurgeCoordinator clears and verifies all inspectable personal/derived state while retaining only theme. |
| Signal retention | Old rows were pruned only when another row was inserted and all rows were loaded. | DAO observes cutoff only; startup/insertion/daily maintenance physically prune; unknown enum values map tolerantly. |
| State races | Nested recomputes could outlive callers; signal insert slept 150 ms. | Suspendable mutex serialization prevents stale overwrite; observed repository completion replaces sleep; forecast/marine are single-flight and stale-location results are discarded. |
| Widget breadth | Every refresh rebuilt oversized assets/network regardless of installed widgets; XML and WorkManager overlapped. | One awaited coordinator inventories providers first, coalesces work, loads only required inputs, sizes by options, fingerprints full state/date/zone/freshness/dimensions, writes atomically, removes orphans, and uses WorkManager as the sole periodic mechanism only while widgets exist. |
| Exported refresh surface | Exported provider accepted custom refresh work. | Provider callbacks only repaint local snapshots; non-exported receiver validates installed widget ID and throttles immutable manual-refresh PendingIntents. |
| Forecast duplication | Fresh weather still fetched AQI; fallback could start a second AQI/full request; marine loaded broadly. | Separate 60-minute weather and AQI caches, one fallback path, cancellation-safe writes, 2 MiB/content-type/HTTPS/timeouts/User-Agent checks, lazy marine, and obsolete-row pruning. |
| Reminder persistence | Newline/pipe storage silently lost malformed/future values. | Versioned JSON with legacy migration, per-row recovery, safe optional/unknown fields, and retained corrupt payload diagnostics. |
| Daily hierarchy | Almost-everything-above-fold produced compressed typography/equal weight. | Scrollable Now → Next → Today hierarchy, progressive environmental/spectral detail, larger minimum type and touch targets, plus first-class Alarm Health and complete reminder controls. |

## Consequential test protection

Core tests cover real-planner fixed bedtime at 02:00, sunrise/dawn before/after, the strict 45-second rule, month/year and leap-day boundaries, spring gap/autumn overlap, zones on both sides of midnight/noon, solar polar day/night, and DST-local-date behavior.

App host tests cover:

- parent and notification recurrence before presentation, duplicate receipt, process-style recovery, boot-style re-arm, exact denial/revocation, enabled-without-armed attention, and foreground-service rejection fallback;
- ordinary/wake snooze separation, repeated stable snooze, saved-zone identity, collision-resistant persisted request codes, deterministic overlap queue/fallback replacement, timeout deadline, invalid/custom sound fallback, and delete-while-snoozed;
- reminder JSON round trip/migration/corruption/Unicode/delimiters/future fields;
- startup physical retention pruning and unknown signal type;
- recompute serialization and approximate-location zone retention;
- zero-widget decisions, type-specific work, full fingerprint invalidation, next-day same-minute invalidation, and manual refresh throttling;
- weather/AQI request counts, cached failure fallback, and cancellation-safe cache writes;
- non-empty matching protocol assets.

Instrumentation source covers Room 1→2→3 migrations, Today interactions, primary-widget layout/provider registration, and the full purge postcondition. It compiled, but could not run because this environment has no emulator, system images, adb target, or physical device.

## Final build verification

The definitive host command was:

```sh
../run-gradle-mirror.sh \
  :core:clean :app:clean \
  :core:test :app:testPublicDebugUnitTest \
  :app:compilePublicDebugAndroidTestKotlin \
  :app:lintPublicRelease \
  :app:assemblePublicDebug :app:assemblePublicRelease \
  :app:assembleInternalDebug :app:assembleInternalRelease \
  :app:generateDependencyInventory
```

The environment-specific wrapper supplies the available offline dependency mirror; the portable repository equivalent is the same task list through `./gradlew`. APK evidence was extracted with build-tools 36 `aapt`, `apkanalyzer`, `apksigner`, `unzip`, `sha256sum`, and the final merged manifests. `adb devices -l` reported no attached target.

| Gate | Final result |
|---|---|
| Clean aggregate command | Pass in 4m 19s; 215 actionable tasks (141 executed, 68 cache hits, 6 up-to-date). |
| `:core:test` | Pass: 44 tests in 7 suites; 0 failed/error/skipped. |
| `:app:testPublicDebugUnitTest` | Pass: 55 tests in 10 suites; 0 failed/error/skipped. |
| `:app:compilePublicDebugAndroidTestKotlin` | Pass: 11 instrumentation tests compiled against API 36; not executed because no target existed. |
| `:app:lintPublicRelease` | Pass: 0 errors, 42 warnings. Remaining warnings are non-blocking KTX/resource/icon/API hygiene, not suppressed alarm or platform failures. |
| Public/internal debug and release assembly | Pass for all four variants. Both release APKs are deliberately unsigned. |
| `:app:generateDependencyInventory` | Pass: regenerated all three configuration inventories and a CycloneDX 1.5 SBOM with 101 runtime components and artifact SHA-256 values. |

The build was cleaned with Gradle tasks, not `git clean`; owner files and historical evidence were preserved.

## APK, package, and signing provenance

| Artifact | Bytes | SHA-256 | Package/version | Debuggable | Signing | Protocol asset |
|---|---:|---|---|---|---|---|
| `dist/Circadiano-Android-MVP-0.2.0-public.apk` | 22,829,716 | `7d6973896e4b294ea5fb95b266cbdcd0342fbc45aa4ca3bf8feeb06d3d072820` | `com.circadiano.app.public`, 20 / 0.2.0-public | Yes | v2; Android Debug cert SHA-256 `3af50cab6e0515f478413e79786958671913b2cae67037defe537bb1e7465069` | Authentic 5,578-byte pack |
| `design-qa/performance/...aligned.apk` | 1,789,067 | `2e2d85cfb10adda65e851a204e5fc198855a7cb1cdbd8ac0cc94aac0df342e7e` | `com.circadiano.app.public`, 1 / 0.1.0-mvp-public | No | Unsigned | 79-byte empty pack |
| `design-qa/performance/...benchmark.apk` | 1,805,262 | `f4a936107d08bc46a2abd82a5b70070bdda1edf496579c75b9ffea64240c585f` | `com.circadiano.app.public`, 1 / 0.1.0-mvp-public | No | v2/v3; same Android Debug cert | 79-byte empty pack |
| Final generated public debug | 22,427,011 | `bc671a5081ca54a65d6a49f9d1928585fefefad8dca524d519853aea6cba9b5f` | `com.circadiano.app.public`, 21 / 0.2.1-public | Yes | v2; Android Debug cert `266c9b3299a9e153ac265dd189815cdb7afebf786bfdad28026c45d4466df5e9` | Authentic pack |
| Final generated public release | 2,675,681 | `cb388dcd9de3899ffdd9e202d6e7f3109093b4585e7e6d4851daa5721bd7402f` | `com.circadiano.app.public`, 21 / 0.2.1-public | No | Unsigned | Authentic pack |
| Final generated internal debug | 22,427,011 | `8f13b481dd70796127a816f4cf53f6aa7d8239cfe13410be0ab157e40cf06f24` | `com.circadiano.app.internal`, 21 / 0.2.1-internal | Yes | v2; same final Android Debug cert | Authentic pack |
| Final generated internal release | 2,675,669 | `736079271a0628b7ec6776f51ff14da46e5756692284a6f678ae9ae6f52f0876` | `com.circadiano.app.internal`, 21 / 0.2.1-internal | No | Unsigned | Authentic pack |

Size alone was not used to infer build type. `aapt`, `apkanalyzer`, `apksigner`, ZIP contents, SHA-256, manifest attributes, and protocol entries supplied the evidence. Release minification/resource shrinking is enabled in source; final R8 mapping, usage, and resources outputs exist, and the generated releases are unsigned. Both final release APKs embed source revision `eb364174bfc49f09cfe04028309d0d09a95ca545` in `META-INF/version-control-info.textproto`.

All three retained historical APKs request coarse location, network state/Internet, notifications, boot, schedule-exact-alarm, full-screen intent, vibration, foreground service, and WorkManager wake-lock capabilities; none requests precise/background location or `USE_EXACT_ALARM`. The large 0.2.0 artifact contains 19 dex files, is debuggable, and is therefore evidenced as a public debug build—not inferred merely from size. Its own exported components are the launcher plus six launcher-required widget providers; its alarm and recovery receivers are non-exported. The two 0.1.0 artifacts contain two dex files and are non-debuggable, consistent with a minified public-release lineage; the aligned copy is unsigned and the benchmark copy is that lineage re-signed with the historical debug certificate. Their recovery receiver was exported. Their VCS metadata says `NO_SUPPORTED_VCS_FOUND`, so no historical source commit is asserted.

The final merged manifests add only the narrow media-playback foreground-service permission needed by the service-owned ringer. The launcher and six widget providers remain the only app-owned exported components. `AlarmActivity`, both alarm receivers, `RingingService`, `RescheduleReceiver`, and the manual widget-refresh receiver are non-exported. AndroidX/WorkManager contributes its documented merged components and network/wake-lock permissions.

No physical-device package was available to inspect. Therefore the installed package/certificate remains unknown, no certificate-continuity claim is made, and no install/uninstall/data-clear command was run. Before any owner-device update, enumerate packages, pull/inspect the installed APK where possible, and compare its certificate SHA-256 with the proposed build.

## Protocol resolution

`app/src/public/assets/protocol/kruse_v1.json` and the internal counterpart have existed since the initial imported commit, are identical, contain 5,578 bytes, and have SHA-256 `9daa785717579b2c583c99751cf4f7e8c1660ea324c74c6584367f84643a8769`. Schema SHA-256 is `ba8a28f39600efc3fe821cd9a6fa6db39773e6607b3da5d5356ecf56b04cbc77`.

The search included tracked/untracked files, flavors, Git branches/history, local build output, and all retained APKs. The two smaller historical APKs prove an older empty pack; they are not the authentic current source. No health-adjacent content was fabricated.

## Privacy, deletion, and retention

The purge is serialized against alarm receipt/reconciliation so it cannot leave a freshly re-armed PendingIntent behind. It stops ringing, cancels every persisted operation, deletes the occurrence ledger, cancels notifications/all app WorkManager work, clears signals/preferences/location/protocol/fasting/caches/widget state/images/cache/export staging, repaints installed widgets empty, and verifies counts/files/preferences. Theme is the explicitly retained choice.

Room migration 2→3 preserves occurrences while adding schedule/receive timestamps. Signal queries exclude out-of-retention rows and maintenance physically deletes them without requiring insertion. Backup/data-extraction XML excludes the private database, preferences, widget images, cache/derived paths, and export staging.

## Measured work reduction

| Behavior | Before | After / evidence |
|---|---|---|
| Raw broad widget bitmap allocation | Primary light+dark 8,294,400 B; rhythm light+dark 5,529,600 B; Coast light+dark 2,016,000 B: **15,840,000 B (~15.1 MiB)** per broad pass even without relevant installed types | **0 B and 0 forecast requests when no widgets are installed** by pure decision test; only installed types render, dimensions are capped from provider options. Runtime allocation/duration awaits emulator measurement. |
| Widget periodic strategies | Six provider XML update periods plus broad WorkManager refresh | XML periods disabled. WorkManager is the sole periodic mechanism: one 30-minute cache-only redraw and one hourly connected provider refresh exist only while any widget is installed; both are canceled with the last widget. Live `TextClock` remains local. |
| Forecast calls for repeated fresh load | Weather cache could still trigger AQI; fallback could duplicate AQI | Unit-measured fake client: first weather load = 1 forecast + 1 AQI request; second fresh load = 0 requests. Failed weather fallback does not start a second AQI request. |
| Marine calls | Broad refresh paths could load Coast data | 0 unless Coast is opened or a Coast widget is installed. |
| Timeout/cancellation writes | Late work could populate stale cache or trigger another broad fallback | Cancellation propagates and unit test records no stale-location cache write; coordinator has one 12-second budget and does not issue a second full request. |
| Public debug APK | 22,178,614 B baseline | 22,427,011 B final: +248,397 B (+1.12%) for the occurrence ledger, service, purge, widget, UI, and diagnostic hardening. |
| Public unsigned release APK | 2,492,876 B baseline | 2,675,681 B final: +182,805 B (+7.33%) after R8/resource shrinking. |

No credible release cold-start, service latency, idle-wakeup, bitmap duration, or memory number can be produced without a runtime target. The July 2026 508 ms historical emulator measurement is retained as historical only and is not presented as a result of this code.

## Manifests, dependencies, and repository hygiene

Final merged public/internal manifests retain `INTERNET`, WorkManager-required network/wake-lock capabilities, `SCHEDULE_EXACT_ALARM`, `POST_NOTIFICATIONS`, `USE_FULL_SCREEN_INTENT`, `FOREGROUND_SERVICE`, and the narrow `FOREGROUND_SERVICE_MEDIA_PLAYBACK`. Alarm actions and manual widget refresh are non-exported. `USE_EXACT_ALARM`, background/precise location, Google Play Services, analytics, and broad unrelated permissions were not added.

Unused Google Fonts and Robolectric dependencies were removed. `kotlinx-serialization-json` remains because it powers structured reminder JSON. The repository now contains a reproducible resolved inventory, CycloneDX 1.5 runtime SBOM with artifact hashes, `THIRD_PARTY_NOTICES.md`, `ASSET_PROVENANCE.md`, and a modest secret-free CI workflow. No supported vulnerability scanner or GitHub security-alert API was available in the environment, so no automated vulnerability-clean claim is made; this is an explicit remaining check rather than a fabricated pass.

## Hardware/API coverage and remaining tests

Host compilation uses API 36 and core tests exercise platform-independent date behavior relevant to all supported versions. Runtime coverage on API 26, 31, 33, 34, and 36 is **not yet executed** in this environment.

Remaining dedicated-target evidence:

- real AlarmManager timing in exact and inexact modes, grant/revoke return flow, boot/package replacement/time/zone broadcasts;
- notification denied/granted, full-screen denied/granted, locked/unlocked, screen on/off, notification Dismiss/Snooze, and Activity Back/rotation/destruction;
- process kill after receipt/during service, service timeout, overlapping real audio, invalid/revoked custom URI, silent/vibration combinations, DND, battery saver, and Doze;
- destructive purge with installed widgets and active ringing on an emulator/dedicated ID;
- 360×800/tall/landscape, 200% font, long names, light/dark, TalkBack order, touch targets, contrast, offline/provider failure, and polar day/night;
- reproducible cold start, widget render allocation/duration/memory, forecast request count on device, periodic-work count, and idle background wakeups.

The source is substantially safer for personal daily use, but the owner should keep a separate proven alarm until the physical wake path has been exercised and certificate continuity is known.

## Owner-only decisions

1. Choose Circadiano’s application licence.
2. Establish/confirm the installed and future production signing identity; never replace it implicitly.
3. Confirm the sunrise image’s authorship/reuse rights and protocol-content republication rights before any public distribution.
4. Decide whether optional SAF export/import is desirable after alarm behavior has settled.
5. Decide whether any later publication is wanted; provider terms/store declarations must be evaluated then, not assumed now.

## Commit sequence

1. `fd09835` — fix: resolve wake alarms across adjacent plan dates
2. `f6e6424` — feat: persist alarm occurrences and reminders safely
3. `b1d4d0f` — feat: make alarm recurrence durable and service-owned
4. `de59bc1` — fix: recover and fail-safe alarm presentation
5. `43826ea` — fix: fail visibly when protocol source is unavailable
6. `eb36417` — feat: complete personal reliability hardening
7. `9fd07a7` — chore: add dependency provenance and CI
8. Documentation verification — the branch-tip commit containing this report; its exact SHA is supplied in the final handoff because a commit cannot embed its own hash.
