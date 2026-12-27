import React, { useMemo, useState } from 'react';
import {
  AlertTriangle,
  CheckCircle2,
  Plus,
  Shield,
  ShieldCheck,
  Trash2,
  Users,
} from 'lucide-react';
import {
  MacFilterMode,
  NetworkValidators,
  RouterSnapshot,
} from '../../data/routerModels';
import { lookupMacVendor } from '../../data/macVendorLookup';
import {
  AlertBanner,
  ElevatedSectionCard,
  LtrTextField,
  StatusPill,
} from '../RouterComponents';

interface MacFilterCardProps {
  snapshot: RouterSnapshot;
  deviceAliases: Record<string, string>;
  hideSensitiveInfo: boolean;
  isBusy: boolean;
  onRequestModeChange: (mode: MacFilterMode) => void;
  onAddMac: (mac: string, name: string) => void;
  onAddAllOnline: () => void;
  onRemoveMac: (mac: string, viewName?: string) => void;
}

const MODE_OPTIONS: Array<{
  mode: MacFilterMode;
  label: string;
  desc: string;
}> = [
  {
    mode: 'disabled',
    label: 'معطّل',
    desc: 'الكل مسموح له بالدخول بكلمة سر الواي فاي.',
  },
  {
    mode: 'blacklist',
    label: 'قائمة الحظر',
    desc: 'الأجهزة المكتوبة هنا فقط يتم حظرها.',
  },
  {
    mode: 'whitelist',
    label: 'المسموح فقط',
    desc: 'الأجهزة المكتوبة بالـ MAC هنا هي الوحيدة المسموح لها بالدخول.',
  },
];

