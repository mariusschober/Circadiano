// Port of screens/CoastDayRail.kt — tide rail + coast metric cluster.
import { useEffect, useRef, useState } from 'react';
import { Duration, ZonedDateTime } from '../core/joda';
import type { MarineSnapshot, SolarSnapshot, TideExtremum } from '../core/models';
import { MarineTrend, TideKind, nextExtremum } from '../core/models';
import { temperature, waveHeight } from '../data/units';
import { cssVar, withAlpha } from './common';
import { clock, formatUntil } from '../app/format';

const TIDE_HIGH = '#5c79aa';
const TIDE_LOW = '#c45c4a';

export function CoastDayRail({
  marine,
  solar,
  now,
  trackColor,
  nowColor,
}: {
  marine: MarineSnapshot;
  solar: SolarSnapshot;
  now: ZonedDateTime;
  trackColor?: string;
  nowColor?: string;
}) {
  const ref = useRef<HTMLCanvasElement>(null);
  const [, setTheme] = useState(0);
  useEffect(() => {
    const o = new MutationObserver(() => setTheme((v) => v + 1));
    o.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
    return () => o.disconnect();
  }, []);

  const start = solar.civilDawn ?? solar.sunrise ?? now.toLocalDate().atStartOfDay(now.zone());
  const end = solar.civilDusk ?? solar.sunset ?? start.plusHours(16);
  const totalMin = Math.max(Duration.between(start, end).toMinutes(), 1);
  const frac = (t: ZonedDateTime) => Math.min(Math.max(Duration.between(start, t).toMinutes() / totalMin, 0), 1);

  const inRail = marine.tideExtrema.filter((e) => !e.at.isBefore(start) && !e.at.isAfter(end));
  const marks: TideExtremum[] =
    inRail.length > 0
      ? inRail
      : [
          ...(marine.nextHigh
            ? [{ kind: TideKind.HIGH, at: marine.nextHigh.at, levelMeters: marine.nextHigh.value }]
            : []),
          ...(marine.nextLow
            ? [{ kind: TideKind.LOW, at: marine.nextLow.at, levelMeters: marine.nextLow.value }]
            : []),
        ].filter((e) => !e.at.isBefore(start.minusHours(6)) && !e.at.isAfter(end.plusHours(6)));

  useEffect(() => {
    const canvas = ref.current;
    if (!canvas) return;
    const dpr = window.devicePixelRatio || 1;
    const w = canvas.clientWidth;
    const h = canvas.clientHeight;
    canvas.width = w * dpr;
    canvas.height = h * dpr;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.scale(dpr, dpr);
    const y = h * 0.55;
    const left = 8;
    const right = w - 8;
    const width = right - left;
    ctx.strokeStyle = trackColor ?? withAlpha(cssVar('--outline'), 0.35);
    ctx.lineWidth = 3;
    ctx.lineCap = 'round';
    ctx.beginPath();
    ctx.moveTo(left, y);
    ctx.lineTo(right, y);
    ctx.stroke();
    for (const mark of marks) {
      const x = left + frac(mark.at) * width;
      ctx.fillStyle = mark.kind === TideKind.HIGH ? TIDE_HIGH : TIDE_LOW;
      ctx.beginPath();
      ctx.arc(x, y, 5.5, 0, Math.PI * 2);
      ctx.fill();
      ctx.fillStyle = 'rgba(255,255,255,0.9)';
      ctx.beginPath();
      ctx.arc(x, y, 2, 0, Math.PI * 2);
      ctx.fill();
    }
    const nowX = left + frac(now) * width;
    ctx.strokeStyle = nowColor ?? cssVar('--on-surface');
    ctx.lineWidth = 1.5;
    ctx.beginPath();
    ctx.moveTo(nowX, 2);
    ctx.lineTo(nowX, h - 2);
    ctx.stroke();
    ctx.beginPath();
    ctx.arc(nowX, y, 3.5, 0, Math.PI * 2);
    ctx.stroke();
  });

  return (
    <div style={{ width: '100%' }}>
      <canvas ref={ref} className="rail" style={{ height: 28 }} />
      <div className="row" style={{ justifyContent: 'space-between', padding: '0 2px' }}>
        <span style={{ fontSize: 8 }} className="dim">
          Dawn
        </span>
        <div className="row" style={{ gap: 8 }}>
          {[...marks]
            .sort((a, b) => a.at.compareTo(b.at))
            .slice(0, 4)
            .map((mark, i) => (
              <span
                key={i}
                style={{
                  fontSize: 8,
                  fontWeight: 600,
                  color: mark.kind === TideKind.HIGH ? TIDE_HIGH : TIDE_LOW,
                }}
              >
                {mark.kind === TideKind.HIGH ? 'H' : 'L'} {clock(mark.at)}
              </span>
            ))}
        </div>
        <span style={{ fontSize: 8 }} className="dim">
          Dusk
        </span>
      </div>
    </div>
  );
}

