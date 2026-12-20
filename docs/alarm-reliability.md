# Alarm and reminder reliability contract

This document describes the current target-SDK-36 implementation. It is an engineering contract, not a promise about hardware behavior that has not been exercised.

## Occurrence model

Every scheduled delivery is persisted before it is armed. Its identity contains the reminder definition ID, stable occurrence ID, `PARENT` or `SNOOZE` kind, notification/alarm delivery type, dedicated-wake flag, optional parent relationship, trigger instant, schedule `ZoneId`, collision-resistant persisted request code, schedule mode, and lifecycle timestamps/errors.

A parent ID is derived from definition + trigger instant + schedule zone. A snooze is one stable one-shot child of its original parent. Repeated Snooze replaces that child instead of producing nested IDs. A normal reminder cannot become a wake alarm through a string prefix.

## Reconciliation

When Android restarts the process or access changes, pending test alarms and snoozes are armed again under their original identities. For a due parent, reconciliation respects the existing 20-minute receipt grace period so it cannot silently roll the alarm forward while a broadcast is in flight. Changing the payload for an unchanged time replaces the pending delivery. Editing a disabled reminder preserves its disabled state.

## Receive invariant

`AlarmReceiver` serializes occurrence operations through a process-global lock and calls `AlarmCoordinator.receive`:

1. Reject missing, canceled, or duplicate state transitions.
2. For a parent, calculate, persist, and arm the next parent occurrence.
3. Atomically mark the received occurrence.
4. Only then present its notification or request the ringing service.

Thus recurrence does not depend on opening `AlarmActivity`, pressing Dismiss, or waiting for `DATE_CHANGED`. Boot, app replacement, time/date/zone changes, exact-access changes, and process startup remain recovery/reconciliation paths. Reconciliation deliberately re-arms the same immutable PendingIntent because Android may drop an alarm while the durable ledger still says `ARMED`.

## Ringing ownership

`RingingService` is a short-lived foreground service with `mediaPlayback` type. It exclusively owns `USAGE_ALARM` audio focus, alarm-stream playback, fallback audio, and vibration. The ringing notification channel itself is silent, preventing a second sound owner. `AlarmActivity` is a controller only: Back, rotation, task switching, destruction, or a replacement intent does not stop ringing.

Dismiss and Snooze are available from both the Activity and immutable notification actions handled by a non-exported receiver. A custom URI is tried first, then the platform alarm sound, then notification sound, then a generated bounded PCM alarm pulse. The service respects the alarm stream and Do Not Disturb; it does not change system policy or volume.

Overlapping service-owned alarms are ordered by trigger instant and occurrence ID, with one occurrence ringing at a time and later occurrences held durably in `RECEIVED`. If only a fallback notification exists because a service start was rejected, a newly due alarm deterministically times out and replaces that older fallback instead of creating competing alarm-sound notifications. Each alarm is bounded to 20 minutes from its original persisted receive timestamp, including after process/service recreation. Terminal state is persisted before presentation cleanup.

If Android synchronously rejects starting the foreground service, Circadiano persists an actionable `FALLBACK_NOTIFIED` state and posts one high-priority alarm fallback notification with Dismiss/Snooze and capability-appropriate full-screen intent. Recovery retries the service while preserving the original timeout deadline.

## Capabilities and truthful status

`AlarmCapabilityState` records notification, exact-alarm, and full-screen capabilities. `AlarmStatus` combines the user’s enabled intent with the calculated occurrence, actually persisted/armed occurrence, schedule zone/mode, last scheduling result, last fire, active ringing, and action required.

- An enabled Boolean alone is never “On.”
- Without exact access, AlarmManager uses an inexact window and UI says approximate/degraded.
- Missing notification or full-screen presentation capability produces Needs attention with a contextual system-settings action.
- App resume and recovery broadcasts re-read capability and reconcile.
- Test alarm uses the real occurrence ledger, AlarmManager, receiver, service, notification actions, and timeout path.

## Platform basis

The chosen service type and presentation model were checked against current official Android documentation on 3 September 2026:

- [Foreground service types: media playback](https://developer.android.com/develop/background-work/services/fgs/service-types)
- [Foreground-service background-start exemptions](https://developer.android.com/develop/background-work/services/fgs/restrictions-bg-start)
- [Schedule exact or inexact alarms](https://developer.android.com/develop/background-work/services/alarms)
- [Full-screen alarm notifications](https://developer.android.com/develop/ui/compose/notifications/create-notification)

The manifest keeps user-granted `SCHEDULE_EXACT_ALARM`; it does not add `USE_EXACT_ALARM` or broad unrelated permissions. Background receivers do not blindly launch an Activity.

## Test boundary

Host unit tests protect adjacent-plan date resolution, the 45-second rule, multiple zones and DST/boundaries, immediate parent recurrence, notification recurrence, duplicate delivery, structured snooze, saved-zone identity, persisted request codes, capability states, exact-access revocation, boot-style re-arm, FGS fallback, deterministic overlaps, presentation recovery, fail-safe deadline, audio fallback order, and delete-while-snoozed behavior.

On a TCL T807D with Android 16, the isolated QA build showed approximate and exact scheduling for a saved city. The system delivered a 15-second test alarm 24 ms after the stored trigger and a one-minute snooze 20 ms after its trigger. The foreground service and Android MediaPlayer were observed for both. Dismissal left no ringing service or scheduled test alarm. This observation covers one unlocked run. It does not measure sound level or guarantee delivery under other power and notification settings.

The updated service uses separate notification IDs for startup and live controls. On the TCL a second QA run exercised the new presentation, one-minute Snooze and Dismiss. Both deliveries started a MediaPlayer. No test wakeup, ringing notification or service remained after dismissal.

On a dedicated Android 16 emulator the original notification update left the screen asleep with controls in the notification shade. With the signed `546de14` build and full-screen access available, the test alarm woke the emulator into AlarmActivity. After Snooze, the process was killed and confirmed absent. The snooze woke the screen and opened the controls in a new process. Dismiss stopped the service and preserved the daily alarm.

A separately armed daily occurrence kept the same trigger instant across emulator reboot, forced idle and signed replacement. This checks persistence. Delivery during deep idle and locked-screen behavior on the physical TCL remain unverified.

See the [hardware record](android-review.md) for limitations. Keep an independent wake alarm during testing.
