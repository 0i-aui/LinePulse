import React, { useEffect, useState } from 'react';
import {
  Ban,
  Database,
  Pencil,
  Power,
  RefreshCw,
  ShieldAlert,
  ShieldCheck,
} from 'lucide-react';
import {
  ConnectedDevice,
  DEVICE_CATEGORY_LABELS,
  DeviceCategory,
  MacFilterMode,
  NetworkValidators,
  QuotaConfig,
  VODAFONE_PLANS_GB,
} from '../data/routerModels';
import { LtrTextField } from './RouterComponents';

interface DialogShellProps {
  icon: React.ReactNode;
  title: string;
  onDismiss: () => void;
  children: React.ReactNode;
  actions: React.ReactNode;
}

function DialogShell({
  icon,
  title,
  onDismiss,
  children,
  actions,
}: DialogShellProps) {
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (e.key === 'Escape') onDismiss();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [onDismiss]);

  return (
    <div
      className="fixed inset-0 z-50 flex items-center justify-center bg-black/55 backdrop-blur-[2px] p-4"
      onClick={onDismiss}
      role="dialog"
      aria-modal="true"
    >
      <div
        className="w-full max-w-[420px] rounded-[28px] bg-[var(--surface-container)] border border-[var(--card-border)] p-6 shadow-2xl tab-fade-in max-h-[90vh] overflow-y-auto"
        onClick={(e) => e.stopPropagation()}
      >
        <div className="flex flex-col items-center text-center mb-4">
          <div className="mb-3 text-[var(--primary)]">{icon}</div>
          <h3 className="text-[19px] font-bold text-[var(--on-surface)]">
            {title}
          </h3>
        </div>
        <div className="text-[13.5px] leading-[21px] text-[var(--on-surface-variant)] mb-6">
          {children}
        </div>
        <div className="flex items-center justify-end gap-2">{actions}</div>
      </div>
    </div>
  );
}

const ALL_CATEGORIES: DeviceCategory[] = [
  DeviceCategory.PHONE,
  DeviceCategory.LAPTOP,
  DeviceCategory.TV,
  DeviceCategory.GAMING,
  DeviceCategory.CAMERA,
  DeviceCategory.PRINTER,
  DeviceCategory.NETWORK,
  DeviceCategory.IOT,
  DeviceCategory.UNKNOWN,
];

export function RenameDeviceDialog({
  device,
  initialAlias,
  initialCategory,
  onConfirm,
  onDismiss,
}: {
  device: ConnectedDevice;
  initialAlias: string;
  initialCategory: DeviceCategory;
  onConfirm: (alias: string, category: DeviceCategory) => void;
  onDismiss: () => void;
}) {
  const [alias, setAlias] = useState(initialAlias);
  const [category, setCategory] = useState<DeviceCategory>(initialCategory);

  return (
    <DialogShell
      icon={<Pencil className="w-6 h-6" />}
      title="تسمية وتصنيف الجهاز"
      onDismiss={onDismiss}
      actions={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 rounded-full text-[13px] font-semibold text-[var(--primary)] hover:bg-[var(--primary-container)]/50 cursor-pointer"
          >
            إلغاء
          </button>
          <button
            type="button"
            onClick={() => onConfirm(alias, category)}
            className="px-5 py-2 rounded-full text-[13px] font-bold bg-[var(--primary)] text-[var(--on-primary)] hover:opacity-90 cursor-pointer"
          >
            حفظ
          </button>
        </>
      }
    >
      <p className="mb-3">
        اسم مخصص للجهاز (
        <span dir="ltr" className="font-mono-tabular">
          {device.macMasked}
        </span>
        ) يُحفظ محليًا على متصفحك:
      </p>
      <label className="block text-[12px] font-medium text-[var(--on-surface-variant)] mb-1">
        الاسم المخصص
      </label>
      <input
        type="text"
        value={alias}
        maxLength={40}
        onChange={(e) => setAlias(e.target.value.slice(0, 40))}
        className="w-full h-12 rounded-[14px] bg-transparent border border-[var(--outline-variant)] focus:border-[var(--primary)] px-3.5 text-[14px] text-[var(--on-surface)] outline-none"
        autoFocus
      />
      <p className="text-[11.5px] text-[var(--on-surface-variant)] mt-1 mb-4">
        اتركه فارغًا للاستعادة • {alias.length}/40
      </p>

      <label className="block text-[12px] font-medium text-[var(--on-surface-variant)] mb-2">
        نوع الجهاز (مثل Fing)
      </label>
      <div className="flex flex-wrap gap-1.5">
        {ALL_CATEGORIES.map((cat) => {
          const selected = category === cat;
          return (
            <button
              key={cat}
              type="button"
              onClick={() => setCategory(cat)}
              className={`px-3 py-1.5 rounded-[10px] text-[12px] font-semibold border transition-colors cursor-pointer ${
                selected
                  ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                  : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
              }`}
            >
              {DEVICE_CATEGORY_LABELS[cat]}
            </button>
          );
        })}
      </div>
    </DialogShell>
  );
}

