// Port of screens/RemindersScreen.kt.
import { useState } from 'react';
import { Trash2 } from 'lucide-react';
import { DeliveryType, ReminderAnchor, type RelativeReminder } from '../core/models';
import { useAppStore } from '../app/store';
import { formatMinuteOfDay, formatOffset } from '../app/format';
import { Chip, ScreenHeader, TimeField, ToggleRow } from '../components/common';

const REMINDER_ANCHORS: ReminderAnchor[] = [
  ReminderAnchor.CIVIL_DAWN,
  ReminderAnchor.SUNRISE,
  ReminderAnchor.UVA_START,
  ReminderAnchor.UVB_START,
  ReminderAnchor.D_EFFECTIVE_START,
  ReminderAnchor.SOLAR_NOON,
  ReminderAnchor.EATING_START,
  ReminderAnchor.EATING_END,
  ReminderAnchor.FOCUS_AM_START,
  ReminderAnchor.FOCUS_PM_START,
  ReminderAnchor.WORKOUT_AM_START,
  ReminderAnchor.WORKOUT_PM_START,
  ReminderAnchor.WIND_DOWN_START,
  ReminderAnchor.SUNSET,
  ReminderAnchor.CIVIL_DUSK,
  ReminderAnchor.CUSTOM_TIME,
];

function anchorShortName(a: ReminderAnchor): string {
  switch (a) {
    case ReminderAnchor.CIVIL_DAWN:
      return 'Dawn';
    case ReminderAnchor.SUNRISE:
      return 'Sunrise';
    case ReminderAnchor.UVA_START:
      return 'UVA';
    case ReminderAnchor.UVB_START:
      return 'UVB';
    case ReminderAnchor.D_EFFECTIVE_START:
      return 'D-UV';
    case ReminderAnchor.SOLAR_NOON:
      return 'Noon';
    case ReminderAnchor.EATING_START:
      return 'Eat start';
    case ReminderAnchor.EATING_END:
      return 'Eat end';
    case ReminderAnchor.FOCUS_AM_START:
      return 'Focus AM';
    case ReminderAnchor.FOCUS_PM_START:
      return 'Focus PM';
    case ReminderAnchor.WORKOUT_AM_START:
      return 'Workout AM';
    case ReminderAnchor.WORKOUT_PM_START:
      return 'Workout PM';
    case ReminderAnchor.WIND_DOWN_START:
      return 'Wind-down';
    case ReminderAnchor.SUNSET:
      return 'Sunset';
    case ReminderAnchor.CIVIL_DUSK:
      return 'Dusk';
    case ReminderAnchor.CUSTOM_TIME:
      return 'Custom';
  }
}

function anchorDisplayName(a: ReminderAnchor): string {
  switch (a) {
    case ReminderAnchor.UVA_START:
      return 'Modeled UVA begins';
    case ReminderAnchor.UVB_START:
      return 'Modeled UVB begins';
    case ReminderAnchor.D_EFFECTIVE_START:
      return 'D-effective UV begins';
    case ReminderAnchor.EATING_START:
      return 'Eating window opens';
    case ReminderAnchor.EATING_END:
      return 'Eating window closes';
    case ReminderAnchor.FOCUS_AM_START:
      return 'Morning focus window starts';
    case ReminderAnchor.FOCUS_PM_START:
      return 'Afternoon focus window starts';
    case ReminderAnchor.WORKOUT_AM_START:
      return 'Morning workout window starts';
    case ReminderAnchor.WORKOUT_PM_START:
      return 'Afternoon workout window starts';
    case ReminderAnchor.WIND_DOWN_START:
      return 'Wind-down window starts';
    default:
      return anchorShortName(a);
  }
}

function reminderSummary(r: RelativeReminder): string {
  const anchorText =
    r.anchor === ReminderAnchor.CUSTOM_TIME && r.customMinuteOfDay !== null
      ? formatMinuteOfDay(r.customMinuteOfDay)
      : anchorDisplayName(r.anchor);
  const alerts: string[] = [];
  if (r.sound) alerts.push('sound');
  if (r.vibrate) alerts.push('vibrate');
  if (alerts.length === 0) alerts.push('silent');
  return `${anchorText} ${formatOffset(r.offsetMinutes)} • daily ${r.deliveryType.toLowerCase()} • ${alerts.join(' + ')}`;
}

