import React from 'react';
import {
  Activity,
  AlertTriangle,
  ArrowDown,
  ArrowUp,
  CheckCircle2,
  Clock,
  Copy,
  Database,
  Gauge,
  Info,
  Power,
  RefreshCw,
  Router,
  Settings,
  Signal,
  Smartphone,
  Wifi,
} from 'lucide-react';
import {
  buildSupportReport,
  computeQuotaMetrics,
  evaluateDslHealth,
  LineHistoryPoint,
  QuotaConfig,
  recommendedVodafoneTier,
  RouterSnapshot,
} from '../../data/routerModels';
import { NetworkDiagnostics } from '../../data/networkDiagnostics';
import {
  AlertBanner,
  ElevatedSectionCard,
  formatDecimal1,
  formatTimeShort,
  formatUsage,
  HealthScoreRing,
  InfoRow,
  LineTrendSparkline,
  QuickActionTile,
  SpeedGaugeCard,
  StatusPill,
  UsageBreakdownBar,
} from '../RouterComponents';

interface OverviewTabProps {
  snapshot: RouterSnapshot | null;
  lineHistory: LineHistoryPoint[];
  quota: QuotaConfig;
  isLoading: boolean;
  loadError: string | null;
  hideSensitiveInfo: boolean;
  onCopiedMessage: (msg: string) => void;
  onRetry: () => void;
  onEditQuota: () => void;
  onOpenSettings: () => void;
  onOpenWifi: () => void;
  onOpenDevices: () => void;
  onReconnectClick: () => void;
  onRebootClick: () => void;
}

export function OverviewTab({
  snapshot,
  lineHistory,
  quota,
  isLoading,
  loadError,
  hideSensitiveInfo,
  onCopiedMessage,
  onRetry,
  onEditQuota,
  onOpenSettings,
  onOpenWifi,
  onOpenDevices,
  onReconnectClick,
  onRebootClick,
}: OverviewTabProps) {
  if (snapshot === null && isLoading) {
    return (
      <div className="flex flex-col items-center justify-center py-20 gap-3.5">
        <div className="w-9 h-9 rounded-full border-[3px] border-[var(--surface-container-highest)] border-t-[var(--primary)] animate-spin" />
        <p className="text-[13.5px] text-[var(--on-surface-variant)]">
          جارٍ قراءة بيانات الراوتر…
        </p>
      </div>
    );
  }

  return (
    <div className="space-y-3.5 pb-6">
      {snapshot?.isMockData && (
        <AlertBanner
          icon={Info}
          title="وضع المعاينة التجريبي"
          message="البيانات المعروضة تجريبية. للاتصال براوتر فودافون الحقيقي افتح الإعدادات."
          backgroundColor="var(--warning-container)"
          color="var(--on-warning-container)"
          action={
            <button
              type="button"
              onClick={onOpenSettings}
              className="px-3 py-1.5 rounded-full text-[12.5px] font-bold hover:bg-black/5 cursor-pointer whitespace-nowrap"
            >
              إعدادات
            </button>
          }
        />
      )}

      {loadError && (
        <div className="rounded-[24px] bg-[var(--error-container)] text-[var(--on-error-container)] p-4">
          <div className="flex items-center gap-2 font-bold text-[14px]">
            <AlertTriangle className="w-5 h-5 shrink-0" />
            <span>حالة الاتصال بالراوتر</span>
          </div>
          <p className="text-[13px] mt-1.5 leading-[20px]">{loadError}</p>
          <div className="flex flex-wrap items-center gap-2 mt-3">
            <button
              type="button"
              onClick={onRetry}
              disabled={isLoading}
              className="px-4 py-2 rounded-full bg-[var(--error)] text-[var(--on-error)] text-[13px] font-bold cursor-pointer disabled:opacity-50"
            >
              إعادة المحاولة
            </button>
            <button
              type="button"
              onClick={onOpenSettings}
              className="px-4 py-2 rounded-full border border-[var(--on-error-container)]/40 text-[13px] font-semibold cursor-pointer"
            >
              إعدادات الاتصال
            </button>
          </div>
        </div>
      )}

      {snapshot && (
        <OverviewContent
          snapshot={snapshot}
          lineHistory={lineHistory}
          quota={quota}
          hideSensitiveInfo={hideSensitiveInfo}
          onCopiedMessage={onCopiedMessage}
          onEditQuota={onEditQuota}
          onOpenSettings={onOpenSettings}
          onOpenWifi={onOpenWifi}
          onOpenDevices={onOpenDevices}
          onReconnectClick={onReconnectClick}
          onRebootClick={onRebootClick}
        />
      )}
    </div>
  );
}

