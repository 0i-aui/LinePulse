import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  Ban,
  Cable,
  Camera,
  Clock,
  Copy,
  Cpu,
  Gamepad2,
  Laptop,
  Pencil,
  Plus,
  Printer,
  Router,
  Search,
  SearchX,
  ShieldAlert,
  ShieldCheck,
  Smartphone,
  Trash2,
  Tv,
  Wifi,
  X,
} from 'lucide-react';
import {
  ConnectedDevice,
  DEVICE_CATEGORY_LABELS,
  DeviceCategory,
  MacFilterMode,
  NetworkEvent,
  NetworkValidators,
  RouterSnapshot,
} from '../../data/routerModels';
import {
  inferDeviceCategory,
  lookupMacVendor,
} from '../../data/macVendorLookup';
import { NetworkDiagnostics } from '../../data/networkDiagnostics';
import {
  AlertBanner,
  ElevatedSectionCard,
  formatTimeShort,
  StatusPill,
} from '../RouterComponents';
import { MacFilterCard } from './MacFilterCard';

enum DeviceFilter {
  ALL = 'ALL',
  ONLINE = 'ONLINE',
  UNTRUSTED = 'UNTRUSTED',
  BLOCKED = 'BLOCKED',
}

const FILTER_LABELS: Record<DeviceFilter, string> = {
  [DeviceFilter.ALL]: 'الكل',
  [DeviceFilter.ONLINE]: 'متصل',
  [DeviceFilter.UNTRUSTED]: 'جديد / غير موثوق',
  [DeviceFilter.BLOCKED]: 'محظور',
};

function CategoryIcon({
  category,
  isBlocked,
  connectionType,
}: {
  category: DeviceCategory;
  isBlocked: boolean;
  connectionType: string;
}) {
  if (isBlocked) return <Ban className="w-[22px] h-[22px]" />;
  switch (category) {
    case DeviceCategory.PHONE:
      return <Smartphone className="w-[22px] h-[22px]" />;
    case DeviceCategory.LAPTOP:
      return <Laptop className="w-[22px] h-[22px]" />;
    case DeviceCategory.TV:
      return <Tv className="w-[22px] h-[22px]" />;
    case DeviceCategory.GAMING:
      return <Gamepad2 className="w-[22px] h-[22px]" />;
    case DeviceCategory.CAMERA:
      return <Camera className="w-[22px] h-[22px]" />;
    case DeviceCategory.PRINTER:
      return <Printer className="w-[22px] h-[22px]" />;
    case DeviceCategory.NETWORK:
      return <Router className="w-[22px] h-[22px]" />;
    case DeviceCategory.IOT:
      return <Cpu className="w-[22px] h-[22px]" />;
    default:
      if (/lan/i.test(connectionType)) return <Cable className="w-[22px] h-[22px]" />;
      if (/wi-fi/i.test(connectionType)) return <Wifi className="w-[22px] h-[22px]" />;
      return <Smartphone className="w-[22px] h-[22px]" />;
  }
}

function eventAccentColor(kind: NetworkEvent['kind']): string {
  switch (kind) {
    case 'device_joined':
      return 'var(--tertiary)';
    case 'device_left':
      return 'var(--on-surface-variant)';
    case 'ip_changed':
    case 'wan_reconnected':
      return 'var(--secondary)';
    case 'device_blocked':
    case 'router_rebooted':
      return 'var(--error)';
    case 'device_unblocked':
      return 'var(--tertiary)';
    default:
      return 'var(--primary)';
  }
}

interface DevicesDnsTabProps {
  snapshot: RouterSnapshot | null;
  deviceAliases: Record<string, string>;
  deviceCategories: Record<string, DeviceCategory>;
  trustedMacs: string[];
  newDeviceMacs: string[];
  events: NetworkEvent[];
  isBusy: boolean;
  hideSensitiveInfo: boolean;
  onCopiedMessage: (msg: string) => void;
  onManualBlockClick: () => void;
  onRenameDevice: (device: ConnectedDevice) => void;
  onToggleTrust: (device: ConnectedDevice) => void;
  onToggleBlock: (device: ConnectedDevice, block: boolean) => void;
  onRequestMacFilterMode: (mode: MacFilterMode) => void;
  onAddMacFilterEntry: (mac: string, name: string) => void;
  onAddAllOnlineToMacFilter: () => void;
  onRemoveMacFilterEntry: (mac: string, viewName?: string) => void;
  onClearEvents: () => void;
  onOpenSettings: () => void;
}

