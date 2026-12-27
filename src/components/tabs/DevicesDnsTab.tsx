import React, { useEffect, useMemo, useState } from 'react';
import {
  Activity,
  Ban,
  Cable,
  Copy,
  Gamepad2,
  Globe,
  Laptop,
  Pencil,
  Plus,
  Search,
  SearchX,
  Smartphone,
  Tv,
  Wifi,
  X,
} from 'lucide-react';
import {
  ConnectedDevice,
  DNS_PRESETS,
  NetworkValidators,
  RouterSnapshot,
} from '../../data/routerModels';
import {
  NetworkDiagnostics,
  PingTargetResult,
} from '../../data/networkDiagnostics';
import {
  ElevatedSectionCard,
  LtrTextField,
  StatusPill,
} from '../RouterComponents';

enum DeviceFilter {
  ALL = 'ALL',
  ONLINE = 'ONLINE',
  BLOCKED = 'BLOCKED',
}

const FILTER_LABELS: Record<DeviceFilter, string> = {
  [DeviceFilter.ALL]: 'الكل',
  [DeviceFilter.ONLINE]: 'متصل',
  [DeviceFilter.BLOCKED]: 'محظور',
};

interface DevicesDnsTabProps {
  snapshot: RouterSnapshot | null;
  deviceAliases: Record<string, string>;
  isBusy: boolean;
  hideSensitiveInfo: boolean;
  pingResults: PingTargetResult[];
  isPinging: boolean;
  onCopiedMessage: (msg: string) => void;
  onManualBlockClick: () => void;
  onRenameDevice: (device: ConnectedDevice) => void;
  onToggleBlock: (device: ConnectedDevice, block: boolean) => void;
  onApplyDns: (primary: string, secondary: string) => void;
  onRunPing: () => void;
}