export function MacFilterCard({
  snapshot,
  deviceAliases,
  hideSensitiveInfo,
  isBusy,
  onRequestModeChange,
  onAddMac,
  onAddAllOnline,
  onRemoveMac,
}: MacFilterCardProps) {
  const macFilter = snapshot.macFilter ?? {
    mode: 'disabled' as MacFilterMode,
    modeDetected: false,
    entries: [],
    aclViewName: null,
    policyField: null,
    controlEnabledField: false,
  };

  const [macInput, setMacInput] = useState('');
  const [nameInput, setNameInput] = useState('');

  const macValid = NetworkValidators.isValidMac(macInput);
  const existingSet = useMemo(
    () => new Set(macFilter.entries.map((e) => e.macAddress)),
    [macFilter.entries],
  );

  const onlineNotListed = useMemo(() => {
    return snapshot.devices.filter((d) => {
      const norm = NetworkValidators.normalizeMac(d.macAddress);
      return d.isOnline && !existingSet.has(norm);
    });
  }, [snapshot.devices, existingSet]);

  const maskMac = (mac: string) => {
    if (!hideSensitiveInfo) return mac;
    const parts = mac.split(':');
    return parts.length === 6
      ? `${parts[0]}:${parts[1]}:••:••:••:${parts[5]}`
      : mac;
  };

  const activeModeLabel =
    macFilter.mode === 'whitelist'
      ? 'المسموح فقط (MAC)'
      : macFilter.mode === 'blacklist'
        ? 'قائمة الحظر'
        : 'معطّل';

  const activeModeColor =
    macFilter.mode === 'whitelist'
      ? 'var(--tertiary)'
      : macFilter.mode === 'blacklist'
        ? 'var(--warning)'
        : 'var(--on-surface-variant)';

  const activeModeBg =
    macFilter.mode === 'whitelist'
      ? 'var(--tertiary-container)'
      : macFilter.mode === 'blacklist'
        ? 'var(--warning-container)'
        : 'var(--surface-container-high)';

  const handleAdd = () => {
    if (!macValid || isBusy) return;
    onAddMac(NetworkValidators.normalizeMac(macInput), nameInput.trim());
    setMacInput('');
    setNameInput('');
  };

  return (
    <ElevatedSectionCard
      title="تقييد الأجهزة بالـ MAC (Access Control)"
      icon={macFilter.mode === 'whitelist' ? ShieldCheck : Shield}
      trailing={
        <StatusPill
          text={activeModeLabel}
          backgroundColor={activeModeBg}
          color={activeModeColor}
          dotColor={macFilter.mode !== 'disabled' ? activeModeColor : undefined}
        />
      }
    >
      <p className="text-[12px] text-[var(--on-surface-variant)] leading-[19px] mb-3">
        فعّل وضع <strong>المسموح فقط (Whitelist)</strong> واكتب عنوان الـ MAC
        لأجهزتك حتى لا يستطيع أي جهاز آخر الاتصال بالواي فاي حتى لو عرف كلمة
        السر.
      </p>

      {/* Real Router Mode Switcher */}
      <div className="grid grid-cols-3 gap-1.5 mb-2.5">
        {MODE_OPTIONS.map((opt) => {
          const selected = macFilter.mode === opt.mode;
          return (
            <button
              key={opt.mode}
              type="button"
              disabled={isBusy}
              onClick={() => {
                if (selected) return;
                onRequestModeChange(opt.mode);
              }}
              className={`h-11 px-2 rounded-[14px] text-[12px] font-bold border transition-colors cursor-pointer disabled:opacity-50 ${
                selected
                  ? opt.mode === 'whitelist'
                    ? 'bg-[var(--tertiary-container)] text-[var(--on-tertiary-container)] border-[var(--tertiary)] border-[1.5px]'
                    : 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)] border-[1.5px]'
                  : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
              }`}
            >
              {opt.label}
            </button>
          );
        })}
      </div>

      <div className="text-[11.5px] text-[var(--on-surface-variant)] mb-3">
        {MODE_OPTIONS.find((m) => m.mode === macFilter.mode)?.desc}
      </div>

      {!macFilter.modeDetected && (
        <div className="mb-3">
          <AlertBanner
            icon={AlertTriangle}
            title="ملاحظة حول قراءة الوضع"
            message="لم يُرجع هذا الفيرموير حقل ACLPolicy صراحةً عند القراءة. عند تغيير الوضع سيحاول التطبيق إرساله للراوتر والتحقق من النتيجة."
            backgroundColor="var(--warning-container)"
            color="var(--on-warning-container)"
          />
        </div>
      )}

      {macFilter.mode === 'whitelist' && macFilter.entries.length === 0 && (
        <div className="mb-3">
          <AlertBanner
            icon={AlertTriangle}
            title="القائمة المسموحة فارغة!"
            message="أضف جهازك الحالي فورًا حتى لا يتم فصلك عن الواي فاي عند تحديث الاتصال."
            backgroundColor="var(--error-container)"
            color="var(--on-error-container)"
          />
        </div>
      )}

      {macFilter.mode === 'whitelist' && macFilter.entries.length > 0 && (
        <div className="mb-3 rounded-[14px] bg-[var(--tertiary-container)]/55 px-3 py-2 flex items-center gap-2 text-[12px] text-[var(--on-tertiary-container)]">
          <CheckCircle2 className="w-4 h-4 shrink-0 text-[var(--tertiary)]" />
          <span>
            وضع التقييد مفعّل: <strong>{macFilter.entries.length}</strong> جهاز
            فقط مسموح له بالدخول عبر الـ MAC.
          </span>
        </div>
      )}

      {/* Quick Pick Connected Devices */}
      {onlineNotListed.length > 0 && (
        <div className="mb-3">
          <div className="flex items-center justify-between gap-2 mb-1.5">
            <span className="text-[11.5px] text-[var(--on-surface-variant)]">
              إضافة سريعة من الأجهزة المتصلة:
            </span>
            <button
              type="button"
              disabled={isBusy}
              onClick={onAddAllOnline}
              className="text-[11.5px] font-bold text-[var(--primary)] inline-flex items-center gap-1 hover:opacity-80 cursor-pointer disabled:opacity-40"
            >
              <Users className="w-3.5 h-3.5" />
              <span>إضافة الكل ({onlineNotListed.length})</span>
            </button>
          </div>
          <div className="flex gap-1.5 overflow-x-auto pb-1">
            {onlineNotListed.slice(0, 10).map((dev) => {
              const norm = NetworkValidators.normalizeMac(dev.macAddress);
              const label = deviceAliases[norm] ?? dev.name;
              return (
                <button
                  key={dev.macAddress}
                  type="button"
                  disabled={isBusy}
                  onClick={() => {
                    setMacInput(norm);
                    setNameInput(label.slice(0, 32));
                  }}
                  className="px-3 py-1.5 rounded-[10px] text-[12px] font-medium border border-[var(--outline-variant)] text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] whitespace-nowrap shrink-0 cursor-pointer disabled:opacity-40"
                >
                  {label}
                </button>
              );
            })}
          </div>
        </div>
      )}

      {/* Manual MAC Input Form */}
      <div className="space-y-2.5">
        <LtrTextField
          value={macInput}
          onChange={setMacInput}
          label="عنوان MAC الجهاز"
          placeholder="AA:BB:CC:DD:EE:FF"
          isError={macInput.trim().length > 0 && !macValid}
          supportingText={
            macInput.trim().length > 0 && !macValid
              ? 'صيغة غير صالحة. مثال: AA:BB:CC:DD:EE:FF'
              : null
          }
        />
        <LtrTextField
          value={nameInput}
          onChange={setNameInput}
          label="اسم الجهاز (اختياري)"
          placeholder="My-Phone"
        />
        <button
          type="button"
          disabled={isBusy || !macValid}
          onClick={handleAdd}
          className="w-full h-11 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[13px] font-bold flex items-center justify-center gap-1.5 hover:opacity-92 disabled:opacity-40 cursor-pointer"
        >
          <Plus className="w-4 h-4" />
          <span>
            {macFilter.mode === 'whitelist'
              ? 'إضافة جهاز مسموح به'
              : macFilter.mode === 'blacklist'
                ? 'إضافة جهاز إلى الحظر'
                : 'إضافة MAC إلى القائمة'}
          </span>
        </button>
      </div>

      {/* Router Entries List */}
      <div className="mt-3.5 pt-3 border-t border-[var(--outline-variant)]/70">
        <div className="flex items-center justify-between text-[12px] mb-2">
          <span className="font-bold text-[var(--on-surface)]">
            {macFilter.mode === 'whitelist'
              ? `الأجهزة المسموح لها فقط (${macFilter.entries.length})`
              : macFilter.mode === 'blacklist'
                ? `الأجهزة المحظورة (${macFilter.entries.length})`
                : `العناوين المسجّلة في الراوتر (${macFilter.entries.length})`}
          </span>
          {macFilter.mode === 'whitelist' && (
            <span className="text-[11px] text-[var(--on-surface-variant)]">
              أي MAC آخر مرفوض
            </span>
          )}
        </div>

        {macFilter.entries.length === 0 ? (
          <p className="text-[12px] text-[var(--on-surface-variant)] py-1">
            لا توجد عناوين MAC مضافة في جدول الراوتر حاليًا.
          </p>
        ) : (
          <div className="space-y-2 max-h-[260px] overflow-y-auto pl-0.5">
            {macFilter.entries.map((entry) => {
              const alias = deviceAliases[entry.macAddress];
              const vendor = lookupMacVendor(entry.macAddress);
              const displayName =
                alias || entry.name || vendor.vendor || 'جهاز';
              return (
                <div
                  key={entry.macAddress}
                  className="rounded-[14px] bg-[var(--surface-container-high)] px-3 py-2 flex items-center justify-between gap-2"
                >
                  <div className="min-w-0">
                    <div className="flex items-center gap-1.5 min-w-0">
                      <span className="text-[12.5px] font-bold text-[var(--on-surface)] truncate">
                        {displayName}
                      </span>
                      {macFilter.mode === 'whitelist' && (
                        <StatusPill
                          text="مسموح"
                          backgroundColor="var(--tertiary-container)"
                          color="var(--on-tertiary-container)"
                        />
                      )}
                    </div>
                    <div
                      dir="ltr"
                      className="font-mono-tabular text-[11px] text-[var(--on-surface-variant)] text-right truncate"
                    >
                      {maskMac(entry.macAddress)}
                      {vendor.isRandomized ? ' • عنوان خاص' : ''}
                    </div>
                  </div>
                  <button
                    type="button"
                    disabled={isBusy}
                    onClick={() =>
                      onRemoveMac(entry.macAddress, entry.viewName || undefined)
                    }
                    aria-label="حذف من القائمة"
                    className="w-9 h-9 rounded-full flex items-center justify-center text-[var(--error)] hover:bg-[var(--error-container)]/60 cursor-pointer disabled:opacity-40 shrink-0"
                  >
                    <Trash2 className="w-4 h-4" />
                  </button>
                </div>
              );
            })}
          </div>
        )}
      </div>

      <p className="mt-2.5 text-[11px] text-[var(--on-surface-variant)] leading-[16px]">
        نصيحة: على هواتف Android/iPhone أوقف خيار &quot;MAC العشوائي / Private
        Wi-Fi Address&quot; لهذه الشبكة حتى لا يتغير عنوان جهازك ويُمنع من
        الدخول.
      </p>
    </ElevatedSectionCard>
  );
}
