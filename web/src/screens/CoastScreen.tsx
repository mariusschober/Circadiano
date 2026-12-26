// Port of screens/CoastScreen.kt.
import { Droplets } from 'lucide-react';
import { Duration, Instant } from '../core/joda';
import { TideKind } from '../core/models';
import { useAppStore } from '../app/store';
import { coastAvailable } from '../app/derived';
import { clock, twoDecimalsM } from '../app/format';
import { CoastPanelBody } from '../components/coast';
import { DetailLine, ScreenHeader } from '../components/common';

export function CoastScreen({ onBack }: { onBack: () => void }) {
  const state = useAppStore();
  const marine = state.marine;
  return (
    <div className="screen">
      <ScreenHeader title="Coast" subtitle={`Marine model near ${state.location.displayName}`} onBack={onBack} />
      <div className="screen-body" style={{ gap: 13 }}>
        {!coastAvailable(marine) || marine === null ? (
          <div className="card card-18 center">
            <Droplets size={22} className="acc-primary" style={{ margin: '0 auto' }} />
            <div className="t-title-md" style={{ marginTop: 10 }}>
              {state.marineLoading ? 'Loading nearby marine model…' : 'No nearby marine data'}
            </div>
            <div className="t-body-sm dim">
              Coast appears when a marine model point within 30 km returns sea temperature, waves, or tide.
            </div>
          </div>
        ) : (
          <>
            <div className="card" style={{ padding: 0 }}>
              <CoastPanelBody marine={marine} solar={state.solar} now={state.now} compactMetrics />
            </div>
            <div className="card card-18">
              <div className="t-title-md">Tide extrema today</div>
              {marine.tideExtrema.length === 0 ? (
                <div className="t-body-md dim">No clear high/low in the forecast series.</div>
              ) : (
                marine.tideExtrema.map((ext, i) => (
                  <DetailLine
                    key={i}
                    label={ext.kind === TideKind.HIGH ? 'High' : 'Low'}
                    value={`${clock(ext.at)} • ${twoDecimalsM(ext.levelMeters)}`}
                  />
                ))
              )}
              {marine.seaLevelMeters !== null ? (
                <div className="t-body-sm dim" style={{ marginTop: 8 }}>
                  Modeled sea level now {marine.seaLevelMeters.toFixed(2)} m
                </div>
              ) : null}
            </div>
            <div className="t-body-sm dim">
              Model grid {marine.modelDistanceKm.toFixed(1)} km away • refreshed{' '}
              {Math.max(Duration.between(marine.fetchedAt, Instant.now()).toMinutes(), 0)} min ago
            </div>
            <div className="t-body-sm dim">
              Model estimate—not for navigation. Marine data: Open-Meteo.
            </div>
          </>
        )}
      </div>
    </div>
  );
}
