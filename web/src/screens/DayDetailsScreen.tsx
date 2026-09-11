// Port of screens/DayDetailsScreen.kt.
import { Duration, Instant, ZoneId } from '../core/joda';
import { displayTitle } from '../core/models';
import { useAppStore } from '../app/store';
import { coastAvailable } from '../app/derived';
import { clock, formatDurationPadded, windowRange, twoDecimalsM } from '../app/format';
import { temperature } from '../data/units';
import { DetailCard, DetailLine, ScreenHeader, useTick } from '../components/common';

export function DayDetailsScreen({ onBack }: { onBack: () => void }) {
  const state = useAppStore();
  return (
    <div className="screen">
      <ScreenHeader title="Day details" subtitle={state.now.toLocalDate().toString()} onBack={onBack} />
      <div className="screen-body">
        {state.recommendation ? (
          <div className="card card-18 card-primary-container">
            <div className="t-label-sm acc-primary">WHY THIS?</div>
            <div className="t-title-lg" style={{ marginTop: 4 }}>
              {displayTitle(state.recommendation)}
            </div>
            <div className="t-body-md" style={{ marginTop: 5 }}>
              {state.recommendation.detailReason.length > 0
                ? state.recommendation.detailReason
                : state.recommendation.reason}
            </div>
            {state.recommendation.contributingInputs.length > 0 ? (
              <div className="t-body-sm dim" style={{ marginTop: 7 }}>
                {state.recommendation.contributingInputs.join(' • ')}
              </div>
            ) : null}
          </div>
        ) : null}

        <FastingTimerCard />

        <DetailCard title="Solar day">
          <DetailLine label="Civil dawn" value={state.solar.civilDawn ? clock(state.solar.civilDawn) : '—'} />
          <DetailLine
            label="Sunrise"
            value={state.solar.sunrise ? clock(state.solar.sunrise) : state.solar.polarState}
          />
          <DetailLine label="Solar noon" value={clock(state.solar.solarNoon)} />
          <DetailLine
            label="Sunset"
            value={state.solar.sunset ? clock(state.solar.sunset) : state.solar.polarState}
          />
          <DetailLine label="Civil dusk" value={state.solar.civilDusk ? clock(state.solar.civilDusk) : '—'} />
          <DetailLine
            label="Day length"
            value={`${state.solar.dayLength.toHours()} h ${state.solar.dayLength.toMinutesPart()} min`}
          />
        </DetailCard>

        <DetailCard title="Light windows • modeled">
          <DetailLine label="UVA proxy" value={windowRange(state.spectral.uva)} />
          <DetailLine label="UVB proxy" value={windowRange(state.spectral.uvb)} />
          <DetailLine label="Vitamin D-effective UV" value={windowRange(state.spectral.dEffective)} />
          <div className="t-body-sm dim" style={{ marginTop: 8 }}>
            UVA uses 10° apparent solar elevation; UVB 35°; D-effective UV 45° plus forecast UVI ≥ 3 when
            available. These are model outputs, not spectral measurements.
          </div>
        </DetailCard>

        <DetailCard title="Action windows">
          {[
            state.windows.eating,
            state.windows.focusMorning,
            state.windows.focusAfternoon,
            state.windows.workoutMorning,
            state.windows.workoutAfternoon,
            state.windows.windDown,
            state.windows.sleep,
          ].map((w) => (
            <DetailLine key={w.label} label={w.label} value={windowRange(w)} />
          ))}
        </DetailCard>

        {coastAvailable(state.marine) && state.marine ? (
          <DetailCard title="Coast">
            <DetailLine
              label="Sea temperature"
              value={
                state.marine.seaSurfaceTemperatureC !== null
                  ? temperature(state.marine.seaSurfaceTemperatureC)
                  : '—'
              }
            />
            <DetailLine
              label="Waves"
              value={
                state.marine.significantWaveHeightM !== null
                  ? `${state.marine.significantWaveHeightM.toFixed(1)} m`
                  : '—'
              }
            />
            <DetailLine
              label="Tide trend"
              value={
                state.marine.seaLevelTrend.charAt(0) + state.marine.seaLevelTrend.slice(1).toLowerCase()
              }
            />
            {state.marine.nextHigh ? (
              <DetailLine
                label="Next high"
                value={`${clock(state.marine.nextHigh.at)} • ${twoDecimalsM(state.marine.nextHigh.value)}`}
              />
            ) : null}
            {state.marine.nextLow ? (
              <DetailLine
                label="Next low"
                value={`${clock(state.marine.nextLow.at)} • ${twoDecimalsM(state.marine.nextLow.value)}`}
              />
            ) : null}
          </DetailCard>
        ) : null}

        <TimingPackCard />

        <DetailCard title="Logged today">
          {(() => {
            const today = state.signals.filter((s) =>
              s.recordedAt
                .atZone(ZoneId.of(state.location.timeZoneId))
                .toLocalDate()
                .equals(state.now.toLocalDate()),
            );
            if (today.length === 0) {
              return <div className="t-body-md dim">No optional signals logged.</div>;
            }
            return today.map((signal) => {
              const value = signal.textValue ?? signal.numericValue?.toString() ?? '';
              return (
                <DetailLine
                  key={signal.id}
                  label={signal.type
                    .toLowerCase()
                    .replace(/_/g, ' ')
                    .replace(/^./, (c) => c.toUpperCase())}
                  value={`${clock(signal.recordedAt.atZone(state.now.zone()))}${value ? ` • ${value}` : ''}`}
                />
              );
            });
          })()}
        </DetailCard>
      </div>
    </div>
  );
}

