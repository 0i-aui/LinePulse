import React, { useEffect, useState } from 'react';
import {
  Clock,
  Eye,
  EyeOff,
  Network,
  Plus,
  Save,
  Trash2,
  Users,
} from 'lucide-react';
import {
  ConnectedDevice,
  GuestWifiUpdate,
  NetworkValidators,
  RouterSnapshot,
  WifiScheduleConfig,
} from '../../data/routerModels';
import {
  ElevatedSectionCard,
  LtrTextField,
  StatusPill,
  SwitchToggle,
} from '../RouterComponents';

const DAY_LABELS: Array<{ day: number; label: string }> = [
  { day: 6, label: 'سبت' },
  { day: 0, label: 'أحد' },
  { day: 1, label: 'إثن' },
  { day: 2, label: 'ثلا' },
  { day: 3, label: 'أرب' },
  { day: 4, label: 'خم' },
  { day: 5, label: 'جمع' },
];

export function GuestWifiCard({
  snapshot,
  isBusy,
  onSaveGuestWifi,
}: {
  snapshot: RouterSnapshot;
  isBusy: boolean;
  onSaveGuestWifi: (update: GuestWifiUpdate) => void;
}) {
  const guest = snapshot.wifi.guest ?? null;
  const [ssid, setSsid] = useState(guest?.ssid ?? 'Guest-WiFi');
  const [password, setPassword] = useState('');
  const [showPass, setShowPass] = useState(false);
  const [enabled, setEnabled] = useState(guest?.enabled ?? false);
  const [hidden, setHidden] = useState(guest?.hidden ?? false);
  const [maxDevices, setMaxDevices] = useState(guest?.maxDevices ?? 8);

  useEffect(() => {
    if (!guest) return;
    setSsid(guest.ssid);
    setEnabled(guest.enabled);
    setHidden(guest.hidden);
    setMaxDevices(guest.maxDevices);
  }, [guest?.ssid, guest?.enabled, guest?.hidden, guest?.maxDevices]);

  if (!guest) {
    return (
      <ElevatedSectionCard title="شبكة الضيوف (Guest Wi-Fi)" icon={Users}>
        <p className="text-[12.5px] text-[var(--on-surface-variant)] leading-[19px]">
          لم يكشف فيرموير هذا الراوتر عن واجهة شبكة ضيوف ثانوية (WLAN2/Guest)
          عبر الواجهة البرمجية. يمكنك تفعيلها يدويًا من صفحة إعدادات الراوتر
          المتقدمة عند الحاجة.
        </p>
      </ElevatedSectionCard>
    );
  }

  const ssidValid = NetworkValidators.isValidSsid(ssid);
  const passValid =
    password.length === 0 || NetworkValidators.isValidWifiPassword(password);

  return (
    <ElevatedSectionCard
      title="شبكة الضيوف (Guest Wi-Fi)"
      icon={Users}
      trailing={
        <SwitchToggle
          checked={enabled}
          onChange={setEnabled}
          ariaLabel="تفعيل شبكة الضيوف"
        />
      }
    >
      <p className="text-[12px] text-[var(--on-surface-variant)] mb-3">
        شبكة منفصلة للزوار لحماية خصوصية أجهزتك الرئيسية والتحكم بعدد الضيوف.
      </p>

      <div className="space-y-3">
        <LtrTextField
          value={ssid}
          onChange={setSsid}
          label="اسم شبكة الضيوف (SSID)"
          isError={!ssidValid}
          supportingText={
            !ssidValid ? 'يجب أن يكون بين 1 و32 بايت UTF-8' : null
          }
        />
        <LtrTextField
          value={password}
          onChange={setPassword}
          label="كلمة سر جديدة (اختياري)"
          type={showPass ? 'text' : 'password'}
          isError={!passValid}
          supportingText={
            !passValid ? 'يجب أن تكون بين 8 و63 حرفًا' : null
          }
          trailing={
            <button
              type="button"
              aria-label={showPass ? 'إخفاء كلمة السر' : 'إظهار كلمة السر'}
              onClick={() => setShowPass((v) => !v)}
              className="w-9 h-9 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
            >
              {showPass ? (
                <EyeOff className="w-4 h-4" />
              ) : (
                <Eye className="w-4 h-4" />
              )}
            </button>
          }
        />

        <div className="flex items-center justify-between gap-2">
          <span className="text-[13px] text-[var(--on-surface)]">
            الحد الأقصى للضيوف
          </span>
          <StatusPill
            text={`${maxDevices} جهاز`}
            backgroundColor="var(--primary-container)"
            color="var(--on-primary-container)"
          />
        </div>
        <input
          type="range"
          min={1}
          max={32}
          value={maxDevices}
          onChange={(e) => setMaxDevices(Number(e.target.value))}
          className="w-full oneui-slider"
        />

        <div className="flex items-center justify-between gap-3 pt-1">
          <span className="text-[13px] text-[var(--on-surface)]">
            إخفاء اسم شبكة الضيوف
          </span>
          <SwitchToggle
            checked={hidden}
            onChange={setHidden}
            ariaLabel="إخفاء اسم شبكة الضيوف"
          />
        </div>

        <button
          type="button"
          disabled={isBusy || !ssidValid || !passValid}
          onClick={() => {
            onSaveGuestWifi({
              ssid,
              password: password || null,
              enabled,
              maxDevices,
              hidden,
            });
            setPassword('');
          }}
          className="w-full h-11 rounded-full border border-[var(--primary)] text-[var(--primary)] text-[13.5px] font-bold flex items-center justify-center gap-2 hover:bg-[var(--primary-container)]/40 disabled:opacity-40 cursor-pointer"
        >
          <Save className="w-4 h-4" />
          <span>حفظ شبكة الضيوف</span>
        </button>
      </div>
    </ElevatedSectionCard>
  );
}

