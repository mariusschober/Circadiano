# Asset provenance

Audited 2026-09-03. The MIT licence covers application code. Non-code assets are recorded separately.

| Asset | SHA-256 | Provenance and status |
|---|---|---|
| `app/src/main/res/drawable-nodpi/circadiano_canary_sunrise.jpg` (1080×715) | `f574a0ca9f15ba3b411eecf5d478e0e4c3bd5f99f3e46777a851ac3b0dadcc7c` | Derived application image corresponding to the larger source asset below. Original creator, creation method, and reuse rights are not recorded in Git history. **Owner action: confirm authorship/rights before any public distribution.** |
| `design-qa/source-assets/circadiano_canary_sunrise-original.png` (1541×1020) | `4871dd2b8928adc5f321e8c2f4ded221d8c21b0ff7fa989b2973a368500851c1` | Source image retained as QA evidence. Provenance is unknown in the repository. **Owner action required before public distribution.** |
| `app/src/main/res/drawable/*.xml` (`ic_launcher_foreground`, `ic_refresh`, `widget_refresh_card`) | Text XML; hashes are tracked by Git | Repository-authored vector/shape definitions as far as history shows; no external source is identified. Owner should confirm authorship if publishing. |
| Adaptive launcher XML under `mipmap-anydpi*` | Text XML; hashes are tracked by Git | Repository-authored composition of the launcher foreground/background as far as history shows. |
| Widget layouts and provider metadata under `res/layout` and `res/xml/widget_*_info.xml` | Text XML; hashes are tracked by Git | Repository-authored Android layout/provider metadata. No external artwork is embedded. |
| Colors, themes, strings, and day/night widget colors under `res/values*` | Text XML; hashes are tracked by Git | Repository-authored product copy and style resources. |
| `backup_rules.xml` and `data_extraction_rules.xml` | Text XML; hashes are tracked by Git | Repository-authored platform policy metadata. |
| Room schemas under `app/schemas/` | Generated JSON metadata | Generated from repository Room entities/migrations and retained for migration verification. |
| `app/src/main/assets/protocol/schema.json` | `ba8a28f39600efc3fe821cd9a6fa6db39773e6607b3da5d5356ecf56b04cbc77` | Repository-authored validation schema. |
| Public and internal `protocol/kruse_v1.json` | `9daa785717579b2c583c99751cf4f7e8c1660ea324c74c6584367f84643a8769` | Identical authentic source files present since the initial imported commit. Health-adjacent source wording and cited references are owner-supplied; the app keeps this content opt-in. Ownership/republication rights remain an owner decision. |

## Offline cities added in 0.2.2

The bundled `app/src/main/assets/cities.tsv` contains 34,298 rows from [GeoNames cities15000](https://download.geonames.org/export/dump/cities15000.zip), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The input ZIP SHA-256 was `1dd52cd8b0e6017b49adae91d4a69381af7480e2f1df8883438094d1991ec9f8`. The upstream archive changes daily. Run `python3 scripts/build-city-index.py /path/to/cities15000.zip` to refresh it. The script selects names, country, rounded coordinates and time zone, orders cities by population and drops entries without a name or zone.

No bundled font files were found. The unused `ui-text-google-fonts` dependency was removed; the app uses platform/Compose typography.

Existing APKs under `dist/` and `design-qa/performance/` are retained as provenance evidence. They are build artifacts, not source assets and not asserted to be current releases.
