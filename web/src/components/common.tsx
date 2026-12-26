// Shared UI — ports of screens/Common.kt plus the canvas rails used across screens.
import { useEffect, useRef, useState, type ReactNode } from 'react';
import { ArrowLeft, ChevronRight } from 'lucide-react';
import { ZonedDateTime } from '../core/joda';
import type { TimeWindow } from '../core/models';
import { clock, minuteFraction } from '../app/format';

/** Re-render the component every `ms` — replaces the Compose `tick` state loops. */
export function useTick(ms = 1000): number {
  const [tick, setTick] = useState(() => Date.now());
  useEffect(() => {
    const id = setInterval(() => setTick(Date.now()), ms);
    return () => clearInterval(id);
  }, [ms]);
  return tick;
}

export function cssVar(name: string): string {
  return getComputedStyle(document.documentElement).getPropertyValue(name).trim();
}

export function ScreenHeader({ title, subtitle, onBack }: { title: string; subtitle?: string; onBack: () => void }) {
  return (
    <div className="screen-header">
      <button className="icon-btn" onClick={onBack} aria-label="Back">
        <ArrowLeft size={21} />
      </button>
      <div className="grow">
        <div className="t-title-lg">{title}</div>
        {subtitle ? <div className="t-body-sm dim">{subtitle}</div> : null}
      </div>
    </div>
  );
}

export function NavigationRow({
  icon,
  title,
  detail,
  onClick,
}: {
  icon: ReactNode;
  title: string;
  detail?: string;
  onClick: () => void;
}) {
  return (
    <>
      <button className="nav-row" onClick={onClick}>
        <span className="acc-primary" style={{ display: 'inline-flex' }}>
          {icon}
        </span>
        <span className="grow" style={{ paddingLeft: 12 }}>
          <div className="t-title-md">{title}</div>
          {detail ? <div className="t-body-sm dim ellipsize">{detail}</div> : null}
        </span>
        <ChevronRight size={18} className="dim" />
      </button>
      <hr className="divider nav-divider" />
    </>
  );
}

export function SectionLabel({ text }: { text: string }) {
  return <div className="section-label t-label-sm dim">{text}</div>;
}

export function Card({
  children,
  className = '',
  onClick,
}: {
  children: ReactNode;
  className?: string;
  onClick?: () => void;
}) {
  return (
    <div className={`card ${onClick ? 'card-clickable' : ''} ${className}`} onClick={onClick}>
      {children}
    </div>
  );
}

export function DetailCard({ title, children }: { title: string; children: ReactNode }) {
  return (
    <div className="card card-18">
      <div className="t-title-md" style={{ marginBottom: 8 }}>
        {title}
      </div>
      {children}
    </div>
  );
}

export function DetailLine({ label, value }: { label: string; value: string }) {
  return (
    <div className="row" style={{ padding: '3px 0' }}>
      <span className="t-body-md dim" style={{ flex: 1 }}>
        {label}
      </span>
      <span className="t-body-md" style={{ flex: 1.1 }}>
        {value}
      </span>
    </div>
  );
}

export function ToggleRow({
  title,
  detail,
  checked,
  onChecked,
}: {
  title: string;
  detail: string;
  checked: boolean;
  onChecked: (v: boolean) => void;
}) {
  return (
    <div className="row" style={{ padding: '12px 0' }}>
      <div className="grow" style={{ paddingRight: 12 }}>
        <div className="t-title-md">{title}</div>
        <div className="t-body-sm dim">{detail}</div>
      </div>
      <button
        className={`switch ${checked ? 'on' : ''}`}
        role="switch"
        aria-checked={checked}
        aria-label={title}
        onClick={() => onChecked(!checked)}
      />
    </div>
  );
}

export function Chip({
  label,
  selected,
  onClick,
  grow,
}: {
  label: string;
  selected: boolean;
  onClick: () => void;
  grow?: boolean;
}) {
  return (
    <button className={`chip ${selected ? 'selected' : ''}`} style={grow ? { flex: 1 } : undefined} onClick={onClick}>
      {label}
    </button>
  );
}