export function WifiScheduleCard({
  schedule,
  wifiEnabled,
  isBusy,
  onSaveSchedule,
  onApplyWifiPowerNow,
}: {
  schedule: WifiScheduleConfig;
  wifiEnabled?: boolean;
  isBusy: boolean;
  onSaveSchedule: (next: WifiScheduleConfig) => void;
  onApplyWifiPowerNow: (enabled: boolean) => void;
}) {
  const [draft, setDraft] = useState<WifiScheduleConfig>(schedule);

  useEffect(() => {
    setDraft(schedule);
  }, [schedule]);

  const toggleDay = (day: number) => {
    setDraft((prev) => {
      const exists = prev.days.includes(day);
      const nextDays = exists
        ? prev.days.filter((d) => d !== day)
        : [...prev.days, day];
      return { ...prev, days: nextDays.length > 0 ? nextDays : [day] };
    });
  };

  return (
    <ElevatedSectionCard
      title="جدولة الواي فاي التلقائية"
      icon={Clock}
      trailing={
        <SwitchToggle
          checked={draft.enabled}
          onChange={(enabled) => setDraft((p) => ({ ...p, enabled }))}
          ariaLabel="تفعيل جدولة الواي فاي"
        />
      }
    >
      <p className="text-[12px] text-[var(--on-surface-variant)] leading-[18px] mb-3">
        تحديد أوقات النوم لإيقاف الواي فاي تلقائيًا وإعادة تشغيله طالما التطبيق
        مفتوح ومتصل بالراوتر.
      </p>

      <div className="grid grid-cols-2 gap-2.5">
        <div>
          <label className="block text-[11.5px] text-[var(--on-surface-variant)] mb-1">
            وقت الإيقاف
          </label>
          <input
            type="time"
            dir="ltr"
            value={draft.offTime}
            onChange={(e) =>
              setDraft((p) => ({ ...p, offTime: e.target.value }))
            }
            className="w-full h-11 rounded-[12px] bg-transparent border border-[var(--outline-variant)] px-3 font-mono-tabular text-[13.5px] text-[var(--on-surface)] outline-none focus:border-[var(--primary)]"
          />
        </div>
        <div>
          <label className="block text-[11.5px] text-[var(--on-surface-variant)] mb-1">
            وقت التشغيل
          </label>
          <input
            type="time"
            dir="ltr"
            value={draft.onTime}
            onChange={(e) =>
              setDraft((p) => ({ ...p, onTime: e.target.value }))
            }
            className="w-full h-11 rounded-[12px] bg-transparent border border-[var(--outline-variant)] px-3 font-mono-tabular text-[13.5px] text-[var(--on-surface)] outline-none focus:border-[var(--primary)]"
          />
        </div>
      </div>

      <div className="flex flex-wrap gap-1.5 mt-3">
        {DAY_LABELS.map(({ day, label }) => {
          const selected = draft.days.includes(day);
          return (
            <button
              key={day}
              type="button"
              onClick={() => toggleDay(day)}
              className={`px-2.5 py-1.5 rounded-[10px] text-[12px] font-semibold border transition-colors cursor-pointer ${
                selected
                  ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                  : 'bg-transparent text-[var(--on-surface-variant)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
              }`}
            >
              {label}
            </button>
          );
        })}
      </div>

      <div className="grid grid-cols-2 gap-2 mt-3">
        <button
          type="button"
          onClick={() => onSaveSchedule(draft)}
          className="h-11 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[13px] font-bold hover:opacity-92 cursor-pointer"
        >
          حفظ الجدول
        </button>
        <button
          type="button"
          disabled={isBusy}
          onClick={() => onApplyWifiPowerNow(wifiEnabled === false)}
          className="h-11 rounded-full border border-[var(--outline)] text-[12.5px] font-semibold text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] disabled:opacity-40 cursor-pointer"
        >
          {wifiEnabled === false ? 'تشغيل الواي فاي الآن' : 'إيقاف مؤقت الآن'}
        </button>
      </div>
    </ElevatedSectionCard>
  );
}