export function DevicesDnsTab({
  snapshot,
  deviceAliases,
  deviceCategories,
  trustedMacs,
  newDeviceMacs,
  events,
  isBusy,
  hideSensitiveInfo,
  onCopiedMessage,
  onManualBlockClick,
  onRenameDevice,
  onToggleTrust,
  onToggleBlock,
  onRequestMacFilterMode,
  onAddMacFilterEntry,
  onAddAllOnlineToMacFilter,
  onRemoveMacFilterEntry,
  onClearEvents,
  onOpenSettings,
}: DevicesDnsTabProps) {
  const [searchQuery, setSearchQuery] = useState('');
  const [deviceFilter, setDeviceFilter] = useState<DeviceFilter>(
    DeviceFilter.ALL,
  );

  const trustedSet = useMemo(
    () => new Set(trustedMacs.map((m) => NetworkValidators.normalizeMac(m))),
    [trustedMacs],
  );
  const newSet = useMemo(
    () => new Set(newDeviceMacs.map((m) => NetworkValidators.normalizeMac(m))),
    [newDeviceMacs],
  );

  const macFilterMode = snapshot?.macFilter?.mode ?? 'disabled';
  const allowedMacMap = useMemo(() => {
    const map = new Map<string, string>();
    for (const entry of snapshot?.macFilter?.entries ?? []) {
      map.set(entry.macAddress, entry.viewName);
    }
    return map;
  }, [snapshot?.macFilter?.entries]);

  const allDevices = snapshot?.devices ?? [];
  const { onlineCount, untrustedCount, blockedCount, alertDevicesCount } =
    useMemo(() => {
      let online = 0;
      let untrusted = 0;
      let blocked = 0;
      let alerts = 0;
      for (const dev of allDevices) {
        const norm = NetworkValidators.normalizeMac(dev.macAddress);
        const isTrusted = trustedSet.has(norm);
        const isNew = newSet.has(norm);
        if (dev.isBlocked) {
          blocked++;
        } else {
          if (dev.isOnline) online++;
          if (!isTrusted) untrusted++;
          if (!isTrusted && isNew && dev.isOnline) alerts++;
        }
      }
      return {
        onlineCount: online,
        untrustedCount: untrusted,
        blockedCount: blocked,
        alertDevicesCount: alerts,
      };
    }, [allDevices, trustedSet, newSet]);

  const filteredDevices = useMemo(() => {
    const q = searchQuery.trim().toLowerCase();
    return allDevices.filter((dev) => {
      const norm = NetworkValidators.normalizeMac(dev.macAddress);
      const alias = deviceAliases[norm];
      const vendorInfo = lookupMacVendor(dev.macAddress);
      const isTrusted = trustedSet.has(norm);
      const displayName = alias ?? dev.name;

      const matchesFilter =
        deviceFilter === DeviceFilter.ALL
          ? true
          : deviceFilter === DeviceFilter.ONLINE
            ? dev.isOnline && !dev.isBlocked
            : deviceFilter === DeviceFilter.UNTRUSTED
              ? !isTrusted && !dev.isBlocked
              : dev.isBlocked;

      const matchesSearch =
        !q ||
        displayName.toLowerCase().includes(q) ||
        dev.name.toLowerCase().includes(q) ||
        vendorInfo.vendor.toLowerCase().includes(q) ||
        dev.ipAddress.toLowerCase().includes(q) ||
        dev.ipMasked.toLowerCase().includes(q) ||
        dev.macMasked.toLowerCase().includes(q) ||
        dev.macAddress.toLowerCase().includes(q);

      return matchesFilter && matchesSearch;
    });
  }, [allDevices, deviceAliases, deviceFilter, searchQuery, trustedSet]);

  if (!snapshot) {
    return (
      <div className="space-y-3.5 pb-6">
        <div className="rounded-[24px] bg-[var(--surface-container)] border border-[var(--card-border)] p-6 flex flex-col items-center text-center">
          <div className="w-12 h-12 rounded-[16px] bg-[var(--primary-container)] text-[var(--primary)] flex items-center justify-center mb-3">
            <Smartphone className="w-6 h-6" />
          </div>
          <h2 className="text-[16px] font-bold text-[var(--on-surface)]">
            اتصل بالراوتر لعرض الأجهزة
          </h2>
          <p className="text-[13px] text-[var(--on-surface-variant)] mt-1.5 max-w-[340px] leading-[20px]">
            يعرض هذا القسم الأجهزة الحقيقية المتصلة براوترك مع الشركة المصنّعة
            وكشف الأجهزة الجديدة وتنبيهات الدخلاء.
          </p>
          <button
            type="button"
            onClick={onOpenSettings}
            className="mt-4 px-6 h-11 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[13.5px] font-bold hover:opacity-92 cursor-pointer"
          >
            إعدادات الاتصال
          </button>
        </div>

        <EventTimelineCard events={events} onClearEvents={onClearEvents} />
      </div>
    );
  }

  return (
    <div className="space-y-3.5 pb-6">
      {/* Intruder / New Device Alert Banner */}
      {alertDevicesCount > 0 && (
        <AlertBanner
          icon={ShieldAlert}
          title={`تنبيه: ${alertDevicesCount} جهاز جديد غير موثوق`}
          message="انضم جهاز غير مضاف لقائمة الموثوقين على شبكتك. راجع القائمة لتمييزه كموثوق أو حظره فورًا."
          backgroundColor="var(--warning-container)"
          color="var(--on-warning-container)"
          action={
            <button
              type="button"
              onClick={() => setDeviceFilter(DeviceFilter.UNTRUSTED)}
              className="px-3 py-1.5 rounded-full text-[12.5px] font-bold hover:bg-black/5 cursor-pointer whitespace-nowrap"
            >
              عرض
            </button>
          }
        />
      )}

      {/* Router MAC Access Control (Whitelist / Blacklist / Disabled) */}
      <MacFilterCard
        snapshot={snapshot}
        deviceAliases={deviceAliases}
        hideSensitiveInfo={hideSensitiveInfo}
        isBusy={isBusy}
        onRequestModeChange={onRequestMacFilterMode}
        onAddMac={onAddMacFilterEntry}
        onAddAllOnline={onAddAllOnlineToMacFilter}
        onRemoveMac={onRemoveMacFilterEntry}
      />

      {/* Search & Filters Card */}
      <ElevatedSectionCard
        title={`الأجهزة المتصلة (${allDevices.length})`}
        icon={Smartphone}
        trailing={
          macFilterMode !== 'whitelist' ? (
            <button
              type="button"
              disabled={isBusy}
              onClick={onManualBlockClick}
              aria-label="حظر MAC يدويًا"
              className="w-10 h-10 rounded-full flex items-center justify-center text-[var(--primary)] hover:bg-[var(--primary-container)]/60 transition-colors cursor-pointer disabled:opacity-40"
            >
              <Plus className="w-5 h-5" />
            </button>
          ) : undefined
        }
      >
        <div className="relative flex items-center">
          <Search className="w-[18px] h-[18px] text-[var(--on-surface-variant)] absolute right-3.5 pointer-events-none" />
          <input
            type="text"
            value={searchQuery}
            onChange={(e) => setSearchQuery(e.target.value)}
            placeholder="ابحث بالاسم أو الشركة أو IP أو MAC"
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
          {[
            DeviceFilter.ALL,
            DeviceFilter.ONLINE,
            DeviceFilter.UNTRUSTED,
            DeviceFilter.BLOCKED,
          ].map((filter) => {
            const count =
              filter === DeviceFilter.ALL
                ? allDevices.length
                : filter === DeviceFilter.ONLINE
                  ? onlineCount
                  : filter === DeviceFilter.UNTRUSTED
                    ? untrustedCount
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
          })}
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
            const norm = NetworkValidators.normalizeMac(device.macAddress);
            const alias = deviceAliases[norm];
            const vendorInfo = lookupMacVendor(device.macAddress);
            const category =
              deviceCategories[norm] ??
              inferDeviceCategory(
                alias ?? device.name,
                device.connectionType,
                device.macAddress,
              );
            const isTrusted = trustedSet.has(norm);
            const isNew = !isTrusted && newSet.has(norm) && !device.isBlocked;
            const isWhitelisted =
              macFilterMode === 'whitelist' && allowedMacMap.has(norm);
            const whitelistViewName = allowedMacMap.get(norm);

            return (
              <DeviceCard
                key={device.macAddress}
                device={device}
                alias={alias}
                vendor={vendorInfo.vendor}
                isRandomizedMac={vendorInfo.isRandomized}
                category={category}
                isTrusted={isTrusted}
                isNew={isNew}
                macFilterMode={macFilterMode}
                isWhitelisted={isWhitelisted}
                hideSensitiveInfo={hideSensitiveInfo}
                isBusy={isBusy}
                onRename={() => onRenameDevice(device)}
                onToggleTrust={() => onToggleTrust(device)}
                onCopyMac={async () => {
                  await NetworkDiagnostics.copyToClipboard(device.macAddress);
                  onCopiedMessage(`تم نسخ MAC: ${device.macAddress}`);
                }}
                onToggleBlock={() => {
                  if (macFilterMode === 'whitelist') {
                    if (isWhitelisted) {
                      onRemoveMacFilterEntry(norm, whitelistViewName || undefined);
                    } else {
                      onAddMacFilterEntry(norm, alias ?? device.name);
                    }
                  } else {
                    onToggleBlock(device, !device.isBlocked);
                  }
                }}
              />
            );
          })}
        </div>
      )}

      {/* Event Timeline */}
      <EventTimelineCard events={events} onClearEvents={onClearEvents} />
    </div>
  );
}

