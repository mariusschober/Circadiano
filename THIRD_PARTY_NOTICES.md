# Third-party notices

This inventory covers the dependencies resolved on 2026-09-03. The exhaustive, configuration-specific coordinates are in `docs/dependencies/resolved-inventory.txt`; regenerate both that inventory and the CycloneDX SBOM with:

```sh
./gradlew :app:generateDependencyInventory
```

Circadiano application code is MIT-licensed. Third-party components and data retain their own terms.

## Data

* [GeoNames](https://www.geonames.org/) provides the [cities15000 extract](https://download.geonames.org/export/dump/cities15000.zip) under [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The offline index selects columns, lowercases ASCII names, sorts by population and rounds coordinates. Online geocoding uses the same source through Open-Meteo.
* [Open-Meteo](https://open-meteo.com/en/licence) provides forecast data under CC BY 4.0. Air quality includes [CAMS ENSEMBLE](https://open-meteo.com/en/docs/air-quality-api). [Marine models](https://open-meteo.com/en/docs/marine-weather-api) include Copernicus Marine Service. The app converts units, rounds readings, presents hourly samples and derives sea-level trends and extrema. Marine estimates are unsuitable for navigation.
* [MET Norway](https://api.met.no/doc/TermsOfService) provides [Locationforecast](https://api.met.no/weatherapi/locationforecast/2.0/documentation) under CC BY 4.0. Circadiano selects forecast samples, converts UTC to local time and formats units. Clear-sky UV is distinct from observed exposure.
* These licences cover data. The hosted services have their own usage terms. No provider endorses Circadiano.

## Runtime code

| Components | Resolved versions | Licence / notice |
|---|---:|---|
| AndroidX Activity, Annotation, Collection, Compose, Concurrent, Core, DataStore, DocumentFile, Emoji2, Glance, Graphics, Lifecycle, Room, SavedState, SQLite, Startup, Tracing, Transition, Window, WorkManager and supporting AndroidX modules | See resolved inventory; principal versions Activity 1.13.0, Compose 1.11.3 / Material3 1.4.0, DataStore 1.2.1, Lifecycle 2.10.0, Room 2.8.4, WorkManager 2.11.1, Glance 1.1.1 | Apache License 2.0; Copyright The Android Open Source Project contributors. <https://www.apache.org/licenses/LICENSE-2.0> |
| Kotlin standard library | 2.3.21 | Apache License 2.0; Copyright JetBrains and Kotlin contributors. |
| kotlinx.coroutines | 1.10.2 | Apache License 2.0; Copyright JetBrains and contributors. |
| kotlinx.serialization | 1.9.0 | Apache License 2.0; Copyright JetBrains and contributors. |
| Okio | 3.9.1 | Apache License 2.0; Copyright Square, Inc. and contributors. |
| Guava `listenablefuture` compatibility artifact | 1.0 | Apache License 2.0; Copyright Google LLC. This is the empty compatibility artifact used to avoid Guava variant conflicts. |
| JetBrains annotations | 23.0.0 | Apache License 2.0; Copyright JetBrains. |
| JSpecify annotations | 1.0.0 | Apache License 2.0; Copyright JSpecify contributors. |
| Protobuf-derived lite code shaded by AndroidX DataStore and Glance (`*-external-protobuf`, `*-proto`) | AndroidX 1.2.1 / 1.1.1 | BSD 3-Clause; Copyright Google LLC. |

## Core-library desugaring

`com.android.tools:desugar_jdk_libs:2.1.5` is used by the Android build. The desugar library project is distributed under Apache License 2.0. It also contains library code derived from OpenJDK. Those OpenJDK-derived portions retain their applicable **GNU General Public License, version 2, with the Classpath Exception** notices. See the source distribution's `LICENSE`, `LICENSE.modules`, and per-file headers: <https://github.com/google/desugar_jdk_libs>.

This distinction matters: the OpenJDK-derived portions are not being relabelled as Apache-only code.

## Test and build-only code

| Components | Resolved versions | Licence / notice |
|---|---:|---|
| AndroidX Test, Espresso and Compose UI test | See resolved inventory | Apache License 2.0; Copyright The Android Open Source Project contributors. |
| JUnit 4 | 4.13.2 | Eclipse Public License 1.0; <https://www.eclipse.org/legal/epl-v10.html> |
| Hamcrest | 1.3 | BSD 3-Clause; Copyright Hamcrest contributors. |
| JSON-java | 20250517 | JSON License; Copyright JSON.org. Test runtime only. <https://github.com/stleary/JSON-java/blob/master/LICENSE> |
| JavaWriter | 2.1.1 | Apache License 2.0; Copyright Square, Inc. |
| `javax.inject` | 1 | Apache License 2.0. |
| JSR-305 annotations | 2.0.2 | BSD-style licence; Copyright FindBugs contributors. |

## Packaging note

The build no longer strips generic `META-INF/AL2.0` or `META-INF/LGPL2.1` resources as a substitute for attribution. This file must be reviewed whenever resolved dependencies change, and release engineering must retain any licence/notice resources required by the actual packaged artifacts.