export function StaticDhcpCard({
  snapshot,
  isBusy,
  onAddLease,
  onDeleteLease,
}: {
  snapshot: RouterSnapshot;
  isBusy: boolean;
  onAddLease: (mac: string, ip: string, hostName: string, viewName?: string) => void;
  onDeleteLease: (viewName: string) => void;
}) {
  const leases = snapshot.staticDhcpLeases ?? [];
  const [mac, setMac] = useState('');
  const [ip, setIp] = useState('');
  const [hostName, setHostName] = useState('');

  const macValid = NetworkValidators.isValidMac(mac);
  const ipValid = NetworkValidators.isValidIpv4(ip);

  const onlineDevices = snapshot.devices.filter(
    (d) => !d.isBlocked && NetworkValidators.isValidIpv4(d.ipAddress),
  );

  const prefillFromDevice = (dev: ConnectedDevice) => {
    setMac(dev.macAddress);
    setIp(dev.ipAddress);
    setHostName(dev.name.slice(0, 32));
  };

  return (
    <ElevatedSectionCard
      title={`حجز IP ثابت (Static DHCP) (${leases.length})`}
      icon={Network}
    >
      <p className="text-[12px] text-[var(--on-surface-variant)] leading-[18px] mb-3">
        ثبّت عنوان IP محلي لأجهزة الألعاب أو الكاميرات أو الطابعات حتى لا يتغير
        بعد إعادة تشغيل الراوتر.
      </p>

      {onlineDevices.length > 0 && (
        <div className="mb-3">
          <div className="text-[11.5px] text-[var(--on-surface-variant)] mb-1.5">
            تعبئة سريعة من جهاز متصل:
          </div>
          <div className="flex gap-1.5 overflow-x-auto pb-1">
            {onlineDevices.slice(0, 8).map((dev) => (
              <button
                key={dev.macAddress}
                type="button"
                onClick={() => prefillFromDevice(dev)}
                className="px-3 py-1.5 rounded-[10px] text-[12px] font-medium border border-[var(--outline-variant)] text-[var(--on-surface)] hover:bg-[var(--surface-container-high)] whitespace-nowrap shrink-0 cursor-pointer"
              >
                {dev.name}
              </button>
            ))}
          </div>
        </div>
      )}

      <div className="space-y-2.5">
        <LtrTextField
          value={mac}
          onChange={setMac}
          label="MAC Address"
          placeholder="AA:BB:CC:DD:EE:FF"
          isError={mac.trim().length > 0 && !macValid}
        />
        <LtrTextField
          value={ip}
          onChange={setIp}
          label="عنوان IP الثابت"
          placeholder="192.168.1.50"
          inputMode="decimal"
          isError={ip.trim().length > 0 && !ipValid}
        />
        <LtrTextField
          value={hostName}
          onChange={setHostName}
          label="اسم الجهاز (اختياري)"
          placeholder="PS5-LivingRoom"
        />
        <button
          type="button"
          disabled={isBusy || !macValid || !ipValid}
          onClick={() => {
            const norm = NetworkValidators.normalizeMac(mac);
            const existing = leases.find((l) => l.macAddress === norm);
            onAddLease(
              norm,
              ip.trim(),
              hostName.trim(),
              existing?.viewName || undefined,
            );
            setMac('');
            setIp('');
            setHostName('');
          }}
          className="w-full h-11 rounded-full border border-[var(--primary)] text-[var(--primary)] text-[13px] font-bold flex items-center justify-center gap-1.5 hover:bg-[var(--primary-container)]/40 disabled:opacity-40 cursor-pointer"
        >
          <Plus className="w-4 h-4" />
          <span>حجز العنوان على الراوتر</span>
        </button>
      </div>

      {leases.length > 0 && (
        <div className="mt-3.5 pt-3 border-t border-[var(--outline-variant)]/70 space-y-2">
          {leases.map((lease) => (
            <div
              key={`${lease.macAddress}-${lease.ipAddress}`}
              className="rounded-[14px] bg-[var(--surface-container-high)] px-3 py-2 flex items-center justify-between gap-2"
            >
              <div className="min-w-0">
                <div className="text-[12.5px] font-bold text-[var(--on-surface)] truncate">
                  {lease.hostName || 'جهاز محجوز'}
                </div>
                <div
                  dir="ltr"
                  className="font-mono-tabular text-[11px] text-[var(--on-surface-variant)] text-right"
                >
                  {lease.ipAddress} • {lease.macAddress}
                </div>
              </div>
              {lease.viewName && (
                <button
                  type="button"
                  disabled={isBusy}
                  onClick={() => onDeleteLease(lease.viewName)}
                  aria-label="حذف الحجز"
                  className="w-9 h-9 rounded-full flex items-center justify-center text-[var(--error)] hover:bg-[var(--error-container)]/60 cursor-pointer disabled:opacity-40"
                >
                  <Trash2 className="w-4 h-4" />
                </button>
              )}
            </div>
          ))}
        </div>
      )}
    </ElevatedSectionCard>
  );
}
