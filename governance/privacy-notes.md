# Privacy and data boundary

- Circadiano has no account, advertising SDK, behavioral analytics, or cloud synchronization.
- Optional personal signals are stored in the application-private database and automatically pruned after 30 days.
- Health-adjacent data is excluded from Android Auto Backup and device-to-device transfer.
- The app requests foreground approximate location only after the estimated screen is already useful.
- Coordinates are rounded to two decimal places before weather or marine requests. No signal, device identifier, or reminder is sent with those requests.
- If the user explicitly uses place search, the typed city or region is sent to Open-Meteo's geocoding service. It is not combined with personal signals or a device identifier.
- Development builds use Open-Meteo directly. A production release must replace the configured provider URL with the commercial stateless proxy and complete the provider-license and privacy-policy gates.
