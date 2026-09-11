// Port of screens/SettingsScreen.kt.
import { useState } from 'react';
import { AlarmClock, MapPin, Minus, Moon, Plus, Trash2, Utensils } from 'lucide-react';
import { LocalTime } from '../core/joda';
import { SleepScheduleMode } from '../core/planner';
import { useAppStore } from '../app/store';
import { clock, formatSleepHours, formatWakeOffsetLabel } from '../app/format';
import { ThemePreference } from '../data/preferences';
import { unitsLabel } from '../data/units';
import { Chip, Dialog, NavigationRow, ScreenHeader, SectionLabel, TimeField, ToggleRow } from '../components/common';
import { playChime } from '../app/reminderRunner';

const SLEEP_CYCLES = [1.5, 3.0, 4.5, 6.0, 7.5, 9.0];

export function SettingsScreen({
  onBack,
  onLocation,
  onFasting,
  onReminders,
}: {
  onBack: () => void;
  onLocation: () => void;
  onFasting: () => void;
  onReminders: () => void;
}) {
  const state = useAppStore();
  const [confirmDelete, setConfirmDelete] = useState(false);
  const [showProtocolDisclaimer, setShowProtocolDisclaimer] = useState(false);
  const [pendingProtocol, setPendingProtocol] = useState(false);
  const [editingBedtime, setEditingBedtime] = useState(false);

  const saveSleep = (
    mode = state.preferences.sleepScheduleMode,
    offset = state.preferences.sleepWakeOffsetMinutes,
    bed = state.preferences.fixedBedMinuteOfDay,
    hours = state.preferences.preferredSleepHours,
  ) => state.setSleepSchedule(mode, offset, bed, hours);

  const isCycle = SLEEP_CYCLES.includes(state.preferences.preferredSleepHours);

  return (
    <div className="screen">
      <ScreenHeader title="Settings" subtitle="Your controls stay on this device" onBack={onBack} />
      <div className="screen-body" style={{ gap: 0 }}>
        <SectionLabel text="APPEARANCE" />
        <div className="card">
          <div className="row">
            <Moon size={20} className="acc-primary" />
            <span className="t-title-md" style={{ paddingLeft: 10 }}>
              Theme
            </span>
          </div>
          <div className="row" style={{ gap: 7, marginTop: 8 }}>
            {Object.values(ThemePreference).map((value) => (
              <Chip
                key={value}
                label={value.charAt(0) + value.slice(1).toLowerCase()}
                selected={state.preferences.theme === value}
                onClick={() => state.setTheme(value)}
                grow
              />
            ))}
          </div>
          <div className="t-body-sm dim" style={{ marginTop: 8 }}>
            {unitsLabel()}
          </div>
        </div>

        <SectionLabel text="DAY MODEL" />
        <div className="card" style={{ padding: '0 0' }}>
          <NavigationRow
            icon={<MapPin size={21} />}
            title="Location"
            detail={`${state.location.displayName} • ${state.location.source.toLowerCase().replace(/_/g, ' ')}`}
            onClick={onLocation}
          />
          <NavigationRow
            icon={<Utensils size={21} />}
            title="Eating window"
            detail={`${state.preferences.fastingHours}:${state.preferences.eatingHours} • first meal +${state.preferences.firstMealOffsetMinutesAfterSunrise}m after sunrise`}
            onClick={onFasting}
          />
          <NavigationRow
            icon={<AlarmClock size={21} />}
            title="Reminders"
            detail="Solar and custom timing reminders"
            onClick={onReminders}
          />
        </div>

        <SectionLabel text="SLEEP" />
        <div className="card">
          <div className="t-title-md">Sleep duration</div>
          <div className="t-body-sm dim">
            Use +/−. 90-minute cycle lengths (1.5–9 h) show in bold green.
          </div>
          <div className="row" style={{ marginTop: 4 }}>
            <button
              className="icon-btn"
              aria-label="Shorter sleep"
              onClick={() => saveSleep(undefined, undefined, undefined, Math.max(state.preferences.preferredSleepHours - 0.5, 5.0))}
            >
              <Minus size={18} />
            </button>
            <div
              className="t-title-lg center grow"
              style={{
                fontWeight: isCycle ? 700 : 400,
                color: isCycle ? 'var(--rhythm-winddown)' : 'var(--on-surface)',
              }}
            >
              {formatSleepHours(state.preferences.preferredSleepHours)}
            </div>
            <button
              className="icon-btn"
              aria-label="Longer sleep"
              onClick={() => saveSleep(undefined, undefined, undefined, Math.min(state.preferences.preferredSleepHours + 0.5, 10.0))}
            >
              <Plus size={18} />
            </button>
          </div>

          <div className="t-title-md" style={{ marginTop: 10 }}>
            Schedule sleep by
          </div>
          <div className="row" style={{ gap: 6, marginTop: 4 }}>
            <Chip
              label="Sunrise wake"
              selected={state.preferences.sleepScheduleMode === SleepScheduleMode.WAKE_AT_SUNRISE}
              onClick={() => saveSleep(SleepScheduleMode.WAKE_AT_SUNRISE)}
              grow
            />
            <Chip
              label="Dawn wake"
              selected={state.preferences.sleepScheduleMode === SleepScheduleMode.WAKE_AT_DAWN}
              onClick={() => saveSleep(SleepScheduleMode.WAKE_AT_DAWN)}
              grow
            />
            <Chip
              label="Fixed bed"
              selected={state.preferences.sleepScheduleMode === SleepScheduleMode.FIXED_BEDTIME}
              onClick={() => saveSleep(SleepScheduleMode.FIXED_BEDTIME)}
              grow
            />
          </div>

          {state.preferences.sleepScheduleMode === SleepScheduleMode.FIXED_BEDTIME ? (
            <>
              <div className="t-label-md" style={{ marginTop: 10 }}>
                Bedtime
              </div>
              {editingBedtime ? (
                <div className="row" style={{ gap: 8 }}>
                  <TimeField
                    minuteOfDay={state.preferences.fixedBedMinuteOfDay}
                    onChange={(m) => saveSleep(undefined, undefined, m)}
                  />
                  <button className="btn" onClick={() => setEditingBedtime(false)}>
                    Done
                  </button>
                </div>
              ) : (
                <button className="btn btn-outline btn-block" onClick={() => setEditingBedtime(true)}>
                  {clock(
                    LocalTime.of(
                      Math.trunc(state.preferences.fixedBedMinuteOfDay / 60),
                      state.preferences.fixedBedMinuteOfDay % 60,
                    ),
                  )}
                </button>
              )}
            </>
          ) : (
            <>
              <div className="t-label-md" style={{ marginTop: 10 }}>
                Wake relative to{' '}
                {state.preferences.sleepScheduleMode === SleepScheduleMode.WAKE_AT_SUNRISE ? 'sunrise' : 'dawn'}
              </div>
              <div className="row">
                <button
                  className="icon-btn"
                  aria-label="Earlier wake"
                  onClick={() =>
                    saveSleep(undefined, Math.max(state.preferences.sleepWakeOffsetMinutes - 15, -180))
                  }
                >
                  <Minus size={18} />
                </button>
                <div className="t-title-md center grow">
                  {formatWakeOffsetLabel(
                    state.preferences.sleepWakeOffsetMinutes,
                    state.preferences.sleepScheduleMode === SleepScheduleMode.WAKE_AT_SUNRISE
                      ? 'sunrise'
                      : 'dawn',
                  )}
                </div>
                <button
                  className="icon-btn"
                  aria-label="Later wake"
                  onClick={() =>
                    saveSleep(undefined, Math.min(state.preferences.sleepWakeOffsetMinutes + 15, 180))
                  }
                >
                  <Plus size={18} />
                </button>
              </div>
            </>
          )}

          <div className="t-body-sm dim" style={{ marginTop: 10 }}>
            Sleep bar {clock(state.windows.sleep.start)}–{clock(state.windows.sleep.end)}
          </div>

          <div className="t-title-md" style={{ marginTop: 10 }}>
            Wake alarm
          </div>
          <div className="t-body-sm dim">
            Full-screen alarm at the wake time on your sleep bar. On the web it rings only while
            Circadiano is open — keep the tab or installed app running overnight.
          </div>
          <ToggleRow
            title="Enabled"
            detail="Uses your sleep schedule wake time"
            checked={state.preferences.wakeAlarmEnabled}
            onChecked={(enabled) => {
              if (enabled && typeof Notification !== 'undefined' && Notification.permission === 'default') {
                void Notification.requestPermission();
              }
              state.setWakeAlarm(enabled, state.preferences.wakeAlarmSoundUri);
            }}
          />
          <button className="btn btn-outline btn-block" onClick={() => playChime()}>
            {state.preferences.wakeAlarmSoundUri ?? 'Default alarm sound'} — preview
          </button>

          {state.preferences.protocolOptIn ? (
            <div className="card card-primary-container" style={{ marginTop: 10 }}>
              <div className="t-title-sm acc-primary">Protocol sleep practice</div>
              <div className="t-body-sm" style={{ marginTop: 6 }}>
                Best practice in the timing pack: wake with local sunrise, sleep about 7.5 hours (five
                90-minute cycles), and keep wind-down dark before bed. That yokes wake to the solar
                morning and keeps sleep in clean cycles.
              </div>
              <button
                className="btn btn-outline btn-block"
                style={{ marginTop: 8 }}
                onClick={state.applyRecommendedSleepSchedule}
              >
                Apply recommended schedule
              </button>
            </div>
          ) : null}
        </div>

        <SectionLabel text="OPTIONAL GUIDANCE" />
        <div className="card" style={{ paddingTop: 0, paddingBottom: 0 }}>
          <ToggleRow
            title="Show one recommended action"
            detail="Uses solar timing, forecast and signals"
            checked={state.preferences.recommendedActionsEnabled}
            onChecked={state.setRecommendationsEnabled}
          />
          <ToggleRow
            title="Kruse timing protocol"
            detail="Optional timing cues from solar day and your signals"
            checked={state.preferences.protocolOptIn}
            onChecked={(enabled) => {
              if (enabled && !state.preferences.protocolOptIn) {
                setPendingProtocol(true);
                setShowProtocolDisclaimer(true);
              } else {
                state.setProtocolEnabled(enabled);
              }
            }}
          />
        </div>

        <SectionLabel text="PRIVACY" />
        <div className="card">
          <div className="t-body-md">
            No account. Optional signals stay in private app storage for 30 days. Rounded coordinates
            are used only for weather, air quality and marine requests. A place-search phrase is sent to
            Open-Meteo only when you choose to search.
          </div>
          <button
            className="btn btn-outline btn-block"
            style={{ marginTop: 10 }}
            onClick={() => setConfirmDelete(true)}
          >
            <Trash2 size={16} />
            Delete personal data
          </button>
        </div>
        <div className="t-body-sm dim" style={{ padding: 12 }}>
          UVA, UVB and D-effective times are modeled from solar elevation and forecast UV. Forecast and
          place data: Open-Meteo.
        </div>
      </div>

      {showProtocolDisclaimer ? (
        <Dialog
          title="Enable timing protocol?"
          text="The Kruse timing pack adds optional protocol cues (meal timing, training preference, dawn outdoor session, and related steps) on top of the solar day compass. These are lifestyle timing suggestions from that protocol framework. They are not a diagnosis, treatment, or substitute for care from a qualified professional. You can turn the pack off anytime."
          confirmLabel="Enable"
          dismissLabel="Cancel"
          onConfirm={() => {
            setShowProtocolDisclaimer(false);
            if (pendingProtocol) state.setProtocolEnabled(true);
            setPendingProtocol(false);
          }}
          onDismiss={() => {
            setShowProtocolDisclaimer(false);
            setPendingProtocol(false);
          }}
        />
      ) : null}
      {confirmDelete ? (
        <Dialog
          title="Delete personal data?"
          text="This removes signals, fasting state, reminders and saved location. Theme choice is retained."
          confirmLabel="Delete"
          dismissLabel="Cancel"
          onConfirm={() => {
            setConfirmDelete(false);
            void state.deletePersonalData();
          }}
          onDismiss={() => setConfirmDelete(false)}
        />
      ) : null}
    </div>
  );
}
