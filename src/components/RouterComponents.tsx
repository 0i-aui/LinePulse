import React, { ReactNode } from 'react';
import type { LucideIcon } from 'lucide-react';

export function formatDecimal1(value: number): string {
  return value.toFixed(1);
}

export function formatUsage(mb: number): string {
  if (mb >= 1024 * 1024) return `${(mb / (1024 * 1024)).toFixed(2)} TB`;
  if (mb >= 1024) return `${(mb / 1024).toFixed(2)} GB`;
  return `${mb} MB`;
}

export function formatTimeShort(timestampMs: number): string {
  const d = new Date(timestampMs);
  const hh = String(d.getHours()).padStart(2, '0');
  const mm = String(d.getMinutes()).padStart(2, '0');
  const ss = String(d.getSeconds()).padStart(2, '0');
  return `${hh}:${mm}:${ss}`;
}

interface ElevatedSectionCardProps {
  title: string;
  icon?: LucideIcon;
  trailing?: ReactNode;
  children: ReactNode;
  className?: string;
}

export function ElevatedSectionCard({
  title,
  icon: Icon,
  trailing,
  children,
  className = '',
}: ElevatedSectionCardProps) {
  return (
    <section
      className={`w-full rounded-[24px] bg-[var(--surface-container)] border border-[var(--card-border)] p-4 ${className}`}
    >
      <div className="flex items-center justify-between gap-3 mb-3">
        <div className="flex items-center gap-2 min-w-0 flex-1">
          {Icon && (
            <div className="w-[30px] h-[30px] rounded-[10px] bg-[var(--primary-container)] flex items-center justify-center shrink-0">
              <Icon className="w-[17px] h-[17px] text-[var(--primary)]" />
            </div>
          )}
          <h2 className="text-[15.5px] font-bold leading-[22px] text-[var(--on-surface)] truncate">
            {title}
          </h2>
        </div>
        {trailing && <div className="shrink-0">{trailing}</div>}
      </div>
      {children}
    </section>
  );
}

interface StatusPillProps {
  text: string;
  backgroundColor: string;
  color: string;
  dotColor?: string;
  monospace?: boolean;
  className?: string;
}

export function StatusPill({
  text,
  backgroundColor,
  color,
  dotColor,
  monospace = false,
  className = '',
}: StatusPillProps) {
  return (
    <span
      style={{ backgroundColor, color }}
      className={`inline-flex items-center gap-1.5 rounded-full px-2.5 py-1 text-[11px] font-semibold leading-[14px] whitespace-nowrap shrink-0 ${
        monospace ? 'font-mono-tabular' : ''
      } ${className}`}
    >
      {dotColor && (
        <span
          className="w-[7px] h-[7px] rounded-full shrink-0"
          style={{ backgroundColor: dotColor }}
        />
      )}
      <span>{text}</span>
    </span>
  );
}

interface AlertBannerProps {
  icon: LucideIcon;
  title: string;
  message: string;
  backgroundColor: string;
  color: string;
  action?: ReactNode;
}

export function AlertBanner({
  icon: Icon,
  title,
  message,
  backgroundColor,
  color,
  action,
}: AlertBannerProps) {
  return (
    <div
      style={{ backgroundColor, color }}
      className="w-full rounded-[18px] p-3.5 flex items-center gap-3"
    >
      <div
        className="w-9 h-9 rounded-[10px] flex items-center justify-center shrink-0"
        style={{ backgroundColor: 'color-mix(in srgb, currentColor 14%, transparent)' }}
      >
        <Icon className="w-5 h-5" />
      </div>
      <div className="flex-1 min-w-0">
        <div className="text-[13.5px] font-bold leading-[19px]">{title}</div>
        <div className="text-[12px] leading-[17px] opacity-90 mt-0.5">{message}</div>
      </div>
      {action && <div className="shrink-0">{action}</div>}
    </div>
  );
}

interface InfoRowProps {
  label: string;
  value: string;
  ltrValue?: boolean;
  monospace?: boolean;
  valueColor?: string;
}

export function InfoRow({
  label,
  value,
  ltrValue = false,
  monospace = ltrValue,
  valueColor = 'var(--on-surface)',
}: InfoRowProps) {
  return (
    <div className="flex items-center justify-between gap-3 py-[5px]">
      <span className="text-[13px] text-[var(--on-surface-variant)] truncate">
        {label}
      </span>
      <span
        dir={ltrValue ? 'ltr' : undefined}
        style={{ color: valueColor }}
        className={`text-right leading-[19px] truncate ${
          monospace
            ? 'font-mono-tabular text-[12.5px] font-medium'
            : 'text-[13px] font-medium'
        }`}
      >
        {value}
      </span>
    </div>
  );
}