export function BlockDeviceDialog({
  device,
  displayName,
  onConfirm,
  onDismiss,
}: {
  device: ConnectedDevice;
  displayName: string;
  onConfirm: () => void;
  onDismiss: () => void;
}) {
  return (
    <DialogShell
      icon={<Ban className="w-6 h-6 text-[var(--error)]" />}
      title="حظر الجهاز؟"
      onDismiss={onDismiss}
      actions={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 rounded-full text-[13px] font-semibold text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            إلغاء
          </button>
          <button
            type="button"
            onClick={onConfirm}
            className="px-5 py-2 rounded-full text-[13px] font-bold bg-[var(--error)] text-[var(--on-error)] hover:opacity-90 cursor-pointer"
          >
            حظر
          </button>
        </>
      }
    >
      سيتم منع الجهاز &quot;{displayName}&quot; (
      <span dir="ltr" className="font-mono-tabular">
        {device.macMasked}
      </span>
      ) من الاتصال بالواي فاي حتى تفك حظره.
    </DialogShell>
  );
}

export function ManualBlockMacDialog({
  onConfirm,
  onDismiss,
}: {
  onConfirm: (mac: string) => void;
  onDismiss: () => void;
}) {
  const [macInput, setMacInput] = useState('');
  const macValid = NetworkValidators.isValidMac(macInput);

  return (
    <DialogShell
      icon={<Ban className="w-6 h-6 text-[var(--error)]" />}
      title="حظر جهاز يدويًا (MAC)"
      onDismiss={onDismiss}
      actions={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 rounded-full text-[13px] font-semibold text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            إلغاء
          </button>
          <button
            type="button"
            disabled={!macValid}
            onClick={() => onConfirm(macInput.trim())}
            className="px-5 py-2 rounded-full text-[13px] font-bold bg-[var(--error)] text-[var(--on-error)] hover:opacity-90 disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
          >
            حظر
          </button>
        </>
      }
    >
      <p className="mb-3">أدخل عنوان MAC الخاص بالجهاز المراد حظره:</p>
      <LtrTextField
        value={macInput}
        onChange={setMacInput}
        label="AA:BB:CC:DD:EE:FF"
        placeholder="AA:BB:CC:DD:EE:FF"
        isError={macInput.trim().length > 0 && !macValid}
        supportingText={
          macInput.trim().length > 0 && !macValid
            ? 'صيغة غير صالحة. مثال: AA:BB:CC:DD:EE:FF'
            : null
        }
      />
    </DialogShell>
  );
}