function CoastMetric({
  label,
  value,
  detail,
  valueColor,
  grow,
}: {
  label: string;
  value: string;
  detail: string;
  valueColor?: string;
  grow?: boolean;
}) {
  return (
    <div style={grow ? { flex: 1, minWidth: 0 } : undefined}>
      <div className="t-label-sm dim ellipsize">{label}</div>
      <div className="t-title-md ellipsize" style={{ fontWeight: 600, color: valueColor }}>
        {value}
      </div>
      {detail ? <div className="t-label-sm dim ellipsize">{detail}</div> : null}
    </div>
  );
}

export function CoastPanelBody({
  marine,
  solar,
  now,
  showHeader = true,
  detailsLabel = null,
  compactMetrics = true,
}: {
  marine: MarineSnapshot;
  solar: SolarSnapshot;
  now: ZonedDateTime;
  showHeader?: boolean;
  detailsLabel?: string | null;
  compactMetrics?: boolean;
}) {
  const next = nextExtremum(marine);
  const until = next ? Duration.between(now, next.at) : null;
  const clampedUntil = until && until.isNegative() ? Duration.ZERO : until;
  const trend =
    marine.seaLevelTrend !== MarineTrend.UNKNOWN
      ? marine.seaLevelTrend.charAt(0) + marine.seaLevelTrend.slice(1).toLowerCase()
      : '—';
  const nextLabel = next ? (next.kind === TideKind.HIGH ? 'to high' : 'to low') : '';
  const trendColor =
    marine.seaLevelTrend === MarineTrend.RISING
      ? TIDE_HIGH
      : marine.seaLevelTrend === MarineTrend.FALLING
        ? TIDE_LOW
        : undefined;
  return (
    <div style={{ padding: '10px 12px' }}>
      {showHeader ? (
        <div className="row" style={{ marginBottom: 8 }}>
          <span className="t-label-sm dim">COAST</span>
          <span className="grow" />
          {detailsLabel ? <span className="t-label-md acc-primary">{detailsLabel}</span> : null}
        </div>
      ) : null}
      <CoastDayRail marine={marine} solar={solar} now={now} />
      <div style={{ height: 10 }} />
      {compactMetrics ? (
        <div className="row" style={{ gap: 8 }}>
          <CoastMetric
            grow
            label="SEA"
            value={marine.seaSurfaceTemperatureC !== null ? temperature(marine.seaSurfaceTemperatureC) : '—'}
            detail="surface"
          />
          <CoastMetric
            grow
            label="WAVES"
            value={marine.significantWaveHeightM !== null ? waveHeight(marine.significantWaveHeightM) : '—'}
            detail={marine.wavePeriodSeconds !== null ? `${marine.wavePeriodSeconds.toFixed(0)} s` : ''}
          />
          <CoastMetric
            grow
            label={trend.toUpperCase()}
            value={clampedUntil ? formatUntil(clampedUntil) : '—'}
            detail={nextLabel}
            valueColor={trendColor}
          />
        </div>
      ) : (
        <div className="row" style={{ gap: 12 }}>
          <CoastMetric
            grow
            label="SEA"
            value={marine.seaSurfaceTemperatureC !== null ? temperature(marine.seaSurfaceTemperatureC) : '—'}
            detail="surface"
          />
          <CoastMetric
            grow
            label="WAVES"
            value={marine.significantWaveHeightM !== null ? waveHeight(marine.significantWaveHeightM) : '—'}
            detail={marine.wavePeriodSeconds !== null ? `${marine.wavePeriodSeconds.toFixed(0)} s` : ''}
          />
        </div>
      )}
    </div>
  );
}