export function SelectableChip({
  label,
  selected,
  onClick,
  grow,
}: {
  label: string;
  selected: boolean;
  onClick: () => void;
  grow?: boolean;
}) {
  return (
    <button
      className={`selectable-chip ${selected ? 'selected' : ''}`}
      style={grow ? { flex: 1 } : undefined}
      onClick={onClick}
    >
      {label}
    </button>
  );
}

export function ModalSheet({ children, onDismiss }: { children: ReactNode; onDismiss: () => void }) {
  return (
    <>
      <div className="sheet-backdrop" onClick={onDismiss} />
      <div className="sheet" role="dialog">
        {children}
      </div>
    </>
  );
}

export function Dialog({
  title,
  text,
  confirmLabel,
  dismissLabel,
  onConfirm,
  onDismiss,
}: {
  title: string;
  text: string;
  confirmLabel: string;
  dismissLabel: string;
  onConfirm: () => void;
  onDismiss: () => void;
}) {
  return (
    <div className="dialog-backdrop" onClick={onDismiss}>
      <div className="dialog" role="alertdialog" onClick={(e) => e.stopPropagation()}>
        <div className="t-title-lg">{title}</div>
        <div className="t-body-md" style={{ marginTop: 10 }}>
          {text}
        </div>
        <div className="actions">
          <button className="btn btn-text" onClick={onDismiss}>
            {dismissLabel}
          </button>
          <button className="btn btn-text" onClick={onConfirm}>
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}

/** Native time input standing in for Android TimePickerDialog. */
export function TimeField({
  minuteOfDay,
  onChange,
}: {
  minuteOfDay: number;
  onChange: (minuteOfDay: number) => void;
}) {
  const value = `${String(Math.trunc(minuteOfDay / 60)).padStart(2, '0')}:${String(minuteOfDay % 60).padStart(2, '0')}`;
  return (
    <input
      className="input"
      type="time"
      value={value}
      onChange={(e) => {
        const [h, m] = e.target.value.split(':').map(Number);
        if (!Number.isNaN(h) && !Number.isNaN(m)) onChange(h * 60 + m);
      }}
    />
  );
}

/* ── Day rails (Canvas ports) ─────────────────────────────────── */

function useCanvas(draw: (ctx: CanvasRenderingContext2D, w: number, h: number) => void, deps: unknown[]) {
  const ref = useRef<HTMLCanvasElement>(null);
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
    draw(ctx, w, h);
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, deps);
  return ref;
}

function drawWindowSegment(
  ctx: CanvasRenderingContext2D,
  width: number,
  window: TimeWindow,
  color: string,
  y: number,
  thickness: number,
) {
  const start = minuteFraction(window.start);
  const end = minuteFraction(window.end);
  ctx.strokeStyle = color;
  ctx.lineWidth = thickness;
  ctx.lineCap = 'round';
  ctx.beginPath();
  if (end >= start) {
    ctx.moveTo(width * start, y);
    ctx.lineTo(width * end, y);
  } else {
    // Overnight wrap (e.g. sleep 20:40 → 04:40)
    ctx.moveTo(width * start, y);
    ctx.lineTo(width, y);
    ctx.moveTo(0, y);
    ctx.lineTo(width * end, y);
  }
  ctx.stroke();
}