export function ReconnectWanDialog({
  onConfirm,
  onDismiss,
}: {
  onConfirm: () => void;
  onDismiss: () => void;
}) {
  return (
    <DialogShell
      icon={<RefreshCw className="w-6 h-6 text-[var(--secondary)]" />}
      title="إعادة ربط الإنترنت (تغيير IP)؟"
      onDismiss={onDismiss}
      actions={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 rounded-full text-[13px] font-semibold text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            إلغاء
          </button>
          <button
            type="button"
            onClick={onConfirm}
            className="px-5 py-2 rounded-full text-[13px] font-bold bg-[var(--primary)] text-[var(--on-primary)] hover:opacity-90 cursor-pointer"
          >
            إعادة الربط
          </button>
        </>
      }
    >
      سيتم فصل جلسة الإنترنت (PPPoE) وإعادة الاتصال خلال ~10 ثوانٍ للحصول على IP
      جديد دون إعادة تشغيل الراوتر بالكامل.
    </DialogShell>
  );
}

export function RebootRouterDialog({
  onConfirm,
  onDismiss,
}: {
  onConfirm: () => void;
  onDismiss: () => void;
}) {
  return (
    <DialogShell
      icon={<Power className="w-6 h-6 text-[var(--error)]" />}
      title="إعادة تشغيل الراوتر؟"
      onDismiss={onDismiss}
      actions={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 rounded-full text-[13px] font-semibold text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            إلغاء
          </button>
          <button
            type="button"
            onClick={onConfirm}
            className="px-5 py-2 rounded-full text-[13px] font-bold bg-[var(--error)] text-[var(--on-error)] hover:opacity-90 cursor-pointer"
          >
            إعادة التشغيل
          </button>
        </>
      }
    >
      سيتم فصل الإنترنت والواي فاي لمدة دقيقة إلى دقيقتين حتى يعيد الراوتر
      التشغيل.
    </DialogShell>
  );
}

export function QuotaEditorDialog({
  initialQuota,
  onConfirm,
  onDismiss,
}: {
  initialQuota: QuotaConfig;
  onConfirm: (quota: QuotaConfig) => void;
  onDismiss: () => void;
}) {
  const [totalGb, setTotalGb] = useState(initialQuota.totalGb);
  const [remainingText, setRemainingText] = useState(
    initialQuota.remainingGb.toFixed(1),
  );
  const [daysText, setDaysText] = useState(
    String(initialQuota.daysLeftInCycle),
  );
  const [cycleStartDate, setCycleStartDate] = useState(
    initialQuota.cycleStartDate ?? '',
  );

  const remNum = Number(remainingText);
  const remainingValid =
    remainingText.trim() !== '' &&
    Number.isFinite(remNum) &&
    remNum >= 0 &&
    remNum <= totalGb;

  const daysNum = Number(daysText);
  const daysValid =
    daysText.trim() !== '' &&
    Number.isInteger(daysNum) &&
    daysNum >= 0 &&
    daysNum <= 31;

  return (
    <DialogShell
      icon={<Database className="w-6 h-6" />}
      title="تحديث حاسبة الباقة"
      onDismiss={onDismiss}
      actions={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 rounded-full text-[13px] font-semibold text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            إلغاء
          </button>
          <button
            type="button"
            disabled={!remainingValid || !daysValid}
            onClick={() =>
              onConfirm({
                totalGb,
                remainingGb: remNum,
                daysLeftInCycle: daysNum,
                cycleStartDate,
              })
            }
            className="px-5 py-2 rounded-full text-[13px] font-bold bg-[var(--primary)] text-[var(--on-primary)] hover:opacity-90 disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
          >
            حفظ
          </button>
        </>
      }
    >
      <p className="text-[12px] text-[var(--on-surface-variant)] mb-2">
        اختر حجم الباقة الشهرية (GB):
      </p>
      <div className="flex flex-wrap gap-1.5 mb-4">
        {VODAFONE_PLANS_GB.map((plan) => {
          const selected = totalGb === plan;
          return (
            <button
              key={plan}
              type="button"
              onClick={() => {
                setTotalGb(plan);
                const cur = Number(remainingText);
                if (Number.isFinite(cur) && cur > plan) {
                  setRemainingText(String(plan));
                }
              }}
              className={`px-3 py-1.5 rounded-[10px] text-[12px] font-mono-tabular font-semibold border transition-colors cursor-pointer ${
                selected
                  ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                  : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
              }`}
            >
              {plan}GB
            </button>
          );
        })}
      </div>
      <div className="space-y-3">
        <LtrTextField
          value={remainingText}
          onChange={setRemainingText}
          label="المتبقي (GB)"
          inputMode="decimal"
          isError={!remainingValid}
          supportingText={
            !remainingValid ? `أدخل رقمًا بين 0 و ${totalGb}` : null
          }
        />
        <LtrTextField
          value={daysText}
          onChange={setDaysText}
          label="الأيام المتبقية للتجديد"
          inputMode="numeric"
          isError={!daysValid}
          supportingText={!daysValid ? 'أدخل رقمًا بين 0 و 31' : null}
        />
        <div>
          <label className="block text-[12px] font-medium text-[var(--on-surface-variant)] mb-1">
            تاريخ بداية الدورة (اختياري — مثل Router Chef)
          </label>
          <input
            type="date"
            value={cycleStartDate}
            onChange={(e) => setCycleStartDate(e.target.value)}
            className="w-full h-12 rounded-[14px] bg-transparent border border-[var(--outline-variant)] focus:border-[var(--primary)] px-3.5 text-[13.5px] font-mono-tabular text-[var(--on-surface)] outline-none"
          />
        </div>
      </div>
    </DialogShell>
  );
}

