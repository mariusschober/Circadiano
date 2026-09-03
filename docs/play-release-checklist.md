# Optional future publication checklist

Circadiano is currently hardened for the owner’s personal daily use. This is not a Google Play, F-Droid, Zapstore, or commercial-launch workstream, and none of the items below block private source-built use.

## Owner and distribution decisions

- [ ] Choose the application’s own licence. This repository deliberately does not choose one.
- [ ] Confirm authorship/reuse rights for the Canary sunrise image and owner-supplied protocol wording/references.
- [ ] Decide whether the protocol pack should be distributed publicly; keep it opt-in and subject to its approval fields.
- [ ] Establish and protect an owner-controlled production signing/upload identity. Do not replace the identity of an installed app.
- [ ] Put future distributable artifacts on tagged GitHub Releases rather than treating ambiguous binaries in the source tree as current.

## Provider and policy review at the time of publication

- [ ] Re-evaluate Open-Meteo’s then-current terms for the intended distribution and traffic. Direct access is retained for current personal use; this pass did not deploy a proxy or assume that one is automatically required.
- [ ] Add publisher legal identity, contact, jurisdiction, and a hosted final privacy-policy URL.
- [ ] Complete only the store declarations that actually apply at that time, including data safety, general-wellness wording, exact alarms, and full-screen intent.
- [ ] Review target-SDK behavior and current Android/store policy close to submission rather than relying on this dated checklist.
- [ ] Generate and review an updated dependency inventory, SBOM, vulnerability scan, third-party notices, and asset provenance.

## Hardware release validation

- [ ] Before any owner-device install, enumerate installed Circadiano packages, inspect the installed APK, and compare installed/proposed certificate SHA-256 values.
- [ ] Run alarm receipt, lock-screen/full-screen denial, notification actions, process kill, reboot, Doze/battery saver, invalid custom URI, and 20-minute timeout cases on dedicated test installs.
- [ ] Execute destructive purge tests only on an emulator or dedicated test application ID.
- [ ] Validate API 26, 31, 33, 34, and 36; 360×800 and a modern tall phone; 200% font scale; long place names; TalkBack; touch targets; contrast; landscape; offline/provider failure; and polar day/night.
- [ ] Measure release cold start, alarm/service behavior, widget allocation/render duration, idle wakeups, and memory on representative hardware.

## Enforced in the current source

- Public/internal flavor separation and existing application IDs.
- minSdk 26 and target/compile SDK 36.
- Approximate foreground location only; no Google Play Services dependency.
- No account, backend, analytics, advertising, cloud sync, or background precise location.
- Physical 30-day signal retention and a complete personal-data purge coordinator.
- Structured, persisted reminder definitions and alarm occurrence ledger.
- Immediate parent recurrence, idempotent delivery, service-owned ringing, bounded timeout, structured snooze, truthful degraded scheduling, and recovery reconciliation.
- Widget work conditioned on installed providers; lazy marine loading and independently cached AQI.
- Health-adjacent data and derived widget/export artifacts excluded from backup.

The detailed current verification boundary is in `docs/masterful-hardening-report.md`. A checked box must mean evidence exists; code presence alone is not a test result.