export function RemindersScreen({ onBack }: { onBack: () => void }) {
  const state = useAppStore();
  const [adding, setAdding] = useState(false);
  const [anchor, setAnchor] = useState(ReminderAnchor.SUNRISE);
  const [offset, setOffset] = useState(0);
  const [customMinute, setCustomMinute] = useState(8 * 60);
  const [delivery, setDelivery] = useState(DeliveryType.NOTIFICATION);
  const [sound, setSound] = useState(true);
  const [vibrate, setVibrate] = useState(true);

  return (
    <div className="screen">
      <ScreenHeader title="Reminders" subtitle="Relative timing follows each solar day" onBack={onBack} />
      <div className="screen-body">
        <div className="t-body-sm dim">
          Wake alarm lives under Settings → Sleep and follows your sleep schedule wake time.
        </div>
        {state.preferences.reminders.map((reminder) => (
          <div className="card" key={reminder.id}>
            <div className="row">
              <div className="grow">
                <div className="t-title-md">{reminder.label}</div>
                <div className="t-body-sm dim">{reminderSummary(reminder)}</div>
              </div>
              <button
                className="icon-btn"
                aria-label="Delete reminder"
                onClick={() => state.deleteReminder(reminder.id)}
              >
                <Trash2 size={18} />
              </button>
            </div>
          </div>
        ))}
        {state.preferences.reminders.length === 0 && !adding ? (
          <div className="t-body-md dim">
            No reminders yet. Solar timing continues to work without notifications.
          </div>
        ) : null}
        {adding ? (
          <div className="card card-18 list-gap" style={{ gap: 10 }}>
            <div className="t-title-lg">New relative reminder</div>
            <div className="t-label-md">Anchor</div>
            {chunked(REMINDER_ANCHORS, 3).map((row, i) => (
              <div className="row" style={{ gap: 6 }} key={i}>
                {row.map((value) => (
                  <Chip
                    key={value}
                    label={anchorShortName(value)}
                    selected={anchor === value}
                    onClick={() => setAnchor(value)}
                    grow
                  />
                ))}
                {row.length < 3 ? <span style={{ flex: 1 }} /> : null}
              </div>
            ))}
            {anchor === ReminderAnchor.CUSTOM_TIME ? (
              <>
                <div className="t-label-md">Daily time</div>
                <TimeField minuteOfDay={customMinute} onChange={setCustomMinute} />
              </>
            ) : null}
            <div className="t-label-md">Offset</div>
            <div className="row">
              <button
                className="btn btn-outline"
                style={{ flex: 1 }}
                onClick={() => setOffset(Math.max(offset - 15, -180))}
              >
                −15 min
              </button>
              <div className="t-title-md" style={{ padding: '0 14px' }}>
                {formatOffset(offset)}
              </div>
              <button
                className="btn btn-outline"
                style={{ flex: 1 }}
                onClick={() => setOffset(Math.min(offset + 15, 180))}
              >
                +15 min
              </button>
            </div>
            <div className="row" style={{ gap: 8 }}>
              {Object.values(DeliveryType).map((type) => (
                <Chip
                  key={type}
                  label={type.charAt(0) + type.slice(1).toLowerCase()}
                  selected={delivery === type}
                  onClick={() => setDelivery(type)}
                  grow
                />
              ))}
            </div>
            <ToggleRow title="Sound" detail="Play a chime when this reminder arrives" checked={sound} onChecked={setSound} />
            <ToggleRow title="Vibration" detail="Vibrate when this reminder arrives" checked={vibrate} onChecked={setVibrate} />
            <button
              className="btn btn-block"
              onClick={() => {
                if (typeof Notification !== 'undefined' && Notification.permission === 'default') {
                  void Notification.requestPermission();
                }
                state.saveReminder({
                  id: crypto.randomUUID(),
                  label:
                    anchor === ReminderAnchor.CUSTOM_TIME
                      ? `Custom ${formatMinuteOfDay(customMinute)}`
                      : anchorDisplayName(anchor),
                  anchor,
                  offsetMinutes: offset,
                  customMinuteOfDay: anchor === ReminderAnchor.CUSTOM_TIME ? customMinute : null,
                  deliveryType: delivery,
                  enabled: true,
                  vibrate,
                  sound,
                  soundUri: null,
                });
                setAdding(false);
              }}
            >
              Save reminder
            </button>
          </div>
        ) : (
          <button className="btn btn-block" onClick={() => setAdding(true)}>
            Add reminder
          </button>
        )}
        <div className="t-body-sm dim">
          On the web, reminders fire while Circadiano is open; events that elapsed while it was closed
          appear in a recap when you return.
        </div>
      </div>
    </div>
  );
}

function chunked<T>(arr: T[], size: number): T[][] {
  const out: T[][] = [];
  for (let i = 0; i < arr.length; i += size) out.push(arr.slice(i, i + size));
  return out;
}