interface SpeedGaugeCardProps {
  title: string;
  speedMbps: number;
  maxMbps: number;
  accentColor: string;
  icon: LucideIcon;
  gradientId: string;
}

export function SpeedGaugeCard({
  title,
  speedMbps,
  maxMbps,
  accentColor,
  icon: Icon,
  gradientId,
}: SpeedGaugeCardProps) {
  const ratio =
    maxMbps > 0
      ? Math.min(1, Math.max(0, speedMbps / maxMbps))
      : Math.min(1, Math.max(0, speedMbps / 100));
  const pct =
    maxMbps > 0 ? Math.min(100, Math.max(0, Math.floor((speedMbps / maxMbps) * 100))) : 0;

  const size = 112;
  const strokeWidth = 10;
  const radius = (size - strokeWidth) / 2;
  const cx = size / 2;
  const cy = size / 2 + 2;
  const circumference = Math.PI * radius;
  const dashOffset = circumference * (1 - ratio);

  return (
    <div className="flex-1 rounded-[24px] bg-[var(--surface-container)] border border-[var(--card-border)] p-3.5 flex flex-col items-center">
      <div className="flex items-center gap-1.5 text-[13px] font-semibold text-[var(--on-surface-variant)]">
        <Icon className="w-4 h-4" style={{ color: accentColor }} />
        <span>{title}</span>
      </div>
      <div className="relative mt-2.5 w-[112px] h-[74px] flex items-end justify-center">
        <svg
          width={size}
          height={74}
          viewBox={`0 0 ${size} 74`}
          className="overflow-visible"
          aria-hidden="true"
        >
          <defs>
            <linearGradient id={gradientId} x1="0%" y1="0%" x2="100%" y2="0%">
              <stop offset="0%" stopColor={accentColor} stopOpacity="0.65" />
              <stop offset="100%" stopColor={accentColor} stopOpacity="1" />
            </linearGradient>
          </defs>
          <path
            d={`M ${cx - radius} ${cy} A ${radius} ${radius} 0 0 1 ${cx + radius} ${cy}`}
            fill="none"
            stroke="var(--surface-container-highest)"
            strokeWidth={strokeWidth}
            strokeLinecap="round"
          />
          {ratio > 0.005 && (
            <path
              d={`M ${cx - radius} ${cy} A ${radius} ${radius} 0 0 1 ${cx + radius} ${cy}`}
              fill="none"
              stroke={`url(#${gradientId})`}
              strokeWidth={strokeWidth}
              strokeLinecap="round"
              strokeDasharray={circumference}
              strokeDashoffset={dashOffset}
              style={{ transition: 'stroke-dashoffset 450ms cubic-bezier(0.16, 1, 0.3, 1)' }}
            />
          )}
        </svg>
        <div
          dir="ltr"
          className="absolute bottom-0.5 inset-x-0 flex flex-col items-center leading-none"
        >
          <span className="font-mono-tabular text-[21px] font-bold text-[var(--on-surface)]">
            {formatDecimal1(speedMbps)}
          </span>
          <span className="font-mono-tabular text-[11px] font-medium text-[var(--on-surface-variant)] mt-0.5">
            Mbps
          </span>
        </div>
      </div>
      {maxMbps > 0 && (
        <div
          dir="ltr"
          className="mt-1.5 font-mono-tabular text-[11px] font-medium"
          style={{ color: accentColor }}
        >
          Max {formatDecimal1(maxMbps)} • {pct}%
        </div>
      )}
    </div>
  );
}

interface HealthScoreRingProps {
  score: number;
  label: string;
  ringColor: string;
}

export function HealthScoreRing({
  score,
  label,
  ringColor,
}: HealthScoreRingProps) {
  const size = 86;
  const stroke = 8;
  const radius = (size - stroke) / 2;
  const circumference = 2 * Math.PI * radius;
  const ratio = Math.min(1, Math.max(0, score / 100));
  const dashOffset = circumference * (1 - ratio);

  return (
    <div className="relative w-[86px] h-[86px] shrink-0 flex items-center justify-center">
      <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} aria-hidden="true">
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke="var(--surface-container-highest)"
          strokeWidth={stroke}
        />
        <circle
          cx={size / 2}
          cy={size / 2}
          r={radius}
          fill="none"
          stroke={ringColor}
          strokeWidth={stroke}
          strokeLinecap="round"
          strokeDasharray={circumference}
          strokeDashoffset={dashOffset}
          transform={`rotate(-90 ${size / 2} ${size / 2})`}
          style={{ transition: 'stroke-dashoffset 550ms cubic-bezier(0.16, 1, 0.3, 1)' }}
        />
      </svg>
      <div className="absolute inset-0 flex flex-col items-center justify-center leading-tight">
        <span
          className="font-mono-tabular text-[20px] font-bold"
          style={{ color: ringColor }}
        >
          {score}
        </span>
        <span className="text-[11px] font-medium text-[var(--on-surface-variant)]">
          {label}
        </span>
      </div>
    </div>
  );
}