export function DevicesDnsTab({
  snapshot,
  deviceAliases,
  isBusy,
  hideSensitiveInfo,
  pingResults,
  isPinging,
  onCopiedMessage,
  onManualBlockClick,
  onRenameDevice,
  onToggleBlock,
  onApplyDns,
  onRunPing,
}: DevicesDnsTabProps) {
  const [searchQuery, setSearchQuery] = useState('');
  const [deviceFilter, setDeviceFilter] = useState<DeviceFilter>(
    DeviceFilter.ALL,
  );
  const [primaryDns, setPrimaryDns] = useState(
    snapshot?.primaryDns && snapshot.primaryDns !== '—'
      ? snapshot.primaryDns
      : '',
  );
  const [secondaryDns, setSecondaryDns] = useState(
    snapshot?.secondaryDns && snapshot.secondaryDns !== '—'
      ? snapshot.secondaryDns
      : '',
  );

  useEffect(() => {
    setPrimaryDns(
      snapshot?.primaryDns && snapshot.primaryDns !== '—'
        ? snapshot.primaryDns
        : '',
    );
  }, [snapshot?.primaryDns]);

  useEffect(() => {
    setSecondaryDns(
      snapshot?.secondaryDns && snapshot.secondaryDns !== '—'
        ? snapshot.secondaryDns
        : '',
    );
  }, [snapshot?.secondaryDns]);

  const allDevices = snapshot?.devices ?? [];
  const { onlineCount, blockedCount } = useMemo(() => {
    let online = 0;
    let blocked = 0;
    for (const dev of allDevices) {
      if (dev.isBlocked) blocked++;
      else if (dev.isOnline) online++;
    }
    return { onlineCount: online, blockedCount: blocked };
  }, [allDevices]);

  const filteredDevices = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return allDevices.filter((dev) => {
      const alias =
        deviceAliases[NetworkValidators.normalizeMac(dev.macAddress)];
      const displayName = alias ?? dev.name;
      const matchesFilter =
        deviceFilter === DeviceFilter.ALL
          ? true
          : deviceFilter === DeviceFilter.ONLINE
            ? dev.isOnline && !dev.isBlocked
            : dev.isBlocked;
      const matchesSearch =
        !q ||
        displayName.toLowerCase().includes(q) ||
        dev.name.toLowerCase().includes(q) ||
        dev.ipAddress.toLowerCase().includes(q) ||
        dev.ipMasked.toLowerCase().includes(q) ||
        dev.macMasked.toLowerCase().includes(q) ||
        dev.macAddress.toLowerCase().includes(q);
      return matchesFilter && matchesSearch;
    });
  }, [allDevices, deviceAliases, deviceFilter, searchQuery]);

  const primaryValid =
    !primaryDns.trim() || NetworkValidators.isValidIpv4(primaryDns);
  const secondaryValid =
    !secondaryDns.trim() || NetworkValidators.isValidIpv4(secondaryDns);

  const fastestDnsResult = useMemo(() => {
    const reachable = pingResults.filter(
      (r) => r.dnsPreset !== null && r.reachable && r.latencyMs !== null,
    );
    if (reachable.length === 0) return null;
    return reachable.reduce((best, cur) =>
      (cur.latencyMs ?? Infinity) < (best.latencyMs ?? Infinity) ? cur : best,
    );
  }, [pingResults]);

  return (
    <div className="space-y-3.5 pb-6">
      {/* Search & Filters Card */}
      <ElevatedSectionCard
        title={`الأجهزة المتصلة (${allDevices.length})`}
        icon={Smartphone}
        trailing={
          <button
            type="button"
            disabled={isBusy}
            onClick={onManualBlockClick}
            aria-label="حظر MAC يدويًا"
            className="w-10 h-10 rounded-full flex items-center justify-center text-[var(--primary)] hover:bg-[var(--primary-container)]/60 transition-colors cursor-pointer disabled:opacity-40"
          >
            <Plus className="w-5 h-5" />
          </button>
        }
      >
        <div className="relative flex items-center">
          <Search className="w-[18px] h-[18px] text-[var(--on-surface-variant)] absolute right-3.5 pointer-events-none" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="ابحث بالاسم أو IP أو MAC"
            className="w-full h-12 rounded-[14px] bg-transparent border border-[var(--outline-variant)] focus:border-[var(--primary)] pr-10 pl-10 text-[13.5px] text-[var(--on-surface)] placeholder:text-[var(--on-surface-variant)]/60 outline-none"
          />
          {searchQuery && (
            <button
              type="button"
              aria-label="مسح البحث"
              onClick={() => setSearchQuery('')}
              className="w-9 h-9 rounded-full flex items-center justify-center absolute left-1.5 text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
            >
              <X className="w-4 h-4" />
            </button>
          )}
        </div>

        <div className="flex flex-wrap gap-2 mt-2.5">
          {[DeviceFilter.ALL, DeviceFilter.ONLINE, DeviceFilter.BLOCKED].map(
            (filter) => {
              const count =
                filter === DeviceFilter.ALL
                  ? allDevices.length
                  : filter === DeviceFilter.ONLINE
                    ? onlineCount
                    : blockedCount;
              const selected = deviceFilter === filter;
              return (
                <button
                  key={filter}
                  type="button"
                  onClick={() => setDeviceFilter(filter)}
                  className={`px-3.5 py-1.5 rounded-[12px] text-[12.5px] font-semibold border transition-colors cursor-pointer ${
                    selected
                      ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                      : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                  }`}
                >
                  {FILTER_LABELS[filter]} ({count})
                </button>
              );
            },
          )}
        </div>
      </ElevatedSectionCard>

      {/* Device List */}
      {filteredDevices.length === 0 ? (
        <div className="rounded-[24px] bg-[var(--surface-container)] border border-[var(--card-border)] py-8 px-4 flex flex-col items-center text-center">
          <SearchX className="w-9 h-9 text-[var(--on-surface-variant)] mb-2" />
          <div className="text-[14px] font-bold text-[var(--on-surface)]">
            لا توجد أجهزة مطابقة
          </div>
          <div className="text-[12px] text-[var(--on-surface-variant)] mt-1">
            جرّب تغيير الفلتر أو مسح نص البحث.
          </div>
        </div>
      ) : (
        <div className="space-y-3">
          {filteredDevices.map((device) => {
            const alias =
              deviceAliases[NetworkValidators.normalizeMac(device.macAddress)];
            return (
              <DeviceCard
                key={device.macAddress}
                device={device}
                alias={alias}
                hideSensitiveInfo={hideSensitiveInfo}
                isBusy={isBusy}
                onRename={() => onRenameDevice(device)}
                onCopyMac={async () => {
                  await NetworkDiagnostics.copyToClipboard(device.macAddress);
                  onCopiedMessage(`تم نسخ MAC: ${device.macAddress}`);
                }}
                onToggleBlock={() => onToggleBlock(device, !device.isBlocked)}
              />
            );
          })}
        </div>
      )}

      {/* DNS Presets */}
      <ElevatedSectionCard title="إعدادات DNS السريعة" icon={Globe}>
        <p className="text-[12px] text-[var(--on-surface-variant)] mb-3">
          اختر مزود DNS جاهز بضغطة واحدة أو أدخل عناوين مخصصة:
        </p>

        <div className="grid grid-cols-2 gap-2">
          {DNS_PRESETS.map((preset) => {
            const selected = primaryDns.trim() === preset.primary;
            return (
              <button
                key={preset.id}
                type="button"
                onClick={() => {
                  setPrimaryDns(preset.primary);
                  setSecondaryDns(preset.secondary);
                }}
                className={`rounded-[18px] p-3 text-right border transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] border-[var(--primary)] border-[1.5px]'
                    : 'bg-[var(--surface-container-high)] border-[var(--card-border)] hover:opacity-90'
                }`}
              >
                <div className="flex items-center justify-between gap-1.5">
                  <span
                    className={`text-[13px] font-bold truncate ${
                      selected
                        ? 'text-[var(--on-primary-container)]'
                        : 'text-[var(--on-surface)]'
                    }`}
                  >
                    {preset.name}
                  </span>
                  {preset.badge && (
                    <StatusPill
                      text={preset.badge}
                      backgroundColor={
                        selected
                          ? 'color-mix(in srgb, var(--primary) 16%, transparent)'
                          : 'var(--surface-container)'
                      }
                      color={
                        selected
                          ? 'var(--primary)'
                          : 'var(--on-surface-variant)'
                      }
                    />
                  )}
                </div>
                <div
                  dir="ltr"
                  className="font-mono-tabular text-[11px] mt-1 text-right"
                  style={{
                    color: selected
                      ? 'var(--primary)'
                      : 'var(--on-surface-variant)',
                  }}
                >
                  {preset.primary}
                </div>
                <div
                  className={`text-[11px] mt-1 leading-[15px] line-clamp-2 ${
                    selected
                      ? 'text-[var(--on-primary-container)]/85'
                      : 'text-[var(--on-surface-variant)]'
                  }`}
                >
                  {preset.description}
                </div>
              </button>
            );
          })}
        </div>

        <div className="mt-3 space-y-2.5">
          <LtrTextField
            value={primaryDns}
            onChange={setPrimaryDns}
            label="DNS الأساسي"
            inputMode="decimal"
            isError={!primaryValid}
            supportingText={!primaryValid ? 'صيغة IPv4 غير صالحة' : null}
          />
          <LtrTextField
            value={secondaryDns}
            onChange={setSecondaryDns}
            label="DNS الاحتياطي (اختياري)"
            inputMode="decimal"
            isError={!secondaryValid}
            supportingText={!secondaryValid ? 'صيغة IPv4 غير صالحة' : null}
          />
          <button
            type="button"
            disabled={
              isBusy ||
              !primaryDns.trim() ||
              !primaryValid ||
              !secondaryValid
            }
            onClick={() => onApplyDns(primaryDns.trim(), secondaryDns.trim())}
            className="w-full h-12 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[14px] font-bold hover:opacity-92 transition-opacity disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
          >
            تطبيق إعدادات DNS
          </button>
        </div>
      </ElevatedSectionCard>

      {/* Ping Latency Diagnostics */}
      <ElevatedSectionCard title="فحص الاستجابة وأسرع DNS" icon={Activity}>
        <p className="text-[12px] text-[var(--on-surface-variant)]">
          قياس زمن الوصول للراوتر وخوادم DNS العالمية لاختيار الأسرع لألعابك
          وتصفحك.
        </p>

        {pingResults.length > 0 && (
          <div className="mt-3 space-y-2.5">
            {pingResults.map((res) => (
              <PingResultRow key={`${res.label}-${res.host}`} result={res} />
            ))}
          </div>
        )}

        {fastestDnsResult?.dnsPreset &&
          fastestDnsResult.latencyMs !== null && (
            <button
              type="button"
              disabled={isBusy || isPinging}
              onClick={() => {
                const best = fastestDnsResult.dnsPreset!;
                setPrimaryDns(best.primary);
                setSecondaryDns(best.secondary);
                onApplyDns(best.primary, best.secondary);
              }}
              className="mt-3 w-full h-12 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[13.5px] font-bold hover:opacity-92 disabled:opacity-40 cursor-pointer"
            >
              تطبيق الأسرع: {fastestDnsResult.dnsPreset.name} (
              {fastestDnsResult.latencyMs} ms)
            </button>
          )}

        <button
          type="button"
          disabled={isPinging}
          onClick={onRunPing}
          className="mt-2.5 w-full h-12 rounded-full border border-[var(--outline)] text-[13.5px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-2 hover:bg-[var(--surface-container-high)] cursor-pointer disabled:opacity-60"
        >
          {isPinging ? (
            <>
              <span className="w-4 h-4 rounded-full border-2 border-[var(--surface-container-highest)] border-t-[var(--primary)] animate-spin" />
              <span>جارٍ الفحص…</span>
            </>
          ) : (
            <>
              <Activity className="w-[18px] h-[18px]" />
              <span>بدء فحص الاستجابة</span>
            </>
          )}
        </button>
      </ElevatedSectionCard>
    </div>
  );
}