/** Port of RhythmRow in TodayScreen.kt — label + 24h rail + times. */
export function RhythmRow({
  label,
  windows,
  color,
  now,
  tag,
  onClick,
}: {
  label: string;
  windows: TimeWindow[];
  color: string;
  now: ZonedDateTime;
  tag?: string | null;
  onClick: () => void;
}) {
  const theme = useAppThemeTick();
  const ref = useCanvas(
    (ctx, w, h) => {
      const y = h / 2;
      ctx.strokeStyle = withAlpha(cssVar('--outline'), 0.45);
      ctx.lineWidth = 2;
      ctx.lineCap = 'round';
      ctx.beginPath();
      ctx.moveTo(0, y);
      ctx.lineTo(w, y);
      ctx.stroke();
      for (const window of windows) drawWindowSegment(ctx, w, window, color, y, 7);
      const marker = minuteFraction(now);
      ctx.strokeStyle = cssVar('--on-surface');
      ctx.lineWidth = 1;
      ctx.beginPath();
      ctx.moveTo(w * marker, 0);
      ctx.lineTo(w * marker, h);
      ctx.stroke();
    },
    [windows, color, now, theme],
  );
  return (
    <div className="row" style={{ height: 48, cursor: 'pointer' }} onClick={onClick}>
      <span className="t-label-md" style={{ width: 63, flex: 'none' }}>
        {label}
      </span>
      <div style={{ flex: 1, height: 14, padding: '0 14px 0 10px' }}>
        <canvas ref={ref} className="rail" style={{ height: 14 }} />
      </div>
      <div style={{ width: 7 }} />
      <div style={{ minWidth: 92, maxWidth: 116, textAlign: 'right' }}>
        {windows.length === 0 ? (
          <div className="t-label-md">—</div>
        ) : (
          windows.map((w, i) => (
            <div key={i} className="t-label-md" style={{ whiteSpace: 'nowrap' }}>
              {windows.length > 1 ? (i === 0 ? 'AM ' : 'PM ') : ''}
              {clock(w.start)}–{clock(w.end)}
            </div>
          ))
        )}
        {tag ? (
          <div className="t-label-sm" style={{ color, lineHeight: '10px' }}>
            {tag}
          </div>
        ) : null}
      </div>
    </div>
  );
}

/** Port of EatingDayRail in FastingScreen.kt — 24h rail, thick band + now dot. */
export function EatingDayRail({ window, now }: { window: TimeWindow; now: ZonedDateTime }) {
  const theme = useAppThemeTick();
  const ref = useCanvas(
    (ctx, w, h) => {
      const y = h / 2;
      ctx.strokeStyle = withAlpha(cssVar('--outline'), 0.35);
      ctx.lineWidth = 4;
      ctx.lineCap = 'round';
      ctx.beginPath();
      ctx.moveTo(0, y);
      ctx.lineTo(w, y);
      ctx.stroke();
      const start = (window.start.hour() * 60 + window.start.minute()) / 1440;
      const end = (window.end.hour() * 60 + window.end.minute()) / 1440;
      ctx.strokeStyle = cssVar('--secondary');
      ctx.lineWidth = 11;
      ctx.beginPath();
      ctx.moveTo(w * start, y);
      ctx.lineTo(w * end, y);
      ctx.stroke();
      const current = (now.hour() * 60 + now.minute()) / 1440;
      ctx.fillStyle = cssVar('--on-surface');
      ctx.beginPath();
      ctx.arc(w * current, y, 4, 0, Math.PI * 2);
      ctx.fill();
    },
    [window, now, theme],
  );
  return (
    <div style={{ width: '100%', padding: '18px 0' }}>
      <canvas ref={ref} className="rail" style={{ height: 24 }} />
      <div className="row" style={{ justifyContent: 'space-between' }}>
        {['00', '06', '12', '18', '24'].map((t) => (
          <span key={t} className="t-label-sm dim">
            {t}
          </span>
        ))}
      </div>
    </div>
  );
}

export function withAlpha(hex: string, alpha: number): string {
  const m = hex.replace('#', '');
  if (m.length === 6) {
    const a = Math.round(alpha * 255)
      .toString(16)
      .padStart(2, '0');
    return `#${m}${a}`;
  }
  return hex;
}

/** Forces a re-render tick when the theme flips so canvases redraw. */
function useAppThemeTick(): string {
  const [theme, setTheme] = useState(() => document.documentElement.dataset.theme ?? 'light');
  useEffect(() => {
    const observer = new MutationObserver(() => {
      setTheme(document.documentElement.dataset.theme ?? 'light');
    });
    observer.observe(document.documentElement, { attributes: true, attributeFilter: ['data-theme'] });
    return () => observer.disconnect();
  }, []);
  return theme;
}