interface QuickActionTileProps {
  icon: LucideIcon;
  label: string;
  tint: string;
  backgroundColor: string;
  onClick: () => void;
  disabled?: boolean;
}

export function QuickActionTile({
  icon: Icon,
  label,
  tint,
  backgroundColor,
  onClick,
  disabled = false,
}: QuickActionTileProps) {
  return (
    <button
      type="button"
      onClick={onClick}
      disabled={disabled}
      style={{
        backgroundColor: disabled ? 'var(--surface-container-high)' : backgroundColor,
        color: disabled ? 'var(--on-surface-variant)' : tint,
      }}
      className="flex-1 min-w-0 rounded-[24px] py-[13px] px-2 flex flex-col items-center justify-center gap-1.5 transition-transform active:scale-[0.97] cursor-pointer disabled:opacity-50 disabled:cursor-not-allowed focus-visible:outline-2 focus-visible:outline-[var(--primary)]"
    >
      <Icon className="w-[22px] h-[22px]" />
      <span className="text-[12px] font-semibold leading-[16px] whitespace-nowrap truncate max-w-full">
        {label}
      </span>
    </button>
  );
}

interface LtrTextFieldProps {
  value: string;
  onChange: (value: string) => void;
  label: string;
  type?: string;
  inputMode?: React.HTMLAttributes<HTMLInputElement>['inputMode'];
  isError?: boolean;
  supportingText?: string | null;
  monospace?: boolean;
  disabled?: boolean;
  trailing?: ReactNode;
  placeholder?: string;
}

export function LtrTextField({
  value,
  onChange,
  label,
  type = 'text',
  inputMode,
  isError = false,
  supportingText,
  monospace = true,
  disabled = false,
  trailing,
  placeholder,
}: LtrTextFieldProps) {
  return (
    <div className="w-full">
      <label className="block text-[12px] font-medium text-[var(--on-surface-variant)] mb-1">
        {label}
      </label>
      <div className="relative flex items-center">
        <input
          dir="ltr"
          type={type}
          inputMode={inputMode}
          value={value}
          disabled={disabled}
          placeholder={placeholder}
          autoComplete={type === 'password' ? 'new-password' : 'off'}
          spellCheck={false}
          onChange={(e) => onChange(e.target.value)}
          className={`w-full h-12 rounded-[14px] bg-transparent border px-3.5 text-[13.5px] text-[var(--on-surface)] placeholder:text-[var(--on-surface-variant)]/50 outline-none transition-colors ${
            trailing ? 'pl-11' : ''
          } ${monospace ? 'font-mono-tabular' : ''} ${
            isError
              ? 'border-[var(--error)] focus:border-[var(--error)]'
              : 'border-[var(--outline-variant)] focus:border-[var(--primary)]'
          } disabled:opacity-50`}
        />
        {trailing && (
          <div className="absolute left-1.5 flex items-center">{trailing}</div>
        )}
      </div>
      {supportingText && (
        <p
          className={`text-[11.5px] mt-1 leading-[16px] ${
            isError ? 'text-[var(--error)]' : 'text-[var(--on-surface-variant)]'
          }`}
        >
          {supportingText}
        </p>
      )}
    </div>
  );
}

interface SwitchToggleProps {
  checked: boolean;
  onChange: (checked: boolean) => void;
  ariaLabel: string;
  disabled?: boolean;
}

export function SwitchToggle({
  checked,
  onChange,
  ariaLabel,
  disabled = false,
}: SwitchToggleProps) {
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-label={ariaLabel}
      disabled={disabled}
      onClick={() => onChange(!checked)}
      className={`relative inline-flex h-[30px] w-[52px] shrink-0 items-center rounded-full border-2 transition-colors cursor-pointer focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-[var(--primary)] disabled:opacity-50 disabled:cursor-not-allowed ${
        checked
          ? 'bg-[var(--primary)] border-[var(--primary)]'
          : 'bg-[var(--surface-container-highest)] border-[var(--outline)]'
      }`}
    >
      <span
        className={`pointer-events-none inline-block rounded-full bg-white shadow transition-transform ${
          checked
            ? 'h-[22px] w-[22px] -translate-x-[23px]'
            : 'h-[16px] w-[16px] -translate-x-[4px] bg-[var(--on-surface-variant)]'
        }`}
      />
    </button>
  );
}