function DeviceCard({
  device,
  alias,
  hideSensitiveInfo,
  isBusy,
  onRename,
  onCopyMac,
  onToggleBlock,
}: {
  device: ConnectedDevice;
  alias?: string;
  hideSensitiveInfo: boolean;
  isBusy: boolean;
  onRename: () => void;
  onCopyMac: () => void;
  onToggleBlock: () => void;
}) {
  const displayName = alias ?? device.name;
  const lowerName = displayName.toLowerCase();
  const displayedMac = hideSensitiveInfo ? device.macMasked : device.macAddress;
  const displayedIp = hideSensitiveInfo ? device.ipMasked : device.ipAddress;

  const DeviceIcon = device.isBlocked
    ? Ban
    : /phone|pixel|galaxy|iphone|android/.test(lowerName)
      ? Smartphone
      : /laptop|macbook|pc|desktop/.test(lowerName)
        ? Laptop
        : /tv|chromecast|roku/.test(lowerName)
          ? Tv
          : /playstation|ps5|ps4|xbox/.test(lowerName)
            ? Gamepad2
            : /lan/i.test(device.connectionType)
              ? Cable
              : /wi-fi/i.test(device.connectionType)
                ? Wifi
                : Smartphone;

  const tint = device.isBlocked ? 'var(--error)' : 'var(--primary)';
  const badgeBg = device.isBlocked
    ? 'var(--error-container)'
    : 'var(--primary-container)';

  return (
    <div className="rounded-[24px] bg-[var(--surface-container)] border border-[var(--card-border)] p-3.5">
      <div className="flex items-center gap-3">
        <div
          className="w-[42px] h-[42px] rounded-[12px] flex items-center justify-center shrink-0"
          style={{ backgroundColor: badgeBg, color: tint }}
        >
          <DeviceIcon className="w-[22px] h-[22px]" />
        </div>
        <div className="flex-1 min-w-0">
          <div className="flex items-center gap-1.5">
            <span
              className="w-2 h-2 rounded-full shrink-0"
              style={{
                backgroundColor: device.isBlocked
                  ? 'var(--error)'
                  : device.isOnline
                    ? 'var(--online-dot)'
                    : 'var(--outline)',
              }}
            />
            <span className="text-[13.5px] font-bold text-[var(--on-surface)] truncate">
              {displayName}
            </span>
          </div>
          {alias && alias !== device.name && (
            <div className="text-[11px] text-[var(--on-surface-variant)] truncate">
              {device.name}
            </div>
          )}
          <div
            dir="ltr"
            className="font-mono-tabular text-[12px] text-[var(--on-surface-variant)] truncate text-right mt-0.5"
          >
            {device.connectionType} • {displayedIp}
          </div>
          <div
            dir="ltr"
            className="font-mono-tabular text-[11px] text-[var(--on-surface-variant)]/80 truncate text-right"
          >
            {displayedMac}
          </div>
        </div>
      </div>

      <div className="flex items-center justify-between mt-2">
        <div className="flex items-center">
          <button
            type="button"
            aria-label="تسمية الجهاز"
            onClick={onRename}
            className="w-11 h-11 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            <Pencil className="w-[18px] h-[18px]" />
          </button>
          <button
            type="button"
            aria-label="نسخ MAC"
            onClick={onCopyMac}
            className="w-11 h-11 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            <Copy className="w-[18px] h-[18px]" />
          </button>
        </div>
        <button
          type="button"
          disabled={isBusy}
          onClick={onToggleBlock}
          style={{
            borderColor: device.isBlocked ? 'var(--tertiary)' : 'var(--error)',
            color: device.isBlocked ? 'var(--tertiary)' : 'var(--error)',
          }}
          className="px-4 py-2 rounded-full border text-[13px] font-semibold hover:opacity-85 disabled:opacity-40 cursor-pointer"
        >
          {device.isBlocked ? 'فك الحظر' : 'حظر الجهاز'}
        </button>
      </div>
    </div>
  );
}

