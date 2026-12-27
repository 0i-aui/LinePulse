import React, { useEffect, useMemo, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import {
  Copy,
  Eye,
  EyeOff,
  Gauge,
  QrCode,
  Radio,
  Save,
  Share2,
  Signal,
  Smartphone,
  Wifi,
} from 'lucide-react';
import {
  GuestWifiUpdate,
  NetworkValidators,
  RouterSnapshot,
  WIFI_STANDARD_OPTIONS,
  WifiScheduleConfig,
  WifiStandard24g,
  WifiUpdate,
} from '../../data/routerModels';
import { ZteH188aParser } from '../../data/zteH188aParser';
import { NetworkDiagnostics } from '../../data/networkDiagnostics';
import {
  AlertBanner,
  ElevatedSectionCard,
  LtrTextField,
  StatusPill,
  SwitchToggle,
} from '../RouterComponents';
import {
  GuestWifiCard,
  StaticDhcpCard,
  WifiScheduleCard,
} from './WifiAdvancedCards';

const CHANNEL_24G_OPTIONS = [
  'Auto',
  ...Array.from({ length: 13 }, (_, i) => String(i + 1)),
];
const RECOMMENDED_24G_CHANNELS = new Set(['1', '6', '11']);
const CHANNEL_5G_OPTIONS = [
  'Auto',
  '36',
  '40',
  '44',
  '48',
  '149',
  '153',
  '157',
  '161',
];
const POWER_OPTIONS = [20, 40, 60, 80, 100];

function nearestPower(percent: number): number {
  return POWER_OPTIONS.reduce((best, cur) =>
    Math.abs(cur - percent) < Math.abs(best - percent) ? cur : best,
  );
}

interface WifiTabProps {
  snapshot: RouterSnapshot | null;
  wifiSchedule: WifiScheduleConfig;
  isBusy: boolean;
  saveSuccessCount: number;
  onCopiedMessage: (msg: string) => void;
  onSaveWifi: (update: WifiUpdate) => void;
  onSaveGuestWifi: (update: GuestWifiUpdate) => void;
  onSaveWifiSchedule: (schedule: WifiScheduleConfig) => void;
  onSetWifiPowerNow: (enabled: boolean) => void;
  onAddStaticDhcpLease: (
    mac: string,
    ip: string,
    hostName: string,
    viewName?: string,
  ) => void;
  onDeleteStaticDhcpLease: (viewName: string) => void;
  onOpenSettings: () => void;
}

export function WifiTab({
  snapshot,
  wifiSchedule,
  isBusy,
  saveSuccessCount,
  onCopiedMessage,
  onSaveWifi,
  onSaveGuestWifi,
  onSaveWifiSchedule,
  onSetWifiPowerNow,
  onAddStaticDhcpLease,
  onDeleteStaticDhcpLease,
  onOpenSettings,
}: WifiTabProps) {
  const wifi = snapshot?.wifi ?? null;

  const [ssid, setSsid] = useState(wifi?.ssid ?? '');
  const [newPassword, setNewPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [wifiEnabled, setWifiEnabled] = useState(wifi?.enabled ?? true);
  const [hiddenSsid, setHiddenSsid] = useState(wifi?.hidden ?? false);
  const [selectedChannel, setSelectedChannel] = useState(
    wifi?.channel ?? 'Auto',
  );
  const [selectedPower, setSelectedPower] = useState(
    nearestPower(wifi?.signalPercent ?? 100),
  );
  const [showQrPreview, setShowQrPreview] = useState(false);

  const [ssid5g, setSsid5g] = useState(wifi?.ssid5g ?? '');
  const [enabled5g, setEnabled5g] = useState(wifi?.enabled5g ?? false);
  const [selectedChannel5g, setSelectedChannel5g] = useState(
    wifi?.channel5g ?? 'Auto',
  );
  const [hidden5g, setHidden5g] = useState(wifi?.hidden5g ?? false);
  const [password5g, setPassword5g] = useState('');
  const [showPassword5g, setShowPassword5g] = useState(false);

  const [maxDevices, setMaxDevices] = useState(wifi?.maxDevices ?? 32);
  const [wifiStandard24g, setWifiStandard24g] = useState<WifiStandard24g>(
    wifi?.wifiStandard24g ?? 'b,g,n',
  );

  useEffect(() => {
    if (!wifi) return;
    setSsid(wifi.ssid);
    setWifiEnabled(wifi.enabled);
    setHiddenSsid(wifi.hidden);
    setSelectedChannel(wifi.channel);
    setSelectedPower(nearestPower(wifi.signalPercent));
    setSsid5g(wifi.ssid5g ?? '');
    setEnabled5g(wifi.enabled5g);
    setSelectedChannel5g(wifi.channel5g);
    setHidden5g(wifi.hidden5g);
    setMaxDevices(wifi.maxDevices);
    setWifiStandard24g(wifi.wifiStandard24g);
  }, [
    wifi?.ssid,
    wifi?.enabled,
    wifi?.hidden,
    wifi?.channel,
    wifi?.signalPercent,
    wifi?.ssid5g,
    wifi?.enabled5g,
    wifi?.channel5g,
    wifi?.hidden5g,
    wifi?.maxDevices,
    wifi?.wifiStandard24g,
  ]);

  useEffect(() => {
    if (saveSuccessCount > 0) {
      setNewPassword('');
      setPassword5g('');
    }
  }, [saveSuccessCount]);

  const show5gSection = wifi?.ssid5g !== null && wifi?.ssid5g !== undefined;
  const initialPower = nearestPower(wifi?.signalPercent ?? 100);

  const hasUnsavedChanges = useMemo(() => {
    if (!wifi) return false;
    return (
      ssid !== wifi.ssid ||
      newPassword.length > 0 ||
      wifiEnabled !== wifi.enabled ||
      hiddenSsid !== wifi.hidden ||
      selectedChannel.toLowerCase() !== wifi.channel.toLowerCase() ||
      selectedPower !== initialPower ||
      (show5gSection && ssid5g !== (wifi.ssid5g ?? '')) ||
      (show5gSection && enabled5g !== wifi.enabled5g) ||
      (show5gSection &&
        selectedChannel5g.toLowerCase() !== wifi.channel5g.toLowerCase()) ||
      (show5gSection && hidden5g !== wifi.hidden5g) ||
      password5g.length > 0 ||
      maxDevices !== wifi.maxDevices ||
      wifiStandard24g !== wifi.wifiStandard24g
    );
  }, [
    wifi,
    ssid,
    newPassword,
    wifiEnabled,
    hiddenSsid,
    selectedChannel,
    selectedPower,
    initialPower,
    show5gSection,
    ssid5g,
    enabled5g,
    selectedChannel5g,
    hidden5g,
    password5g,
    maxDevices,
    wifiStandard24g,
  ]);

  const qrPayload = useMemo(() => {
    const escapedSsid = ZteH188aParser.escapeWifiQrField(ssid.trim());
    if (newPassword) {
      return `WIFI:T:WPA;S:${escapedSsid};P:${ZteH188aParser.escapeWifiQrField(
        newPassword,
      )};H:${hiddenSsid};;`;
    }
    return `WIFI:T:nopass;S:${escapedSsid};H:${hiddenSsid};;`;
  }, [ssid, newPassword, hiddenSsid]);

  if (!snapshot) {
    return (
      <div className="space-y-3.5 pb-6">
        <div className="rounded-[24px] bg-[var(--surface-container)] border border-[var(--card-border)] p-8 text-center">
          <Wifi className="w-10 h-10 text-[var(--primary)] mx-auto mb-3" />
          <h2 className="text-[16px] font-bold text-[var(--on-surface)]">
            اتصل بالراوتر لإدارة الواي فاي
          </h2>
          <p className="text-[13px] text-[var(--on-surface-variant)] mt-1.5 mb-4">
            أدخل بيانات دخول راوتر H188A لعرض وتعديل شبكتي 2.4 GHz و5 GHz
            وشبكة الضيوف وحجز IP الثابت.
          </p>
          <button
            type="button"
            onClick={onOpenSettings}
            className="px-6 h-11 rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[13.5px] font-bold cursor-pointer"
          >
            إعدادات الاتصال
          </button>
        </div>
        <WifiScheduleCard
          schedule={wifiSchedule}
          isBusy={isBusy}
          onSaveSchedule={onSaveWifiSchedule}
          onApplyWifiPowerNow={onSetWifiPowerNow}
        />
      </div>
    );
  }

  const ssidBytes = NetworkValidators.utf8ByteLength(ssid);
  const ssidValid = NetworkValidators.isValidSsid(ssid);
  const passValid =
    newPassword.length === 0 ||
    NetworkValidators.isValidWifiPassword(newPassword);
  const ssid5gBytes = NetworkValidators.utf8ByteLength(ssid5g);
  const ssid5gValid =
    !show5gSection ||
    ssid5g.trim() === '' ||
    NetworkValidators.isValidSsid(ssid5g);
  const pass5gValid =
    password5g.length === 0 ||
    NetworkValidators.isValidWifiPassword(password5g);

  const canSave =
    !isBusy && ssidValid && passValid && ssid5gValid && pass5gValid;

  const resetChanges = () => {
    if (!wifi) return;
    setSsid(wifi.ssid);
    setNewPassword('');
    setWifiEnabled(wifi.enabled);
    setHiddenSsid(wifi.hidden);
    setSelectedChannel(wifi.channel);
    setSelectedPower(initialPower);
    setSsid5g(wifi.ssid5g ?? '');
    setEnabled5g(wifi.enabled5g);
    setSelectedChannel5g(wifi.channel5g);
    setHidden5g(wifi.hidden5g);
    setPassword5g('');
    setMaxDevices(wifi.maxDevices);
    setWifiStandard24g(wifi.wifiStandard24g);
  };

  return (
    <div className="space-y-3.5 pb-6">
      {hasUnsavedChanges && (
        <AlertBanner
          icon={Save}
          title="لديك تعديلات غير محفوظة"
          message="اضغط حفظ بالأسفل لتطبيق الإعدادات على الراوتر."
          backgroundColor="var(--warning-container)"
          color="var(--on-warning-container)"
          action={
            <button
              type="button"
              onClick={resetChanges}
              className="px-3 py-1.5 rounded-full text-[12.5px] font-bold hover:bg-black/5 cursor-pointer whitespace-nowrap"
            >
              تراجع
            </button>
          }
        />
      )}

      {/* Band Overview */}
      {wifi && (
        <div className="flex flex-wrap items-center gap-2">
          <StatusPill
            text={wifiEnabled ? '2.4 GHz مفعّل' : '2.4 GHz معطّل'}
            backgroundColor={
              wifiEnabled
                ? 'var(--tertiary-container)'
                : 'var(--surface-container-high)'
            }
            color={
              wifiEnabled
                ? 'var(--on-tertiary-container)'
                : 'var(--on-surface-variant)'
            }
            dotColor={wifiEnabled ? 'var(--tertiary)' : undefined}
          />
          {show5gSection && (
            <StatusPill
              text={enabled5g ? '5 GHz مفعّل' : '5 GHz معطّل'}
              backgroundColor={
                enabled5g
                  ? 'var(--secondary-container)'
                  : 'var(--surface-container-high)'
              }
              color={
                enabled5g
                  ? 'var(--on-secondary-container)'
                  : 'var(--on-surface-variant)'
              }
              dotColor={enabled5g ? 'var(--secondary)' : undefined}
            />
          )}
        </div>
      )}

      {/* 2.4 GHz Card */}
      <ElevatedSectionCard
        title="شبكة 2.4 GHz"
        icon={Wifi}
        trailing={
          <SwitchToggle
            checked={wifiEnabled}
            onChange={setWifiEnabled}
            ariaLabel="تفعيل شبكة 2.4 GHz"
          />
        }
      >
        <p className="text-[12px] text-[var(--on-surface-variant)] mb-3">
          القناة:{' '}
          {selectedChannel.toLowerCase() === 'auto'
            ? 'تلقائي'
            : `Ch ${selectedChannel}`}{' '}
          • قوة الإشارة: {selectedPower}%
        </p>

        <div className="space-y-3">
          <LtrTextField
            value={ssid}
            onChange={setSsid}
            label="اسم الشبكة (SSID)"
            isError={!ssidValid}
            supportingText={
              !ssidValid
                ? `يجب أن يكون بين 1 و32 بايت UTF-8 (الحالي: ${ssidBytes})`
                : `${ssidBytes} / 32 بايت`
            }
          />

          <LtrTextField
            value={newPassword}
            onChange={setNewPassword}
            label="كلمة سر جديدة (اختياري)"
            type={showPassword ? 'text' : 'password'}
            isError={!passValid}
            supportingText={
              !passValid
                ? `يجب أن تكون بين 8 و63 حرفًا (الحالي: ${newPassword.length})`
                : 'اتركها فارغة للإبقاء على كلمة السر الحالية'
            }
            trailing={
              <button
                type="button"
                aria-label={showPassword ? 'إخفاء كلمة السر' : 'إظهار كلمة السر'}
                onClick={() => setShowPassword((v) => !v)}
                className="w-9 h-9 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
              >
                {showPassword ? (
                  <EyeOff className="w-4 h-4" />
                ) : (
                  <Eye className="w-4 h-4" />
                )}
              </button>
            }
          />

          <div className="flex items-center justify-between gap-3 pt-1">
            <div className="min-w-0">
              <div className="text-[13.5px] font-medium text-[var(--on-surface)]">
                إخفاء اسم الشبكة (Hidden SSID)
              </div>
              <div className="text-[12px] text-[var(--on-surface-variant)]">
                لن تظهر الشبكة تلقائيًا في قائمة البحث
              </div>
            </div>
            <SwitchToggle
              checked={hiddenSsid}
              onChange={setHiddenSsid}
              ariaLabel="إخفاء اسم شبكة 2.4 GHz"
            />
          </div>
        </div>

        <hr className="my-3.5 border-[var(--outline-variant)]" />

        <div className="text-[13.5px] font-semibold text-[var(--on-surface)] mb-2">
          قناة البث (يفضل 1 أو 6 أو 11)
        </div>
        <div className="flex gap-2 overflow-x-auto no-scrollbar pb-1">
          {CHANNEL_24G_OPTIONS.map((ch) => {
            const selected =
              selectedChannel.toLowerCase() === ch.toLowerCase();
            const isBest = RECOMMENDED_24G_CHANNELS.has(ch);
            return (
              <button
                key={ch}
                type="button"
                onClick={() => setSelectedChannel(ch)}
                className={`px-3.5 py-2 rounded-[12px] text-[12.5px] font-semibold border whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                    : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                }`}
              >
                {ch === 'Auto' ? 'تلقائي' : isBest ? `Ch ${ch} ★` : `Ch ${ch}`}
              </button>
            );
          })}
        </div>

        <div className="mt-3.5 flex items-center gap-1.5 text-[13.5px] font-semibold text-[var(--on-surface)] mb-2">
          <Signal className="w-[18px] h-[18px] text-[var(--primary)]" />
          <span>قوة البث (Tx Power)</span>
        </div>
        <div className="flex flex-wrap gap-2">
          {POWER_OPTIONS.map((power) => {
            const selected = selectedPower === power;
            return (
              <button
                key={power}
                type="button"
                onClick={() => setSelectedPower(power)}
                className={`px-3.5 py-1.5 rounded-[12px] font-mono-tabular text-[12.5px] font-semibold border transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                    : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                }`}
              >
                {power}%
              </button>
            );
          })}
        </div>

        {showQrPreview && ssid.trim() && (
          <div className="mt-3.5 rounded-[18px] bg-[var(--surface-container-high)] p-4 flex flex-col items-center">
            {newPassword ? (
              <>
                <div className="bg-white p-3 rounded-[16px]">
                  <QRCodeSVG value={qrPayload} size={156} level="M" />
                </div>
                <p className="text-[12px] text-[var(--on-surface-variant)] mt-2.5 text-center">
                  امسح الكود بكاميرا الهاتف للاتصال المباشر بالشبكة.
                </p>
              </>
            ) : (
              <p className="text-[12.5px] text-[var(--warning)] text-center leading-[19px]">
                لأسباب أمنية، لا يقرأ التطبيق كلمة سر الواي فاي الحالية من
                الراوتر. اكتب كلمة السر في خانة كلمة السر بالأعلى لإنشاء رمز QR
                مشفّر صحيح.
              </p>
            )}
          </div>
        )}

        <div className="grid grid-cols-3 gap-2 mt-3.5">
          <button
            type="button"
            disabled={!ssid.trim()}
            onClick={() => setShowQrPreview((v) => !v)}
            className="h-11 rounded-full border border-[var(--outline)] text-[12.5px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-1.5 hover:bg-[var(--surface-container-high)] cursor-pointer disabled:opacity-40"
          >
            <QrCode className="w-4 h-4" />
            <span>{showQrPreview ? 'إخفاء QR' : 'عرض QR'}</span>
          </button>
          <button
            type="button"
            disabled={!ssid.trim()}
            onClick={async () => {
              await NetworkDiagnostics.copyToClipboard(
                newPassword ? qrPayload : `SSID: ${ssid.trim()}`,
              );
              onCopiedMessage(
                newPassword
                  ? 'تم نسخ بيانات الواي فاي بصيغة QR'
                  : 'تم نسخ اسم الشبكة',
              );
            }}
            className="h-11 rounded-full border border-[var(--outline)] text-[12.5px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-1.5 hover:bg-[var(--surface-container-high)] cursor-pointer disabled:opacity-40"
          >
            <Copy className="w-4 h-4" />
            <span>نسخ</span>
          </button>
          <button
            type="button"
            disabled={!ssid.trim()}
            onClick={async () => {
              const shareText = newPassword
                ? `الشبكة: ${ssid.trim()}\nكلمة السر: ${newPassword}`
                : `الشبكة: ${ssid.trim()}`;
              if (navigator.share) {
                try {
                  await navigator.share({
                    title: 'بيانات الواي فاي',
                    text: shareText,
                  });
                  return;
                } catch {
                  // Fall back
                }
              }
              await NetworkDiagnostics.copyToClipboard(shareText);
              onCopiedMessage('تم نسخ بيانات الواي فاي للمشاركة.');
            }}
            className="h-11 rounded-full border border-[var(--outline)] text-[12.5px] font-semibold text-[var(--on-surface)] flex items-center justify-center gap-1.5 hover:bg-[var(--surface-container-high)] cursor-pointer disabled:opacity-40"
          >
            <Share2 className="w-4 h-4" />
            <span>مشاركة</span>
          </button>
        </div>
      </ElevatedSectionCard>

      {/* 5 GHz Card */}
      {show5gSection && (
        <ElevatedSectionCard
          title="شبكة 5 GHz (السرعة العالية)"
          icon={Radio}
          trailing={
            <SwitchToggle
              checked={enabled5g}
              onChange={setEnabled5g}
              ariaLabel="تفعيل شبكة 5 GHz"
            />
          }
        >
          <p className="text-[12px] text-[var(--on-surface-variant)]">
            مناسبة للألعاب والبث القريب • القناة:{' '}
            {selectedChannel5g.toLowerCase() === 'auto'
              ? 'تلقائي'
              : `Ch ${selectedChannel5g}`}
          </p>

          {enabled5g && (
            <div className="mt-3 space-y-3">
              <LtrTextField
                value={ssid5g}
                onChange={setSsid5g}
                label="اسم شبكة 5 GHz"
                isError={!ssid5gValid}
                supportingText={
                  !ssid5gValid
                    ? `يجب أن يكون بين 1 و32 بايت UTF-8 (الحالي: ${ssid5gBytes})`
                    : `${ssid5gBytes} / 32 بايت`
                }
              />
              <LtrTextField
                value={password5g}
                onChange={setPassword5g}
                label="كلمة سر 5 GHz (اختياري)"
                type={showPassword5g ? 'text' : 'password'}
                isError={!pass5gValid}
                supportingText={
                  !pass5gValid
                    ? `يجب أن تكون بين 8 و63 حرفًا (الحالي: ${password5g.length})`
                    : null
                }
                trailing={
                  <button
                    type="button"
                    aria-label={
                      showPassword5g ? 'إخفاء كلمة السر' : 'إظهار كلمة السر'
                    }
                    onClick={() => setShowPassword5g((v) => !v)}
                    className="w-9 h-9 rounded-full flex items-center justify-center text-[var(--on-surface-variant)] hover:bg-[var(--surface-container-high)] cursor-pointer"
                  >
                    {showPassword5g ? (
                      <EyeOff className="w-4 h-4" />
                    ) : (
                      <Eye className="w-4 h-4" />
                    )}
                  </button>
                }
              />
              <div className="flex items-center justify-between gap-3">
                <span className="text-[13.5px] font-medium text-[var(--on-surface)]">
                  إخفاء شبكة 5 GHz (Hidden SSID)
                </span>
                <SwitchToggle
                  checked={hidden5g}
                  onChange={setHidden5g}
                  ariaLabel="إخفاء شبكة 5 GHz"
                />
              </div>
              <div>
                <div className="text-[13.5px] font-semibold text-[var(--on-surface)] mb-2">
                  قناة 5 GHz
                </div>
                <div className="flex gap-2 overflow-x-auto no-scrollbar pb-1">
                  {CHANNEL_5G_OPTIONS.map((ch) => {
                    const selected =
                      selectedChannel5g.toLowerCase() === ch.toLowerCase();
                    return (
                      <button
                        key={ch}
                        type="button"
                        onClick={() => setSelectedChannel5g(ch)}
                        className={`px-3.5 py-2 rounded-[12px] text-[12.5px] font-semibold border whitespace-nowrap shrink-0 transition-colors cursor-pointer ${
                          selected
                            ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)]'
                            : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                        }`}
                      >
                        {ch === 'Auto' ? 'تلقائي' : `Ch ${ch}`}
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>
          )}
        </ElevatedSectionCard>
      )}

      {/* Limits Card (includes Router Chef 6 Mbps tier) */}
      <ElevatedSectionCard title="حد الأجهزة والسرعة" icon={Gauge}>
        <div className="flex items-center justify-between gap-2 mb-3">
          <div className="flex items-center gap-1.5 text-[13.5px] text-[var(--on-surface)]">
            <Smartphone className="w-[18px] h-[18px] text-[var(--on-surface-variant)]" />
            <span>الحد الأقصى للأجهزة المتصلة</span>
          </div>
          <StatusPill
            text={`${maxDevices} جهاز`}
            backgroundColor="var(--primary-container)"
            color="var(--on-primary-container)"
          />
        </div>
        <input
          type="range"
          min={1}
          max={64}
          step={1}
          value={maxDevices}
          onChange={(e) => setMaxDevices(Number(e.target.value))}
          className="w-full oneui-slider"
          aria-label="الحد الأقصى للأجهزة المتصلة"
        />

        <hr className="my-3.5 border-[var(--outline-variant)]" />

        <div className="text-[13.5px] font-semibold text-[var(--on-surface)] mb-1.5">
          وضع بث 2.4 GHz (توفير الباقة الفعلي على H188A)
        </div>
        <p className="text-[11.5px] text-[var(--on-surface-variant)] leading-[17px] mb-2.5">
          فيرموير فودافون لراوتر ZTE H188A لا يدعم تحديد السرعة بالميجابت لكل
          جهاز؛ الخيار الحقيقي المتاح هو ضبط وضع الراديو (802.11b يقلل سرعة
          الـ 2.4G تلقائيًا إلى ~5 Mbps).
        </p>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-2">
          {WIFI_STANDARD_OPTIONS.map((opt) => {
            const selected = wifiStandard24g === opt.value;
            return (
              <button
                key={opt.value}
                type="button"
                onClick={() => setWifiStandard24g(opt.value)}
                className={`rounded-[14px] px-3 py-2.5 text-right border transition-colors cursor-pointer ${
                  selected
                    ? 'bg-[var(--primary-container)] text-[var(--on-primary-container)] border-[var(--primary)] border-[1.5px]'
                    : 'bg-transparent text-[var(--on-surface)] border-[var(--outline-variant)] hover:bg-[var(--surface-container-high)]'
                }`}
              >
                <div className="text-[12.5px] font-bold">{opt.label}</div>
                <div className="text-[10.5px] opacity-80 leading-[15px] mt-0.5">
                  {opt.detail}
                </div>
              </button>
            );
          })}
        </div>
      </ElevatedSectionCard>

      {/* Save Action */}
      <button
        type="button"
        disabled={!canSave}
        onClick={() =>
          onSaveWifi({
            ssid,
            password: newPassword || null,
            maxDevices,
            wifiStandard24g,
            enabled: wifiEnabled,
            signalPercent: selectedPower,
            channel: selectedChannel,
            hidden: hiddenSsid,
            ssid5g: ssid5g.trim() || null,
            password5g: password5g || null,
            enabled5g,
            channel5g: selectedChannel5g,
            hidden5g,
          })
        }
        className="w-full h-[52px] rounded-full bg-[var(--primary)] text-[var(--on-primary)] text-[14px] font-bold flex items-center justify-center gap-2 hover:opacity-92 transition-opacity disabled:opacity-40 disabled:cursor-not-allowed cursor-pointer"
      >
        <Save className="w-[18px] h-[18px]" />
        <span>حفظ إعدادات الواي فاي</span>
      </button>

      {/* Advanced Controls: Guest Wi-Fi, Schedule, Static DHCP */}
      <GuestWifiCard
        snapshot={snapshot}
        isBusy={isBusy}
        onSaveGuestWifi={onSaveGuestWifi}
      />

      <WifiScheduleCard
        schedule={wifiSchedule}
        wifiEnabled={wifi?.enabled}
        isBusy={isBusy}
        onSaveSchedule={onSaveWifiSchedule}
        onApplyWifiPowerNow={onSetWifiPowerNow}
      />

      <StaticDhcpCard
        snapshot={snapshot}
        isBusy={isBusy}
        onAddLease={onAddStaticDhcpLease}
        onDeleteLease={onDeleteStaticDhcpLease}
      />
    </div>
  );
}