function FastingTimerCard() {
  const state = useAppStore();
  useTick(1000);
  const started = state.preferences.fastingStartedAt;
  const target = Duration.ofHours(state.preferences.fastingHours);
  const elapsed = started
    ? (() => {
        const d = Duration.between(started, Instant.now());
        return d.isNegative() ? Duration.ZERO : d;
      })()
    : null;
  const remaining = elapsed ? (target.minus(elapsed).isNegative() ? Duration.ZERO : target.minus(elapsed)) : null;
  const done = remaining !== null && remaining.isZero();
  const finish = started?.plus(target);
  return (
    <DetailCard title="Fasting timer">
      <div className="t-body-sm dim">
        {state.preferences.fastingHours}:{state.preferences.eatingHours} protocol
      </div>
      {started === null ? (
        <>
          <div className="t-title-lg" style={{ marginTop: 6 }}>
            Not running
          </div>
          <button
            className="btn btn-block"
            style={{ marginTop: 10 }}
            onClick={() => state.setFastingStarted(Instant.now())}
          >
            Start fasting timer
          </button>
        </>
      ) : (
        <>
          <DetailLine label="Status" value={done ? 'Complete' : 'Running'} />
          <DetailLine label="Remaining" value={formatDurationPadded(remaining ?? Duration.ZERO)} />
          <DetailLine label="Elapsed" value={formatDurationPadded(elapsed ?? Duration.ZERO)} />
          {finish ? (
            <DetailLine label="Finish time" value={clock(finish.atZone(state.now.zone()))} />
          ) : null}
          <button
            className="btn btn-outline btn-block"
            style={{ marginTop: 10 }}
            onClick={() => state.setFastingStarted(null)}
          >
            Stop and reset
          </button>
        </>
      )}
    </DetailCard>
  );
}

function TimingPackCard() {
  const state = useAppStore();
  const pack = state.packSummary;
  return (
    <DetailCard title="Kruse timing protocol">
      <div className="t-label-md acc-secondary" style={{ marginBottom: 8 }}>
        {pack.disclaimer}
      </div>
      {!pack.enabled ? (
        <div className="t-body-md dim">
          Enable “Kruse timing protocol” in Settings to activate optional protocol cues from your signals.
        </div>
      ) : (
        <>
          {pack.active.length > 0 ? (
            <>
              <div className="t-title-sm" style={{ marginBottom: 4 }}>
                Active now
              </div>
              {pack.active.map((cue) => (
                <div key={cue.id}>
                  <div className="t-title-md">{cue.title}</div>
                  <div className="t-body-sm dim">{cue.reason}</div>
                  <div className="t-body-md" style={{ margin: '4px 0' }}>
                    {cue.context}
                  </div>
                  {cue.contributingInputs.length > 0 ? (
                    <div className="t-label-sm dim" style={{ marginBottom: 8 }}>
                      {cue.contributingInputs.join(' • ')}
                    </div>
                  ) : null}
                </div>
              ))}
            </>
          ) : (
            <div className="t-body-md">No active protocol cue right now.</div>
          )}
          {pack.upcoming.length > 0 ? (
            <>
              <div className="t-title-sm" style={{ margin: '8px 0 4px' }}>
                Upcoming
              </div>
              {pack.upcoming.slice(0, 4).map((cue) => (
                <div key={cue.id}>
                  <div className="t-title-sm" style={{ marginTop: 6 }}>
                    {cue.title}
                  </div>
                  <div className="t-body-sm dim">{cue.context}</div>
                </div>
              ))}
            </>
          ) : null}
        </>
      )}
      {pack.inputSnapshot.length > 0 ? (
        <>
          <div className="t-title-sm" style={{ margin: '10px 0 4px' }}>
            Today’s inputs
          </div>
          <div className="t-body-sm dim">{pack.inputSnapshot.join(' • ')}</div>
        </>
      ) : null}
    </DetailCard>
  );
}