function PingResultRow({ result }: { result: PingTargetResult }) {
  const latency = result.latencyMs;
  const color =
    !result.reachable || latency === null
      ? 'var(--error)'
      : latency < 40
        ? 'var(--tertiary)'
        : latency < 120
          ? 'var(--warning)'
          : 'var(--error)';
  const pct =
    !result.reachable || latency === null
      ? 0
      : Math.min(100, Math.max(6, (latency / 200) * 100));

  return (
    <div className="space-y-1">
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-1.5 min-w-0">
          <span
            className="w-2 h-2 rounded-full shrink-0"
            style={{ backgroundColor: color }}
          />
          <span className="text-[13px] font-semibold text-[var(--on-surface)] truncate">
            {result.label}
          </span>
          <span
            dir="ltr"
            className="font-mono-tabular text-[11px] text-[var(--on-surface-variant)] truncate"
          >
            ({result.host})
          </span>
        </div>
        <StatusPill
          text={result.reachable && latency !== null ? `${latency} ms` : 'غير متاح'}
          backgroundColor={`color-mix(in srgb, ${color} 14%, transparent)`}
          color={color}
          monospace={result.reachable}
        />
      </div>
      <div className="w-full h-1.5 rounded-full bg-[var(--surface-container-highest)] overflow-hidden">
        <div
          className="h-full rounded-full transition-all duration-300"
          style={{ width: `${pct}%`, backgroundColor: color }}
        />
      </div>
    </div>
  );
}
