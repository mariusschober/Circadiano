// Port of core/.../rhythm/NextWindowFinder.kt
import { ZonedDateTime } from './joda';
import type { CircadianWindows, NextWindowEvent, SpectralWindows, TimeWindow } from './models';

/**
 * Prefer the next window that is about to **open**.
 * If every relevant window has already started, show the soonest **close**.
 */
export function nextWindowEvent(
  now: ZonedDateTime,
  windows: CircadianWindows,
  spectral: SpectralWindows,
): NextWindowEvent | null {
  const opens: NextWindowEvent[] = [];
  const closes: NextWindowEvent[] = [];
  const consider = (window: TimeWindow | null | undefined) => {
    if (window == null) return;
    if (now.isBefore(window.start)) {
      opens.push({ label: window.label, kind: 'opens', at: window.start });
    } else if (now.isBefore(window.end)) {
      closes.push({ label: window.label, kind: 'closes', at: window.end });
    }
  };
  consider(windows.eating);
  consider(windows.focusMorning);
  consider(windows.focusAfternoon);
  consider(windows.workoutMorning);
  consider(windows.workoutAfternoon);
  consider(windows.windDown);
  consider(windows.sleep);
  consider(spectral.dEffective ? { ...spectral.dEffective, label: 'Vit D' } : null);
  consider(spectral.uva ? { ...spectral.uva, label: 'UVA' } : null);
  consider(spectral.uvb ? { ...spectral.uvb, label: 'UVB' } : null);
  return (
    minByAt(opens.filter((e) => e.at.isAfter(now))) ?? minByAt(closes.filter((e) => e.at.isAfter(now)))
  );
}

function minByAt(events: NextWindowEvent[]): NextWindowEvent | null {
  let best: NextWindowEvent | null = null;
  for (const e of events) if (best === null || e.at.compareTo(best.at) < 0) best = e;
  return best;
}
