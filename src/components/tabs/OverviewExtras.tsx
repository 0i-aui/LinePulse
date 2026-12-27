import React, { useState } from 'react';
import {
  BarChart3,
  GitCompare,
  Trash2,
} from 'lucide-react';
import {
  DailyUsageEntry,
  DslBaselineSnapshot,
  DslInfo,
} from '../../data/routerModels';
import {
  ElevatedSectionCard,
  formatDecimal1,
  formatTimeShort,
  formatUsage,
  StatusPill,
} from '../RouterComponents';

export function DailyUsageChartCard({
  entries,
  dailyBudgetGb,
  onClearUsage,
}: {
  entries: DailyUsageEntry[];
  dailyBudgetGb: number;
  onClearUsage: () => void;
}) {
  const recent = entries.slice(-7);
  const budgetMb = Math.max(1, dailyBudgetGb * 1024);
  const maxMb = Math.max(
    budgetMb,
    ...recent.map((e) => e.usedMb),
    1024,
  );
  const todayEntry = recent[recent.length - 1];
  const todayGb = todayEntry ? todayEntry.usedMb / 1024 : 0;
  const isOverBudget = dailyBudgetGb > 0 && todayGb > dailyBudgetGb;

  return (
    <ElevatedSectionCard
      title="سجل الاستهلاك اليومي"
      icon={BarChart3}
      trailing={
        entries.length > 0 ? (
          <button
            type="button"
            onClick={onClearUsage}
            aria-label="مسح سجل الاستهلاك"
            className="w-8 h-8 rounded-full flex items-center justify-center text-[var(--error)] hover:bg-[var(--error-container)]/50 cursor-pointer"
          >
            <Trash2 className="w-3.5 h-3.5" />
          </button>
        ) : undefined
      }
    >
      {recent.length === 0 ? (
        <p className="text-[12px] text-[var(--on-surface-variant)] leading-[18px]">
          سيتم تسجيل استهلاك كل يوم تلقائيًا من عدادات الراوتر الفعلية ومقارنته
          بالحد اليومي المسموح ({formatDecimal1(dailyBudgetGb)} GB).
        </p>
      ) : (
        <>
          <div className="flex items-center justify-between gap-2 mb-3 text-[12px]">
            <span className="text-[var(--on-surface-variant)]">
              المسجّل اليوم:{' '}
              <strong
                dir="ltr"
                className="font-mono-tabular text-[var(--on-surface)]"
              >
                {formatUsage(todayEntry?.usedMb ?? 0)}
              </strong>
            </span>
            <StatusPill
              text={isOverBudget ? 'تجاوز الحد اليومي' : 'ضمن الميزانية'}
              backgroundColor={
                isOverBudget
                  ? 'var(--error-container)'
                  : 'var(--tertiary-container)'
              }
              color={
                isOverBudget
                  ? 'var(--on-error-container)'
                  : 'var(--on-tertiary-container)'
              }
            />
          </div>

          <div className="grid grid-cols-7 gap-1.5 items-end h-[112px] px-1">
            {recent.map((entry) => {
              const pct = Math.max(4, Math.min(100, (entry.usedMb / maxMb) * 100));
              const over = entry.usedMb > budgetMb;
              const shortDay = entry.date.slice(5);
              return (
                <div
                  key={entry.date}
                  className="flex flex-col items-center justify-end h-full gap-1"
                >
                  <span
                    dir="ltr"
                    className="font-mono-tabular text-[10px] text-[var(--on-surface-variant)]"
                  >
                    {(entry.usedMb / 1024).toFixed(1)}
                  </span>
                  <div className="w-full flex-1 flex items-end bg-[var(--surface-container-high)] rounded-[8px] overflow-hidden">
                    <div
                      className="w-full rounded-[8px] transition-all duration-300"
                      style={{
                        height: `${pct}%`,
                        backgroundColor: over
                          ? 'var(--error)'
                          : 'var(--primary)',
                      }}
                    />
                  </div>
                  <span
                    dir="ltr"
                    className="font-mono-tabular text-[9.5px] text-[var(--on-surface-variant)]"
                  >
                    {shortDay}
                  </span>
                </div>
              );
            })}
          </div>
        </>
      )}
    </ElevatedSectionCard>
  );
}

