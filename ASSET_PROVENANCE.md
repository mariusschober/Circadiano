# Asset provenance

Updated 2026-12-20. The MIT licence covers application code. Non-code assets are recorded separately.

| Asset | SHA-256 | Provenance and status |
|---|---|---|
| `app/src/main/res/drawable-nodpi/circadiano_canary_sunrise.jpg` (1080×720) | `c1988d1193a6dbea088e3f2da8d5c48d83f9b1b319d3b65f1f6dd1e216efdba3` | New illustration generated for Circadiano with OpenAI image generation on 2026-12-20. Text-only input, scaled and exported as JPEG with macOS sips. [Generation prompt](#sunrise-illustration). |
| `design-qa/source-assets/circadiano_canary_sunrise-original.png` (1541×1020) | `4871dd2b8928adc5f321e8c2f4ded221d8c21b0ff7fa989b2973a368500851c1` | Historical QA reference only. Rights are unknown. Excluded from the APK and new screenshots. |
| `app/src/main/res/drawable/*.xml` (`ic_launcher_foreground`, `ic_refresh`, `widget_refresh_card`) | Text XML; hashes are tracked by Git | Repository-authored vector/shape definitions as far as history shows; no external source is identified. Owner should confirm authorship if publishing. |
| Adaptive launcher XML under `mipmap-anydpi*` | Text XML; hashes are tracked by Git | Repository-authored composition of the launcher foreground/background as far as history shows. |
| Widget layouts and provider metadata under `res/layout` and `res/xml/widget_*_info.xml` | Text XML; hashes are tracked by Git | Repository-authored Android layout/provider metadata. No external artwork is embedded. |
| Colors, themes, strings, and day/night widget colors under `res/values*` | Text XML; hashes are tracked by Git | Repository-authored product copy and style resources. |
| `backup_rules.xml` and `data_extraction_rules.xml` | Text XML; hashes are tracked by Git | Repository-authored platform policy metadata. |
| Room schemas under `app/schemas/` | Generated JSON metadata | Generated from repository Room entities/migrations and retained for migration verification. |
| `app/src/main/assets/protocol/schema.json` | `ba8a28f39600efc3fe821cd9a6fa6db39773e6607b3da5d5356ecf56b04cbc77` | Repository-authored validation schema. |
| Internal `protocol/kruse_v1.json` | `9daa785717579b2c583c99751cf4f7e8c1660ea324c74c6584367f84643a8769` | Owner-supplied source retained for internal builds. |
| Public `protocol/kruse_v1.json` | `9e459086f31038ab10505934c30dbc4c01ff90cd5e79151244ee6e4c51d42d59` | Owner requested opt-in inclusion. Five entries from the internal pack, excluding KRUSE-004. See the [claim ledger](governance/claim-ledger.md). The review flags reflect product-owner decisions. The owner confirmed distribution rights for the five included entries on 20 December 2026. Independent clinical review has not been established. |

## Offline cities added in 0.2.2

The bundled `app/src/main/assets/cities.tsv` contains 34,298 rows from [GeoNames cities15000](https://download.geonames.org/export/dump/cities15000.zip), [CC BY 4.0](https://creativecommons.org/licenses/by/4.0/). The input ZIP SHA-256 was `1dd52cd8b0e6017b49adae91d4a69381af7480e2f1df8883438094d1991ec9f8`. The upstream archive changes daily. Run `python3 scripts/build-city-index.py /path/to/cities15000.zip` to refresh it. The script selects names, country, rounded coordinates and time zone, orders cities by population and drops entries without a name or zone.

No bundled font files were found. The unused `ui-text-google-fonts` dependency was removed; the app uses platform/Compose typography.

Historical APKs are documented in the [test report](docs/test-report.md). The screenshots under `docs/screenshots/` show the real app running on a TCL with manually selected cities. System bars have been cropped.

## Home-screen widgets

The widget icons and backgrounds are original Android vector and shape resources. The light and dark picker previews in `drawable*-nodpi/widget_*_preview.png` are Android AppWidgetHostView captures from an isolated Android 16 emulator using a manually selected Lisbon forecast. They show sample values. The Signal shortcut uses the same colors in both modes. The README uses separate hardware captures. Weather and marine credits are in [third-party notices](THIRD_PARTY_NOTICES.md).

## Sunrise illustration

> Create an original landscape illustration, wide horizontal 3:2, full bleed, no lettering. A quiet Atlantic sunrise from the Canary Islands, in refined modern travel poster style, screenprinted soft fine paper grain and flat layered shapes. An amber sun centered 79% from left and 46% down, soft apricot halo in the pale honey dawn sky fading into soft muted powder blue high above, a few delicate horizontal gold clouds at right. A thin long distant island on the horizon, layered warm terracotta and misty purple volcanic coastal headlands on the far right, gentle jade sea with sparse graphic streaks of shimmering gold reflection. The horizon is 60% down. Restrained elegant illustration with luminous subtle gradients and depth. The entire left two thirds and upper center should be very calm pale open sky suitable under dark app text. The bottom quarter should be restful light muted sea. No dark foreground, people, birds, boats, logos, words, borders, typography, UI, or lettering.
