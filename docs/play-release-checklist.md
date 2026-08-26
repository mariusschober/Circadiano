# Play release gate

The current artifact is a functional MVP for local/internal testing. It is not yet a Play-signed public release.

## Required before public submission

- [ ] Obtain the appropriate Open-Meteo commercial licence.
- [ ] Deploy the stateless Worker proxy and replace the production forecast base URL; keep provider credentials out of the APK.
- [ ] Add publisher legal identity, contact, jurisdiction, and hosted privacy-policy URL.
- [ ] Complete Google Play Health Apps declaration and Data Safety form using the verified data boundary.
- [ ] Record the general-wellness/medical disclaimer in the store listing.
- [ ] Confirm store listing describes the optional Kruse timing pack (user-enabled, one-time dialog on enable). Product-owner enabled public pack rules are opt-in only—not silent defaults.
- [ ] Review exact-alarm and full-screen-intent declarations against the current Play policy and the app's user-created alarm use case.
- [ ] Create and protect a production upload key; generate an Android App Bundle signed through the release process.
- [ ] Run closed-track validation on a lower-end physical device and a current flagship.
- [ ] Confirm accessibility at 200% text scaling, TalkBack traversal, long location names, and both light/dark system themes on physical hardware.

## Already enforced in code

- Public/internal product flavors and public filtering of unapproved protocol rules.
- Approximate foreground location only; zero-input fallback remains usable.
- On-device 30-day optional-signal retention and instant deletion.
- No account, advertising, behavioral analytics, cloud sync, or background location.
- Health-adjacent data excluded from backup and device transfer.
- Rounded coordinates for forecast and marine requests.
- Exact-alarm denial falls back to a normal reminder.
- Solar/rhythm alarms re-anchor after reboot, app replacement, time/date/time-zone change, location change, and each firing.