function DeviceCard({
  device,
  alias,
  vendor,
  isRandomizedMac,
  category,
  isTrusted,
  isNew,
  macFilterMode,
  isWhitelisted,
  hideSensitiveInfo,
  isBusy,
  onRename,
  onToggleTrust,
  onCopyMac,
  onToggleBlock,
}: {
  device: ConnectedDevice;
  alias?: string;
  vendor: string;
  isRandomizedMac: boolean;
  category: DeviceCategory;
  isTrusted: boolean;
  isNew: boolean;
  macFilterMode: MacFilterMode;
  isWhitelisted: boolean;
  hideSensitiveInfo: boolean;
  isBusy: boolean;
  onRename: () => void;
  onToggleTrust: () => void;
  onCopyMac: () => void;
  onToggleBlock: () => void;
}) {
  const displayName = alias ?? device.name;
  const displayedMac = hideSensitiveInfo ? device.macMasked : device.macAddress;
  const displayedIp = hideSensitiveInfo ? device.ipMasked : device.ipAddress;

  const tint = device.isBlocked
    ? 'var(--error)'
    : isNew
      ? 'var(--warning)'
      : 'var(--primary)';
  const badgeBg = device.isBlocked
    ? 'var(--error-container)'
    : isNew
      ? 'var(--warning-container)'
      : 'var(--primary-container)';

  return (
    <div className="rounded-[24px] bg-[var(--surface-container)] border border-[var(--card-border)] p-3.5">
      <div className="flex items-start gap-3">
        <div
          className="w-[44px] h-[44px] rounded-[13px] flex items-center justify-center shrink-0 mt-0.5"
          style={{ backgroundColor: badgeBg, color: tint }}
        >
          <CategoryIcon
            category={category}
            isBlocked={device.isBlocked}
            connectionType={device.connectionType}
          />
        </div>
        <div className="flex-1 min-w-0">
          <div className="flex items-center justify-between gap-2">
            <div className="flex items-center gap-1.5 min-w-0">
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

            {device.isBlocked ? (
              <StatusPill
                text="محظور"
                backgroundColor="var(--error-container)"
                color="var(--on-error-container)"
              />
            ) : macFilterMode === 'whitelist' && isWhitelisted ? (
              <StatusPill
                text="مسموح بالـ MAC"
                backgroundColor="var(--tertiary-container)"
                color="var(--on-tertiary-container)"
              />
            ) : macFilterMode === 'whitelist' && !isWhitelisted ? (
              <StatusPill
                text="غير مضاف"
                backgroundColor="var(--warning-container)"
                color="var(--on-warning-container)"
              />
            ) : isTrusted ? (
              <StatusPill
                text="موثوق"
                backgroundColor="var(--tertiary-container)"
                color="var(--on-tertiary-container)"
              />
            ) : isNew ? (
              <StatusPill
                text="جهاز جديد"
                backgroundColor="var(--warning-container)"
                color="var(--on-warning-container)"
              />
            ) : null}
          </div>

          {alias && alias !== device.name && (
            <div className="text-[11px] text-[var(--on-surface-variant)] truncate mt-0.5">
              {device.name}
            </div>
          )}

          <div className="flex flex-wrap items-center gap-x-2 gap-y-0.5 text-[11.5px] text-[var(--on-surface-variant)] mt-1">
            <span>{DEVICE_CATEGORY_LABELS[category]}</span>
            <span>•</span>
            <span className="truncate">{vendor}</span>
            {isRandomizedMac && (
              <span className="text-[10.5px] font-semibold text-[var(--warning)] inline-flex items-center gap-0.5">
                <AlertTriangle className="w-3 h-3" />
                عنوان خاص
              </span>
            )}
          </div>

          <div
            dir="ltr"
            className="font-mono-tabular text-[12px] text-[var(--on-surface-variant)] truncate text-right mt-1"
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

      <div className="flex items-center justify-between mt-2.5 pt-2 border-t border-[var(--outline-variant)]/60">
        <div className="flex items-center gap-0.5">
          <button
            type="button"
            aria-label={isTrusted ? 'إزالة من الموثوقين' : 'تمييز كموثوق'}
            title={isTrusted ? 'إزالة من الموثوقين' : 'تمييز كموثوق'}
            onClick={onToggleTrust}
            className={`w-10 h-10 rounded-full flex items-center justify-center transition-colors cursor-pointer ${
              isTrusted
                ? 'text-[var(--tertiary)] bg-[var(--tertiary-container)]/60 hover:opacity-85'
                : 'text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)]'
            }`}
          >
            <ShieldCheck className="w-[18px] h-[18px]" />
          </button>
          <button
            type="button"
            aria-label="تسمية وتصنيف الجهاز"
            title="تسمية وتصنيف الجهاز"
            onClick={onRename}
            className="w-10 h-10 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            <Pencil className="w-[17px] h-[17px]" />
          </button>
          <button
            type="button"
            aria-label="نسخ MAC"
            title="نسخ MAC"
            onClick={onCopyMac}
            className="w-10 h-10 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            <Copy className="w-[17px] h-[17px]" />
          </button>
        </div>
        <button
          type="button"
          disabled={isBusy}
          onClick={onToggleBlock}
          style={{
            borderColor:
              macFilterMode === 'whitelist'
                ? isWhitelisted
                  ? 'var(--warning)'
                  : 'var(--tertiary)'
                : device.isBlocked
                  ? 'var(--tertiary)'
                  : 'var(--error)',
            color:
              macFilterMode === 'whitelist'
                ? isWhitelisted
                  ? 'var(--warning)'
                  : 'var(--tertiary)'
                : device.isBlocked
                  ? 'var(--tertiary)'
                  : 'var(--error)',
          }}
          className="px-4 py-1.5 rounded-full border text-[12.5px] font-semibold hover:opacity-85 disabled:opacity-40 cursor-pointer"
        >
          {macFilterMode === 'whitelist'
            ? isWhitelisted
              ? 'إزالة السماح'
              : 'إضافة للمسموح'
            : device.isBlocked
              ? 'فك الحظر'
              : 'حظر الجهاز'}
        </button>
      </div>
    </div>
  );
}

