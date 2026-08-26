# Circadiano privacy policy draft

Last updated: 18 July 2026

Circadiano is a general-wellness timing app. It does not require an account and does not include advertising, behavioral analytics, or cloud synchronization.

## Data stored on the device

Optional sleep, wake, meal, exercise, morning-light, mood, energy, focus, and sleepiness entries are stored in the app's private on-device database. These entries are automatically removed after 30 days. Theme, location choice, eating-window protocol, optional fasting-timer state, guidance preference, and reminders are stored in private app preferences.

The app excludes its database and preferences from Android cloud backup and device-to-device transfer. Android's platform file-based encryption protects app-private storage on supported devices.

The user can delete signals, fasting state, reminders, and saved location immediately from Settings > Delete personal data.

## Data sent for forecasts

To request weather, UV, and marine model data, Circadiano rounds latitude and longitude to approximately 0.02 degrees before transmission. These requests do not include optional personal signals, reminders, an advertising identifier, or an app-specific device identifier.

If the user explicitly searches for a city or region, the entered search phrase is sent to Open-Meteo's geocoding service. It is not combined with optional personal signals or a device identifier.

Solar and twilight timing is calculated locally and continues to work without a network connection.

## Location permission

Circadiano requests foreground approximate location only after the zero-input screen is already useful. It does not request background or precise location. If permission is denied, the app continues with a labeled time-zone estimate or a place selected by the user.

## Notifications and alarms

Notification and exact-alarm permissions are requested only after the user creates a reminder or alarm. Reminder definitions remain on the device.

## Health boundary

Circadiano does not diagnose, treat, or infer disease. UVA, UVB, and Vitamin-D-effective UV times are modeled availability windows, not spectral measurements or proof that an individual produced vitamin D.

## Provider and publisher details

Forecast, marine, and optional place-search data is supplied by Open-Meteo. Provider privacy and retention terms also apply to requests reaching that service.

Before Play submission, the publisher must add its legal entity, contact email, public privacy-policy URL, jurisdiction, and the production forecast-proxy details here.