export function MacFilterModeConfirmDialog({
  targetMode,
  allowedCount,
  onConfirm,
  onDismiss,
}: {
  targetMode: MacFilterMode;
  allowedCount: number;
  onConfirm: () => void;
  onDismiss: () => void;
}) {
  const isWhitelist = targetMode === 'whitelist';
  const emptyWhitelist = isWhitelist && allowedCount === 0;

  return (
    <DialogShell
      icon={
        isWhitelist ? (
          <ShieldAlert className="w-7 h-7 text-[var(--warning)]" />
        ) : (
          <ShieldCheck className="w-7 h-7 text-[var(--primary)]" />
        )
      }
      title={
        isWhitelist
          ? 'تفعيل وضع المسموح فقط (Whitelist)؟'
          : targetMode === 'blacklist'
            ? 'التحويل إلى وضع قائمة الحظر؟'
            : 'تعطيل تصفية الـ MAC؟'
      }
      onDismiss={onDismiss}
      actions={
        <>
          <button
            type="button"
            onClick={onDismiss}
            className="px-4 py-2 rounded-full text-[13px] font-semibold text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
          >
            إلغاء
          </button>
          <button
            type="button"
            disabled={emptyWhitelist}
            onClick={onConfirm}
            className="px-5 py-2 rounded-full text-[13px] font-bold bg-[var(--primary)] text-[var(--on-primary)] hover:opacity-90 disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
          >
            تأكيد التفعيل
          </button>
        </>
      }
    >
      {isWhitelist ? (
        emptyWhitelist ? (
          <p className="text-[var(--error)] font-semibold">
            لا يمكن تفعيل وضع المسموح فقط والقائمة فارغة! أضف عنوان MAC جهازك
            الحالي (أو كل الأجهزة المتصلة) أولًا حتى لا ينقطع اتصالك بالراوتر.
          </p>
        ) : (
          <p>
            سيسمح الراوتر فقط لـ <strong>{allowedCount}</strong> عنوان MAC مضاف
            بالقائمة، وسيتم فصل أي جهاز آخر فورًا حتى لو كان يعرف كلمة سر الواي
            فاي. تأكد من وجود جهازك الحالي ضمن القائمة.
          </p>
        )
      ) : targetMode === 'blacklist' ? (
        <p>
          سيسمح الراوتر بجميع الأجهزة ويحظر فقط العناوين المسجلة في قائمة MAC
          Filter بالراوتر ({allowedCount} عنوان).
        </p>
      ) : (
        <p>سيتم إيقاف تصفية الـ MAC والسماح لأي جهاز يملك كلمة سر الواي فاي.</p>
      )}
    </DialogShell>
  );
}