function DeltaCell({
  label,
  before,
  after,
  unit,
  higherIsBetter,
}: {
  label: string;
  before: number;
  after: number;
  unit: string;
  higherIsBetter: boolean;
}) {
  const diff = Number((after - before).toFixed(1));
  const improved = higherIsBetter ? diff > 0 : diff < 0;
  const regressed = higherIsBetter ? diff < 0 : diff > 0;
  const color = improved
    ? 'var(--tertiary)'
    : regressed
      ? 'var(--error)'
      : 'var(--on-surface-variant)';
  const sign = diff > 0 ? '+' : '';

  return (
    <div className="flex items-center justify-between gap-2 py-1.5 border-b border-[var(--outline-variant)]/50 last:border-b-0 text-[12px]">
      <span className="text-[var(--on-surface-variant)]">{label}</span>
      <div className="flex items-center gap-2 font-mono-tabular" dir="ltr">
        <span className="text-[var(--on-surface-variant)]">
          {before} → {after} {unit}
        </span>
        <span className="font-bold min-w-[54px] text-left" style={{ color }}>
          {diff === 0 ? 'ثابت' : `${sign}${diff}`}
        </span>
      </div>
    </div>
  );
}

export function DslBeforeAfterCard({
  dsl,
  baseline,
  onSaveBaseline,
  onClearBaseline,
}: {
  dsl: DslInfo;
  baseline: DslBaselineSnapshot | null;
  onSaveBaseline: (label: string) => void;
  onClearBaseline: () => void;
}) {
  const [label, setLabel] = useState('قبل تغيير السبليتر/السلك');

  return (
    <ElevatedSectionCard
      title="مقارنة حالة الخط (قبل / بعد)"
      icon={GitCompare}
      trailing={
        baseline ? (
          <button
            type="button"
            onClick={onClearBaseline}
            className="text-[12px] font-semibold text-[var(--error)] hover:opacity-80 cursor-pointer"
          >
            مسح
          </button>
        ) : undefined
      }
    >
      <p className="text-[12px] text-[var(--on-surface-variant)] leading-[18px] mb-3">
        احفظ قراءة الخط الحالية ثم افصل السبليتر أو راجع التوصيلات الأرضية، وبعدها
        ستظهر الفروقات بالأرقام فورًا.
      </p>

      {baseline ? (
        <div className="rounded-[16px] bg-[var(--surface-container-high)] p-3 mb-3">
          <div className="flex items-center justify-between gap-2 mb-2">
            <span className="text-[12.5px] font-bold text-[var(--on-surface)] truncate">
              المرجع: {baseline.label}
            </span>
            <span
              dir="ltr"
              className="font-mono-tabular text-[11px] text-[var(--on-surface-variant)] shrink-0"
            >
              {formatTimeShort(baseline.capturedAtMs)}
            </span>
          </div>
          <DeltaCell
            label="سرعة التنزيل"
            before={baseline.downstreamMbps}
            after={dsl.downstreamMbps}
            unit="Mbps"
            higherIsBetter
          />
          <DeltaCell
            label="أقصى قدرة للخط"
            before={baseline.maxDownstreamMbps}
            after={dsl.maxDownstreamMbps}
            unit="Mbps"
            higherIsBetter
          />
          <DeltaCell
            label="هامش الضوضاء (SNR)"
            before={baseline.noiseMarginDb}
            after={dsl.noiseMarginDb}
            unit="dB"
            higherIsBetter
          />
          <DeltaCell
            label="التوهين"
            before={baseline.attenuationDb}
            after={dsl.attenuationDb}
            unit="dB"
            higherIsBetter={false}
          />
          <DeltaCell
            label="أخطاء CRC"
            before={baseline.crcErrors}
            after={dsl.crcErrors}
            unit=""
            higherIsBetter={false}
          />
        </div>
      ) : null}

      <div className="flex items-center gap-2">
        <input
          type="text"
          value={label}
          maxLength={48}
          onChange={(e) => setLabel(e.target.value)}
          placeholder="وصف القراءة"
          className="flex-1 h-10 rounded-[12px] bg-transparent border border-[var(--outline-variant)] px-3 text-[12.5px] text-[var(--on-surface)] outline-none focus:border-[var(--primary)]"
        />
        <button
          type="button"
          onClick={() => onSaveBaseline(label)}
          className="px-4 h-10 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[12.5px] font-bold whitespace-nowrap hover:opacity-92 cursor-pointer"
        >
          حفظ كمرجع
        </button>
      </div>
    </ElevatedSectionCard>
  );
}