function OverviewContent({
  snapshot,
  lineHistory,
  quota,
  hideSensitiveInfo,
  onCopiedMessage,
  onEditQuota,
  onOpenSettings,
  onOpenWifi,
  onOpenDevices,
  onReconnectClick,
  onRebootClick,
}: {
  snapshot: RouterSnapshot;
  lineHistory: LineHistoryPoint[];
  quota: QuotaConfig;
  hideSensitiveInfo: boolean;
  onCopiedMessage: (msg: string) => void;
  onEditQuota: () => void;
  onOpenSettings: () => void;
  onOpenWifi: () => void;
  onOpenDevices: () => void;
  onReconnectClick: () => void;
  onRebootClick: () => void;
}) {
  const health = evaluateDslHealth(snapshot.dsl);
  const { usedFraction, dailyBudgetGb } = computeQuotaMetrics(quota);
  const pctRemaining = Math.min(
    100,
    Math.max(0, Math.round((1 - usedFraction) * 100)),
  );
  const quotaColor =
    pctRemaining >= 40
      ? 'var(--tertiary)'
      : pctRemaining >= 20
        ? 'var(--warning)'
        : 'var(--error)';
  const scoreColor =
    health.score >= 85
      ? 'var(--tertiary)'
      : health.score >= 60
        ? 'var(--warning)'
        : 'var(--error)';
  const onlineCount = snapshot.devices.filter(
    (d) => d.isOnline && !d.isBlocked,
  ).length;
  const downHistory = lineHistory.map((p) => p.downstreamMbps);
  const snrHistory = lineHistory.map((p) => p.noiseMarginDb);
  const wanDisplay = hideSensitiveInfo
    ? snapshot.status.wanIpMasked
    : snapshot.status.wanIp;

  return (
    <>
      {/* Hero Router Status Card */}
      <div
        className="relative overflow-hidden rounded-[28px] p-[18px] text-white"
        style={{
          background:
            'linear-gradient(135deg, var(--hero-start), var(--hero-end))',
        }}
      >
        <svg
          className="absolute inset-0 w-full h-full pointer-events-none"
          aria-hidden="true"
        >
          {[42, 74, 108, 144].map((r) => (
            <circle
              key={r}
              cx="14%"
              cy="50%"
              r={r}
              fill="none"
              stroke="var(--hero-accent)"
              strokeOpacity="0.14"
              strokeWidth="1.5"
            />
          ))}
        </svg>

        <div className="relative z-10">
          <div className="flex items-center justify-between gap-2">
            <StatusPill
              text={snapshot.isMockData ? 'وضع المعاينة' : 'متصل بالراوتر'}
              backgroundColor="rgba(255,255,255,0.12)"
              color="#FFFFFF"
              dotColor={snapshot.isMockData ? '#FBBF24' : 'var(--online-dot)'}
            />
            <div className="flex items-center gap-1.5 text-white/85">
              <Clock className="w-3.5 h-3.5 text-white/70" />
              <span dir="ltr" className="font-mono-tabular text-[11px]">
                {snapshot.status.uptime}
              </span>
            </div>
          </div>

          <div className="flex items-center gap-3 mt-3.5">
            <div
              className="w-[46px] h-[46px] rounded-[14px] flex items-center justify-center shrink-0"
              style={{
                backgroundColor:
                  'color-mix(in srgb, var(--hero-accent) 22%, transparent)',
              }}
            >
              <Signal className="w-[26px] h-[26px] text-white" />
            </div>
            <div className="min-w-0 flex-1">
              <h1 className="text-[20px] font-bold leading-[27px] truncate">
                {snapshot.status.model}
              </h1>
              <p className="text-[12px] text-white/78 truncate">
                {snapshot.status.connectionState}
              </p>
            </div>
          </div>

          <div className="mt-3.5 rounded-[14px] bg-white/[0.08] pr-3 pl-1 py-1 flex items-center gap-2.5">
            <span className="text-[12px] font-medium text-white/72 whitespace-nowrap">
              WAN IP
            </span>
            <span
              dir="ltr"
              className="font-mono-tabular text-[13px] font-semibold text-white flex-1 truncate text-left"
            >
              {wanDisplay}
            </span>
            {snapshot.status.wanIp !== '--' && (
              <button
                type="button"
                aria-label="نسخ WAN IP"
                onClick={async () => {
                  await NetworkDiagnostics.copyToClipboard(
                    snapshot.status.wanIp,
                  );
                  onCopiedMessage('تم نسخ WAN IP');
                }}
                className="w-10 h-10 rounded-full flex items-center justify-center hover:bg-white/10 transition-colors cursor-pointer shrink-0"
              >
                <Copy className="w-[18px] h-[18px] text-white/90" />
              </button>
            )}
          </div>
        </div>
      </div>

      {/* Quick Actions Row */}
      <div className="grid grid-cols-4 gap-2">
        <QuickActionTile
          icon={RefreshCw}
          label="تغيير IP"
          tint="var(--secondary)"
          backgroundColor="color-mix(in srgb, var(--secondary-container) 75%, transparent)"
          onClick={onReconnectClick}
        />
        <QuickActionTile
          icon={Power}
          label="ريستارت"
          tint="var(--primary)"
          backgroundColor="color-mix(in srgb, var(--primary-container) 80%, transparent)"
          onClick={onRebootClick}
        />
        <QuickActionTile
          icon={Copy}
          label="تقرير 888"
          tint="var(--tertiary)"
          backgroundColor="color-mix(in srgb, var(--tertiary-container) 80%, transparent)"
          onClick={async () => {
            const report = buildSupportReport(snapshot, hideSensitiveInfo);
            await NetworkDiagnostics.copyToClipboard(report);
            onCopiedMessage('تم نسخ تقرير الخط لدعم فودافون');
          }}
        />
        <QuickActionTile
          icon={Settings}
          label="الإعدادات"
          tint="var(--on-surface)"
          backgroundColor="var(--surface-container-high)"
          onClick={onOpenSettings}
        />
      </div>

      {/* Dual Speed Gauges */}
      <div className="grid grid-cols-2 gap-3">
        <SpeedGaugeCard
          title="التنزيل"
          speedMbps={snapshot.dsl.downstreamMbps}
          maxMbps={snapshot.dsl.maxDownstreamMbps}
          accentColor="var(--primary)"
          icon={ArrowDown}
          gradientId="gauge-down-grad"
        />
        <SpeedGaugeCard
          title="الرفع"
          speedMbps={snapshot.dsl.upstreamMbps}
          maxMbps={snapshot.dsl.maxUpstreamMbps}
          accentColor="var(--secondary)"
          icon={ArrowUp}
          gradientId="gauge-up-grad"
        />
      </div>

      {/* Vodafone Quota Calculator */}
      <ElevatedSectionCard
        title="حاسبة الباقة الشهرية"
        icon={Database}
        trailing={
          <button
            type="button"
            onClick={onEditQuota}
            className="px-3 py-1.5 rounded-full text-[13px] font-bold text-[var(--primary)] hover:bg-[var(--primary-container)]/50 cursor-pointer"
          >
            تعديل
          </button>
        }
      >
        <div className="flex items-end justify-between gap-3">
          <div>
            <div className="text-[12px] font-medium text-[var(--on-surface-variant)]">
              المتبقي من باقة {quota.totalGb} GB
            </div>
            <div
              dir="ltr"
              className="font-mono-tabular text-[23px] font-bold leading-[30px] text-right"
              style={{ color: quotaColor }}
            >
              {formatDecimal1(quota.remainingGb)} GB
            </div>
          </div>
          <StatusPill
            text={`${pctRemaining}% متبقي`}
            backgroundColor={`color-mix(in srgb, ${quotaColor} 14%, transparent)`}
            color={quotaColor}
          />
        </div>
        <div className="mt-2.5 w-full h-[9px] rounded-full bg-[var(--surface-container-highest)] overflow-hidden">
          <div
            className="h-full rounded-full transition-all duration-300"
            style={{
              width: `${Math.min(100, Math.max(0, (1 - usedFraction) * 100))}%`,
              backgroundColor: quotaColor,
            }}
          />
        </div>
        <div className="mt-2.5 flex items-center justify-between text-[12px] gap-2">
          <span className="font-semibold text-[var(--on-surface)]">
            المسموح يوميًا: {formatDecimal1(dailyBudgetGb)} GB
          </span>
          <span className="text-[var(--on-surface-variant)]">
            باقي {quota.daysLeftInCycle} يوم للتجديد
          </span>
        </div>
      </ElevatedSectionCard>

      {/* DSL Health Score & Diagnostics */}
      <ElevatedSectionCard
        title="جودة خط الإنترنت"
        icon={Gauge}
        trailing={
          <StatusPill
            text={snapshot.dsl.modulation}
            backgroundColor="var(--surface-container-high)"
            color="var(--on-surface-variant)"
            monospace
          />
        }
      >
        <div className="flex items-center gap-4">
          <HealthScoreRing
            score={health.score}
            label={health.overallLabel}
            ringColor={scoreColor}
          />
          <div className="flex-1 min-w-0">
            <InfoRow
              label="SNR التنزيل"
              value={`${snapshot.dsl.noiseMarginDb} dB`}
              ltrValue
              valueColor={scoreColor}
            />
            <InfoRow
              label="التوهين"
              value={`${snapshot.dsl.attenuationDb} dB`}
              ltrValue
            />
            <InfoRow
              label="الباقة الأنسب"
              value={recommendedVodafoneTier(snapshot.dsl)}
              monospace={false}
            />
          </div>
        </div>

        {(snapshot.dsl.upstreamNoiseMarginDb > 0 ||
          snapshot.dsl.upstreamAttenuationDb > 0 ||
          snapshot.dsl.crcErrors > 0 ||
          snapshot.dsl.fecErrors > 0) && (
          <>
            <hr className="my-2.5 border-[var(--outline-variant)]" />
            {snapshot.dsl.upstreamNoiseMarginDb > 0 && (
              <InfoRow
                label="SNR الرفع"
                value={`${snapshot.dsl.upstreamNoiseMarginDb} dB`}
                ltrValue
              />
            )}
            {snapshot.dsl.upstreamAttenuationDb > 0 && (
              <InfoRow
                label="التوهين (رفع)"
                value={`${snapshot.dsl.upstreamAttenuationDb} dB`}
                ltrValue
              />
            )}
            {snapshot.dsl.crcErrors > 0 && (
              <InfoRow
                label="أخطاء CRC"
                value={String(snapshot.dsl.crcErrors)}
                ltrValue
                valueColor={
                  snapshot.dsl.crcErrors >= 100
                    ? 'var(--error)'
                    : 'var(--warning)'
                }
              />
            )}
            {snapshot.dsl.fecErrors > 0 && (
              <InfoRow
                label="أخطاء FEC"
                value={String(snapshot.dsl.fecErrors)}
                ltrValue
              />
            )}
          </>
        )}

        <hr className="my-2.5 border-[var(--outline-variant)]" />
        <div className="space-y-1.5">
          {health.notes.map((note, idx) => (
            <div key={idx} className="flex items-start gap-2">
              {health.score >= 85 ? (
                <CheckCircle2
                  className="w-4 h-4 mt-0.5 shrink-0"
                  style={{ color: scoreColor }}
                />
              ) : (
                <Info
                  className="w-4 h-4 mt-0.5 shrink-0"
                  style={{ color: scoreColor }}
                />
              )}
              <span className="text-[12px] leading-[17px] text-[var(--on-surface-variant)]">
                {note}
              </span>
            </div>
          ))}
        </div>

        <div className="mt-3 space-y-2.5">
          <div>
            <div className="text-[12px] font-medium text-[var(--on-surface-variant)] mb-1.5">
              استقرار سرعة التنزيل ({lineHistory.length} قراءة)
            </div>
            <LineTrendSparkline
              values={downHistory}
              lineColor="var(--primary)"
              unit="Mbps"
              gradientId="spark-down-grad"
            />
          </div>
          {snrHistory.length >= 2 && (
            <div>
              <div className="text-[12px] font-medium text-[var(--on-surface-variant)] mb-1.5">
                استقرار SNR (هامش الضوضاء)
              </div>
              <LineTrendSparkline
                values={snrHistory}
                lineColor={scoreColor}
                unit="dB"
                gradientId="spark-snr-grad"
              />
            </div>
          )}
        </div>
      </ElevatedSectionCard>

      {/* Network Summary & Usage */}
      <ElevatedSectionCard title="ملخص الشبكة والجلسة" icon={Wifi}>
        <div className="grid grid-cols-2 gap-2.5 mb-2.5">
          <button
            type="button"
            onClick={onOpenWifi}
            className="rounded-[18px] bg-[var(--surface-container-high)] p-3 text-right hover:opacity-90 transition-opacity cursor-pointer min-w-0"
          >
            <div className="flex items-center gap-1.5 text-[11px] text-[var(--on-surface-variant)]">
              <Wifi className="w-4 h-4 text-[var(--primary)] shrink-0" />
              <span className="truncate">واي فاي 2.4G</span>
            </div>
            <div
              dir="ltr"
              className="mt-1.5 font-mono-tabular text-[13px] font-bold text-[var(--on-surface)] truncate text-right"
            >
              {snapshot.wifi.ssid}
            </div>
          </button>
          <button
            type="button"
            onClick={onOpenDevices}
            className="rounded-[18px] bg-[var(--surface-container-high)] p-3 text-right hover:opacity-90 transition-opacity cursor-pointer min-w-0"
          >
            <div className="flex items-center gap-1.5 text-[11px] text-[var(--on-surface-variant)]">
              <Smartphone className="w-4 h-4 text-[var(--primary)] shrink-0" />
              <span className="truncate">الأجهزة المتصلة</span>
            </div>
            <div
              dir="ltr"
              className="mt-1.5 font-mono-tabular text-[13px] font-bold text-[var(--on-surface)] truncate text-right"
            >
              {onlineCount} / {snapshot.wifi.maxDevices}
            </div>
          </button>
        </div>

        {snapshot.wifi.ssid5g && (
          <div className="flex items-center justify-between gap-2 py-[5px]">
            <span className="text-[13px] text-[var(--on-surface-variant)] whitespace-nowrap">
              شبكة 5 GHz
            </span>
            <div className="flex items-center gap-1.5 min-w-0">
              <StatusPill
                text={snapshot.wifi.enabled5g ? 'مفعّلة' : 'معطّلة'}
                backgroundColor={
                  snapshot.wifi.enabled5g
                    ? 'var(--tertiary-container)'
                    : 'var(--surface-container-high)'
                }
                color={
                  snapshot.wifi.enabled5g
                    ? 'var(--on-tertiary-container)'
                    : 'var(--on-surface-variant)'
                }
              />
              <span
                dir="ltr"
                className="font-mono-tabular text-[12px] font-medium text-[var(--on-surface)] truncate"
              >
                {snapshot.wifi.ssid5g}
              </span>
            </div>
          </div>
        )}

        <InfoRow label="DNS الأساسي" value={snapshot.primaryDns} ltrValue />
        <InfoRow
          label="استهلاك الجلسة"
          value={formatUsage(snapshot.usageTodayMb)}
          ltrValue
        />
        {(snapshot.rxMb > 0 || snapshot.txMb > 0) && (
          <div className="mt-2">
            <UsageBreakdownBar rxMb={snapshot.rxMb} txMb={snapshot.txMb} />
          </div>
        )}
      </ElevatedSectionCard>

      {/* Hardware Info */}
      <ElevatedSectionCard
        title="معلومات الجهاز"
        icon={Router}
        trailing={
          <StatusPill
            text={formatTimeShort(snapshot.capturedAtMs)}
            backgroundColor="var(--surface-container-high)"
            color="var(--on-surface-variant)"
            monospace
          />
        }
      >
        <InfoRow label="الموديل" value={snapshot.status.model} ltrValue />
        <InfoRow label="الفيرموير" value={snapshot.status.firmware} ltrValue />
        <InfoRow label="حالة الخط" value={snapshot.dsl.lineStatus} ltrValue />
        <InfoRow
          label="السيريال"
          value={snapshot.status.serialNumber}
          ltrValue
        />
        <InfoRow
          label="معدل التحديث"
          value={
            lineHistory.length > 0 ? `${lineHistory.length} قراءة` : 'جديد'
          }
        />
      </ElevatedSectionCard>
    </>
  );
}