interface UsageBreakdownBarProps {
  rxMb: number;
  txMb: number;
}

export function UsageBreakdownBar({ rxMb, txMb }: UsageBreakdownBarProps) {
  const total = Math.max(1, rxMb + txMb);
  const rxPct = Math.min(100, Math.max(2, (rxMb / total) * 100));
  const txPct = txMb > 0 ? Math.max(2, 100 - rxPct) : 0;

  return (
    <div className="w-full">
      <div className="w-full h-2 rounded-full bg-[var(--surface-container-highest)] flex overflow-hidden gap-0.5">
        {rxMb > 0 && (
          <div
            className="h-full bg-[var(--primary)] transition-all duration-300"
            style={{ width: `${rxPct}%` }}
          />
        )}
        {txMb > 0 && (
          <div
            className="h-full bg-[var(--secondary)] transition-all duration-300"
            style={{ width: `${txPct}%` }}
          />
        )}
      </div>
      <div className="flex items-center justify-between mt-1.5 text-[11px] font-mono-tabular text-[var(--on-surface-variant)]">
        <span className="inline-flex items-center gap-1.5" dir="ltr">
          <span className="w-2 h-2 rounded-full bg-[var(--primary)]" />↓{' '}
          {formatUsage(rxMb)}
        </span>
        <span className="inline-flex items-center gap-1.5" dir="ltr">
          <span className="w-2 h-2 rounded-full bg-[var(--secondary)]" />↑{' '}
          {formatUsage(txMb)}
        </span>
      </div>
    </div>
  );
}

interface LineTrendSparklineProps {
  values: number[];
  lineColor: string;
  unit?: string;
  gradientId: string;
}

export function LineTrendSparkline({
  values,
  lineColor,
  unit = 'Mbps',
  gradientId,
}: LineTrendSparklineProps) {
  if (values.length < 2) {
    return (
      <div className="w-full h-11 rounded-[12px] bg-[var(--surface-container-highest)]/50 flex items-center justify-center text-[11px] font-medium text-[var(--on-surface-variant)]">
        سيظهر رسم الاستقرار بعد التحديث التالي
      </div>
    );
  }

  const minVal = Math.min(...values);
  const maxVal = Math.max(...values);
  const span = maxVal - minVal > 0.2 ? maxVal - minVal : 1;

  const w = 320;
  const h = 52;
  const padY = 6;
  const usableH = h - padY * 2;
  const stepX = w / Math.max(1, values.length - 1);

  const pts = values.map((v, idx) => {
    const norm = Math.min(1, Math.max(0, (v - minVal) / span));
    return { x: idx * stepX, y: padY + usableH * (1 - norm) };
  });

  let strokePath = `M ${pts[0].x} ${pts[0].y}`;
  for (let i = 1; i < pts.length; i++) {
    const prev = pts[i - 1];
    const curr = pts[i];
    const midX = (prev.x + curr.x) / 2;
    strokePath += ` C ${midX} ${prev.y}, ${midX} ${curr.y}, ${curr.x} ${curr.y}`;
  }
  const fillPath = `${strokePath} L ${pts[pts.length - 1].x} ${h} L ${pts[0].x} ${h} Z`;
  const last = pts[pts.length - 1];

  return (
    <div className="w-full">
      <svg
        viewBox={`0 0 ${w} ${h}`}
        preserveAspectRatio="none"
        className="w-full h-[52px] block overflow-visible"
        aria-hidden="true"
      >
        <defs>
          <linearGradient id={gradientId} x1="0%" y1="0%" x2="0%" y2="100%">
            <stop offset="0%" stopColor={lineColor} stopOpacity="0.26" />
            <stop offset="100%" stopColor={lineColor} stopOpacity="0" />
          </linearGradient>
        </defs>
        <path d={fillPath} fill={`url(#${gradientId})`} />
        <path
          d={strokePath}
          fill="none"
          stroke={lineColor}
          strokeWidth={2.5}
          strokeLinecap="round"
        />
        <circle cx={last.x} cy={last.y} r={4} fill={lineColor} />
        <circle cx={last.x} cy={last.y} r={1.8} fill="#FFFFFF" />
      </svg>
      <div
        dir="ltr"
        className="flex items-center justify-between mt-1 font-mono-tabular text-[11px]"
      >
        <span className="text-[var(--on-surface-variant)]">
          Min {formatDecimal1(minVal)} {unit}
        </span>
        <span style={{ color: lineColor }}>
          Max {formatDecimal1(maxVal)} {unit}
        </span>
      </div>
    </div>
  );
}