function EventTimelineCard({
  events,
  onClearEvents,
}: {
  events: NetworkEvent[];
  onClearEvents: () => void;
}) {
  return (
    <ElevatedSectionCard
      title={`سجل أحداث الشبكة (${events.length})`}
      icon={Clock}
      trailing={
        events.length > 0 ? (
          <button
            type="button"
            onClick={onClearEvents}
            className="px-2.5 py-1 rounded-full text-[12px] font-semibold text-[var(--error)] hover:bg-[var(--error-container)]/50 inline-flex items-center gap-1 cursor-pointer"
          >
            <Trash2 className="w-3.5 h-3.5" />
            <span>مسح السجل</span>
          </button>
        ) : undefined
      }
    >
      {events.length === 0 ? (
        <p className="text-[12.5px] text-[var(--on-surface-variant)] py-2">
          لا توجد أحداث مسجلة بعد. سيتم تسجيل دخول أو خروج الأجهزة، تغيير IP،
          وتحديثات الواي فاي وDNS تلقائيًا هنا.
        </p>
      ) : (
        <div className="space-y-2.5 max-h-[360px] overflow-y-auto pl-1">
          {events.map((ev) => {
            const dotColor = eventAccentColor(ev.kind);
            return (
              <div
                key={ev.id}
                className="flex items-start gap-2.5 pb-2.5 border-b border-[var(--outline-variant)]/50 last:border-b-0 last:pb-0"
              >
                <span
                  className="w-2.5 h-2.5 rounded-full mt-1.5 shrink-0"
                  style={{ backgroundColor: dotColor }}
                />
                <div className="flex-1 min-w-0">
                  <div className="flex items-center justify-between gap-2">
                    <span className="text-[13px] font-bold text-[var(--on-surface)] truncate">
                      {ev.title}
                    </span>
                    <span
                      dir="ltr"
                      className="font-mono-tabular text-[11px] text-[var(--on-surface-variant)] shrink-0"
                    >
                      {formatTimeShort(ev.timestampMs)}
                    </span>
                  </div>
                  <div className="text-[12px] text-[var(--on-surface-variant)] mt-0.5 leading-[17px]">
                    {ev.detail}
                  </div>
                </div>
              </div>
            );
          })}
        </div>
      )}
    </ElevatedSectionCard>
  );
}
